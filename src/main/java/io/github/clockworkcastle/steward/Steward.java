package io.github.clockworkcastle.steward;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

/**
 * Manages an app's limited resources and priorities: API calls, database reads, AI tokens. It refuses a call before it
 * runs when the allowance can't take it at the call's priority (optional work stops first, normal work at the
 * reserve, essential work may spend it), records what calls really cost (from the provider's answers when they say),
 * takes the provider's own count when it gives one, and starts again each period: an answer that says nothing wipes
 * nothing. It warns when its numbers and the provider's disagree, saying how sure it is.
 * <p>Kept in the app's database, or in memory: after a restart in memory it doesn't know what was spent, so optional
 * work waits until the API says its count (its next answer, or its usage check: catchUp).
 * <p>Made by StewardAutoConfiguration from the app's Allowance beans; needs only the JDK and Spring.
 */
public class Steward {

    /** An allowance now, with any warnings about it. */
    public record Now(String resource, String label, String unit, long limit, long spent, long left, long reserve,
                      Instant resetsAt, Instant checkedAt, boolean fromApi, List<Warning> warnings) {

        /** What normal calls may still spend: left less the reserve (never below 0). */
        public long available() {
            return Math.max(0, left - reserve);
        }
    }

    /** Something Steward noticed: certain when the API said it, else possible (inferred from a repeated pattern). */
    public record Warning(String text, boolean certain) {
    }

    /** An answer's usage: what it spent, what's left, when it starts again. */
    public record Usage(long spent, long left, Instant resetsAt) {
    }

    /** Whether a planned action fits, and its cost line, e.g. "12 calls · 488 left". */
    public record Estimate(boolean fits, long cost, long left, String text) {
    }

    /** What a run of an action spent, and why it stopped early (null: it finished). */
    public record Ran<T>(T result, long spent, String stopped) {

        public boolean finished() {
            return stopped == null;
        }
    }

    /** How many more runs of an action fit now, e.g. "about 3 more (81 calls each, 262 left)". */
    public record Room(long times, long each, long available, String text) {
    }

    /**
     * A call refused because the allowance can't take it, or too fast: its message says why. In a Spring web app it
     * answers 503 with that reason and a Retry-After (RefusedAdvice), unless the app handles it itself.
     */
    public static class Refused extends IllegalStateException {
        private final Duration retryAfter;

        Refused(String why) {
            this(why, null);
        }

        Refused(String why, Duration retryAfter) {
            super(why);
            this.retryAfter = retryAfter;
        }

        /** How long until it could go: the reset, the API's Retry-After or the next free slot (null: not known). */
        public Duration retryAfter() {
            return retryAfter;
        }
    }

    /** Whether optional work is worth doing now, why, and whether it's a good time to (lots unused, the reset near). */
    public record Affordable(boolean yes, String why, boolean useItOrLoseIt) {
    }

    private static final ScopedValue<Priority> PRIORITY = ScopedValue.newInstance();
    private static final ScopedValue<Run> RUN = ScopedValue.newInstance();
    private static final int HEADERS_MISSED = 20, DRIFT_RUNS = 5, DRIFT_SEEN = 3, RUNS_AVERAGED = 10, RUNS_NEEDED = 3;

    /** An action running now, on an API: what it's spent so far (guarded calls and spends inside it add to it). */
    private record Run(String resource, AtomicLong spent) {
    }

    private final Map<String, Allowance> allowances = new LinkedHashMap<>();
    private final AllowanceStore saved;
    private final Clock clock;
    private final Map<String, Watch> watching = new ConcurrentHashMap<>();
    /** APIs whose spending isn't known since the start (kept in memory): optional work waits for the API's count. */
    private final Set<String> unsure = ConcurrentHashMap.newKeySet();
    /** Calls refused per API since the start (for metrics). */
    private final Map<String, AtomicLong> refusalCounts = new ConcurrentHashMap<>();

    /** What's been noticed about an API's answers since the app started (not kept: patterns are re-learnt). */
    private static final class Watch {
        int answersWithoutHeaders;
        final Deque<long[]> costs = new ArrayDeque<>();       // [declared, real], newest last
        final Deque<long[]> drops = new ArrayDeque<>();       // [expected left, the API's left]
        Long saidLimit;
        final Map<String, String> actionCosts = new ConcurrentHashMap<>();    // per action and settings: learnt far from declared
        Instant shortReset;                                   // the last reset seen within the hour
        int shortWindows;                                     // times it came round again since
        long countedSince;                                    // what Steward counted since the API last said what's left
        String jump;                                          // the last unexplained fall in the API's count
        Instant usedUpUntil;                                  // the API refused a call as used up: none sent till then
    }

    private final Pacer pacer;
    private final Rechecks rechecks;

    /** These allowances, kept here (the app's Allowance beans, through StewardAutoConfiguration). */
    public Steward(List<Allowance> allowances, AllowanceStore saved) {
        this(allowances, saved, Clock.systemUTC());
    }

    /** At this clock's time (tests). */
    public Steward(List<Allowance> allowances, AllowanceStore saved, Clock clock) {
        for (Allowance a : allowances) {
            if (this.allowances.putIfAbsent(a.resource(), a) != null) {
                throw new IllegalArgumentException("Two allowances are named " + a.resource());
            }
            if (!(a.optionalFloor() >= 0 && a.optionalFloor() <= 1)) {
                throw new IllegalArgumentException(a.resource() + "'s optionalFloor is a share, from 0 to 1 (0.3 is 30%), not "
                        + a.optionalFloor());
            }
        }
        this.saved = saved;
        this.clock = clock;
        this.pacer = new Pacer(clock);
        this.rechecks = new Rechecks(this, clock);
        if (!saved.keepsAcrossRestarts()) {
            unsure.addAll(this.allowances.keySet());
        }
    }

    // ---------------------------------------------------------------- priorities

    /** Runs work at a priority: calls through a guard (or spend without one) inside it count at that priority. */
    public static <T> T at(Priority priority, Supplier<T> work) {
        return ScopedValue.where(PRIORITY, priority).call(work::get);
    }

    /** The priority work is running at now (NORMAL outside Steward.at). */
    public static Priority priority() {
        return PRIORITY.isBound() ? PRIORITY.get() : Priority.NORMAL;
    }

    /** Which answers an API charges for (its allowance's Charges). */
    Charges charges(String resource) {
        return allowance(resource).charges();
    }

    /** What a call at this priority may still spend. */
    public synchronized long available(String resource, Priority priority) {
        Now n = now(resource);
        Watch w = watching.get(resource);
        if (w != null && w.usedUpUntil != null) {
            if (clock.instant().isBefore(w.usedUpUntil)) {
                return 0;                                  // the API said it's used up: nothing goes till then
            }
            w.usedUpUntil = null;
        }
        long floor = switch (priority) {
            case ESSENTIAL -> 0;
            case NORMAL -> n.reserve();
            case OPTIONAL -> unsure.contains(resource) ? n.left()
                    : Math.max(n.reserve(), (long) Math.ceil(n.limit() * allowance(resource).optionalFloor()));
        };
        return Math.max(0, n.left() - floor);
    }

    // ---------------------------------------------------------------- the allowance now

    /** Every declared allowance now, in declared order. */
    public synchronized List<Now> all() {
        return allowances.keySet().stream().map(this::now).toList();
    }

    /** One allowance now (a new period starts it again). IllegalArgumentException for one not declared. */
    public synchronized Now now(String resource) {
        Allowance a = allowance(resource);
        AllowanceStore.Row r = current(a);
        long limit = r.limit() != null ? r.limit() : a.limit();
        long left = r.left() != null ? r.left() : Math.max(0, limit - r.spent());
        return new Now(resource, a.label(), a.unit(), limit, r.spent(), left, a.reserve(), r.resetsAt(), r.checkedAt(),
                r.left() != null && r.checkedAt() != null, warnings(a));
    }

    // ---------------------------------------------------------------- spending

    /** Refuses (Steward.Refused: a 503 saying why) a call the allowance can't take now, at the current priority. */
    public void check(String resource, long cost) {
        check(resource, cost, priority());
    }

    public void check(String resource, long cost, Priority priority) {
        recheckIfOld(resource);
        checkNow(resource, cost, priority);
    }

    private synchronized void checkNow(String resource, long cost, Priority priority) {
        long can = available(resource, priority);
        if (cost > can) {
            Now n = now(resource);
            String held = switch (priority) {
                case ESSENTIAL -> "";
                case NORMAL -> n.reserve() > 0 ? " (" + n.reserve() + " kept spare)" : "";
                case OPTIONAL -> unsure.contains(resource) ? " for optional work (it waits for the API's count after a restart)"
                        : " for optional work (it stops below " + Math.round(allowance(resource).optionalFloor() * 100) + "%)";
            };
            throw refuse(resource, cost + " " + n.unit() + " needed, " + can + " left" + held + " until it resets");
        }
    }

    /** Runs a call only if the allowance can take it at the current priority, then records it. A call that throws spends nothing. */
    public <T> T spend(String resource, long cost, Supplier<T> call) {
        return spend(resource, cost, priority(), call);
    }

    public <T> T spend(String resource, long cost, Priority priority, Supplier<T> call) {
        check(resource, cost, priority);
        pace(resource);
        T answer = call.get();
        spent(resource, cost);
        return answer;
    }

    /**
     * Runs a call that might cost up to {@code most}, then records what its answer says it cost: e.g. nothing for an
     * empty list, when only the app can tell. Checked at the most, at the current priority.
     */
    public <T> T spend(String resource, long most, Supplier<T> call, ToLongFunction<T> cost) {
        check(resource, most, priority());
        pace(resource);
        T answer = call.get();
        spent(resource, cost.applyAsLong(answer));
        return answer;
    }

    /** Records what a call spent (for calls whose cost is known only once they've answered). */
    public synchronized void spent(String resource, long cost) {
        Allowance a = allowance(resource);
        AllowanceStore.Row r = current(a);
        saved.write(resource, new AllowanceStore.Row(r.limit(), r.left() == null ? null : Math.max(0, r.left() - cost),
                r.resetsAt(), r.checkedAt(), r.spent() + cost));
        watch(resource).countedSince += cost;
        counted(resource, cost);
    }

    /**
     * What the API itself said (null: it didn't say that): its count wins over ours. An answer that says nothing
     * changes nothing.
     */
    public synchronized void said(String resource, Long left, Long limit, Instant resetsAt) {
        if (left == null && limit == null && resetsAt == null) {
            return;
        }
        Allowance a = allowance(resource);
        AllowanceStore.Row r = current(a);
        if (limit != null) {
            watch(resource).saidLimit = limit;
        }
        if (left != null) {
            unsure.remove(resource);
            watch(resource).countedSince = 0;
        }
        saved.write(resource, new AllowanceStore.Row(limit != null ? limit : r.limit(), left != null ? left : r.left(),
                resetsAt != null ? resetsAt : r.resetsAt(), clock.instant(), r.spent()));
    }

    /**
     * An answer to a call that was declared to cost {@code declared}: reads the API's numbers from its headers (as the
     * allowance says where they are), records the call's real cost (the API's cost header, else what was left before
     * less after, else the declared cost) and what's left, and notes anything that doesn't add up. The guard calls this
     * for every answer, errors included.
     */
    public synchronized void answered(String resource, Function<String, String> header, long declared) {
        Allowance a = allowance(resource);
        Headers h = a.headers();
        Long left = Headers.number(Headers.value(header, h.left())), limit = Headers.number(Headers.value(header, h.limit())), cost = Headers.number(Headers.value(header, h.cost()));
        Long used = Headers.number(Headers.value(header, h.used()));
        if (limit == null && left != null && used != null) {
            limit = left + used;                           // an API that says what's left and used, not its limit
        }
        Instant reset = resetOf(Headers.value(header, h.reset()), h.resetIs());
        noteReset(a, reset);
        AllowanceStore.Row before = current(a);
        Watch w = watch(resource);
        boolean heard = left != null || limit != null || cost != null || reset != null;
        w.answersWithoutHeaders = h.any() && !heard ? w.answersWithoutHeaders + 1 : 0;
        long expectedBefore = before.left() != null ? before.left() : Math.max(0, (before.limit() != null ? before.limit() : a.limit()) - before.spent());
        long real = cost != null ? cost : left != null && before.left() != null ? Math.max(0, before.left() - left) : declared;
        if (left != null && before.left() != null && jumped(a, w, before, left, limit, cost != null ? cost : declared)) {
            real = cost != null ? cost : declared;         // the rest wasn't this call
        }
        if (left != null) {
            w.countedSince = 0;
        }
        remember(w.costs, new long[] {declared, real});
        if (left != null && before.left() != null) {
            remember(w.drops, new long[] {expectedBefore - real, left});
        }
        if (limit != null) {
            w.saidLimit = limit;
        }
        if (left != null) {
            unsure.remove(resource);
        }
        saved.write(resource, new AllowanceStore.Row(limit != null ? limit : before.limit(),
                left != null ? left : before.left() == null ? null : Math.max(0, before.left() - real),
                reset != null ? reset : before.resetsAt(), heard ? clock.instant() : before.checkedAt(), before.spent() + real));
        counted(resource, real);
    }

    /**
     * Keeps an API's pace (Allowance.pace), if it has one: returns once a call may go, waiting for a free slot, or
     * refuses (Refused) one that would wait longer than the pace allows. The guard and spend call it.
     */
    public void pace(String resource) {
        try {
            pacer.keep(resource, allowance(resource).pace());
        } catch (Refused tooFast) {
            refusalCounts.computeIfAbsent(resource, k -> new AtomicLong()).incrementAndGet();
            throw tooFast;
        }
    }

    /** Calls refused on an API since the app started (the allowance couldn't take them, or too fast). */
    public long refusals(String resource) {
        AtomicLong n = refusalCounts.get(resource);
        return n == null ? 0 : n.get();
    }

    private Refused refuse(String resource, String why) {
        refusalCounts.computeIfAbsent(resource, k -> new AtomicLong()).incrementAndGet();
        Watch w = watching.get(resource);
        Instant until = w != null && w.usedUpUntil != null ? w.usedUpUntil : now(resource).resetsAt();
        Duration wait = until == null ? null : Duration.between(clock.instant(), until);
        return new Refused(why, wait == null || wait.isNegative() ? null : wait);
    }

    /** Waits with this instead of sleeping (tests). */
    void waitWith(Pacer.Waiting w) {
        pacer.waiting = w;
    }

    // ---------------------------------------------------------------- actions, runs and plans

    /**
     * Runs an action: at its priority, every guarded call and spend inside it counts towards the run, and what the run
     * spent is recorded under these settings (as the app names them, e.g. "every 2 min"; null: none), so its likely
     * cost is learnt. An all-or-nothing action is refused (Refused) before it starts unless its most fits; a
     * step-by-step one stops where the allowance can't take the next call, and says so (Ran.stopped). Only runs that
     * finish are learnt from.
     */
    public <T> Ran<T> run(Action action, long units, String settings, Supplier<T> work) {
        Run run = new Run(action.resource(), new AtomicLong());
        if (action.mode() == Action.Mode.ALL_OR_NOTHING) {
            check(action.resource(), action.cost().total(units), action.priority());
        }
        try {
            T result = ScopedValue.where(PRIORITY, action.priority()).where(RUN, run).call(work::get);
            synchronized (this) {
                saved.recordRun(action.resource(), action.name(), key(settings), run.spent().get(), clock.instant());
                compareWithDeclared(action, units, settings);
            }
            return new Ran<>(result, run.spent().get(), null);
        } catch (Refused low) {
            if (action.mode() == Action.Mode.ALL_OR_NOTHING) {
                throw low;
            }
            return new Ran<>(null, run.spent().get(), "Stopped: " + low.getMessage());
        }
    }

    /**
     * What a run of an action is likely to cost: the average of its last 10 runs under these settings once there are
     * 3, else its declared cost for these units.
     */
    public synchronized long likely(Action action, long units, String settings) {
        List<Long> runs = runs(action, settings);
        return runs.size() >= RUNS_NEEDED ? average(runs) : action.cost().total(units);
    }

    /**
     * The most a run of an action has cost lately: the highest of its last 10 runs under these settings once there are
     * 3, else its declared cost for these units. For a cautious check ("does a busy one fit?").
     */
    public synchronized long most(Action action, long units, String settings) {
        List<Long> runs = runs(action, settings);
        return runs.size() >= RUNS_NEEDED ? runs.stream().mapToLong(Long::longValue).max().orElse(0) : action.cost().total(units);
    }

    /**
     * Whether an action fits now at its priority, and its line, number first: "6 calls · 902 left", "up to 75 calls
     * · 902 left", "about 81 calls · 902 left" (learnt from its runs), or "75 calls needed, 60 left until it resets".
     * All-or-nothing actions count at their most, step-by-step ones at their likely cost.
     */
    public Estimate estimate(Action action, long units, String settings) {
        recheckIfOld(action.resource());
        return estimateNow(action, units, settings);
    }

    private synchronized Estimate estimateNow(Action action, long units, String settings) {
        Now n = now(action.resource());
        long can = available(action.resource(), action.priority());
        long cost = planned(action, units, settings);
        String amount = (learnt(action, settings) ? "about " : action.upTo() ? "up to " : "") + cost + " " + n.unit();
        boolean fits = cost <= can;
        return new Estimate(fits, cost, can, line(amount, fits, can));
    }

    /**
     * How many more runs of an action fit now, at its priority: what's left divided by what a run costs (learnt from
     * its runs under these settings, once there are 3), e.g. "about 3 more (81 calls each, 262 left)". "At least" for
     * an "up to" action, counted at its most.
     */
    public Room room(Action action, long units, String settings) {
        recheckIfOld(action.resource());
        return roomNow(action, units, settings);
    }

    private synchronized Room roomNow(Action action, long units, String settings) {
        Now n = now(action.resource());
        long can = available(action.resource(), action.priority());
        long each = planned(action, units, settings);
        if (each <= 0) {
            return new Room(Long.MAX_VALUE, 0, can, "costs nothing (" + can + " " + n.unit() + " left)");
        }
        long times = can / each;
        String about = learnt(action, settings) ? "about " : action.upTo() ? "at least " : "";
        return new Room(times, each, can, about + times + " more (" + each + " " + n.unit() + " each, " + can + " left)");
    }

    /** A plan of actions on this API, to add up before they run. */
    public Plan plan(String resource) {
        allowance(resource);
        return new Plan(this, resource);
    }

    /** What an action counts as in a check or a plan: all-or-nothing at its most, step-by-step at its likely cost. */
    long planned(Action action, long units, String settings) {
        return action.mode() == Action.Mode.ALL_OR_NOTHING ? action.cost().total(units) : likely(action, units, settings);
    }

    /** Notes (as a possible warning) a learnt cost more than a third away from the declared one. */
    private void compareWithDeclared(Action action, long units, String settings) {
        List<Long> runs = runs(action, settings);
        String key = action.name() + "\n" + key(settings);
        long declared = action.cost().total(units);
        if (runs.size() < RUNS_NEEDED || declared <= 0) {
            return;
        }
        long learnt = average(runs);
        Map<String, String> notes = watch(action.resource()).actionCosts;
        if (Math.abs(learnt - declared) * 3 > declared) {
            String under = key(settings).isEmpty() ? "" : " under \"" + settings + "\"";
            notes.put(key, "Possibly \"" + action.name() + "\" costs about " + learnt + " " + allowance(action.resource()).unit()
                    + under + ", not " + declared + " as declared.");
        } else {
            notes.remove(key);
        }
    }

    /** Whether a step-by-step action's cost is learnt here (3 runs or more under these settings). */
    private boolean learnt(Action action, String settings) {
        return action.mode() == Action.Mode.STEP_BY_STEP && runs(action, settings).size() >= RUNS_NEEDED;
    }

    private static long average(List<Long> runs) {
        return Math.round(runs.stream().mapToLong(Long::longValue).average().orElse(0));
    }

    private List<Long> runs(Action action, String settings) {
        allowance(action.resource());
        return saved.recentRuns(action.resource(), action.name(), key(settings), RUNS_AVERAGED);
    }

    private static String key(String settings) {
        return settings == null ? "" : settings;
    }

    /** Adds a spend to the action running now, if it's on this API. */
    private static void counted(String resource, long cost) {
        if (RUN.isBound() && RUN.get().resource().equals(resource)) {
            RUN.get().spent().addAndGet(cost);
        }
    }

    /**
     * Whether the API's count fell well beyond what Steward counted since it last said (more than 10, or 5% of the
     * limit): then warns, and logs it, that another app may be using the key.
     */
    private boolean jumped(Allowance a, Watch w, AllowanceStore.Row before, long left, Long limit, long thisCall) {
        long unexplained = before.left() - left - thisCall;
        long lim = limit != null ? limit : before.limit() != null ? before.limit() : a.limit();
        if (unexplained <= Math.max(10, lim / 20)) {
            return false;
        }
        long calls = w.countedSince + thisCall;
        w.jump = "The API's count fell " + unexplained + " more than our " + calls + " " + unit(a, calls)
                + " since its last answer: is another app using this key?";
        System.getLogger(Steward.class.getName()).log(System.Logger.Level.WARNING,
                a.resource() + ": the API's count fell " + unexplained + " more than our " + calls + " " + unit(a, calls)
                        + " since its last answer: is another app using this key?");
        return true;
    }

    /** "1 call", "2 calls". */
    private static String unit(Allowance a, long n) {
        String u = a.unit();
        return n == 1 && u.endsWith("s") ? u.substring(0, u.length() - 1) : u;
    }

    /** Whether this answer means the API refused the call as the allowance used up (Allowance.usedUp). */
    boolean usedUp(String resource, int status, Long retryAfterSeconds) {
        return allowance(resource).usedUp(status, retryAfterSeconds);
    }

    /**
     * The API refused a call because the allowance is used up: nothing was spent, and the count is put right from its
     * headers if it has them, else from the usage check if there is one, else by sending nothing until the Retry-After
     * or the reset. Not synchronised: the usage check may call the API.
     */
    public void refusedByApi(String resource, Function<String, String> header, Long retryAfterSeconds) {
        Allowance a = allowance(resource);
        if (Headers.number(Headers.value(header, a.headers().left())) != null) {
            rateLimited(resource, header);                 // its own count: taken as it is
            return;
        }
        if (rechecks.askNow(a)) {
            return;                                        // the usage check said
        }
        synchronized (this) {
            watch(resource).usedUpUntil = retryAfterSeconds != null ? clock.instant().plusSeconds(retryAfterSeconds)
                    : current(a).resetsAt();
        }
    }

    /** Asks the usage check first, outside the lock, when the API's own number is older than the re-check time. */
    private void recheckIfOld(String resource) {
        Allowance a = allowance(resource);
        Instant heard;
        synchronized (this) {
            heard = current(a).checkedAt();
        }
        rechecks.ifOld(a, heard);
    }

    /** What the usage check said: the API's count, and the check's own cost (Allowance.usageCost). */
    synchronized void checked(Allowance a, Allowance.Count c) {
        said(a.resource(), c.left(), c.limit(), c.resetsAt());
        if (a.usageCost() > 0) {
            AllowanceStore.Row r = current(a);
            saved.write(a.resource(), new AllowanceStore.Row(r.limit(), r.left() == null ? null : Math.max(0, r.left() - a.usageCost()),
                    r.resetsAt(), r.checkedAt(), r.spent() + a.usageCost()));
        }
    }

    /**
     * The API refused a call as too fast (429 Too Many Requests): nothing was spent, but what its headers say is still
     * taken (some APIs answer 429 when the allowance itself has run out).
     */
    public synchronized void rateLimited(String resource, Function<String, String> header) {
        Headers h = allowance(resource).headers();
        Instant reset = resetOf(Headers.value(header, h.reset()), h.resetIs());
        noteReset(allowance(resource), reset);
        said(resource, Headers.number(Headers.value(header, h.left())), Headers.number(Headers.value(header, h.limit())), reset);
    }

    /**
     * Asks the API for its count through the allowance's usage check (Allowance.usage), when it has one: e.g. after a
     * restart in memory. Not synchronised: the check may call the API.
     */
    public void catchUp(String resource) {
        Allowance a = allowance(resource);
        Allowance.Count c = a.usage();
        if (c != null) {
            checked(a, c);
        }
    }

    /** Catches up every API whose spending isn't known (StewardAutoConfiguration calls this at start-up). */
    public void catchUp() {
        for (String resource : List.copyOf(unsure)) {
            try {
                catchUp(resource);
            } catch (RuntimeException e) {          // its next answer will say instead
                System.getLogger(Steward.class.getName()).log(System.Logger.Level.WARNING,
                        "Couldn't read " + resource + "'s usage: " + e.getClass().getSimpleName());
            }
        }
    }

    // ---------------------------------------------------------------- showing it

    /** An answer's usage: what it spent and the allowance now. */
    public Usage usage(String resource, long spent) {
        Now n = now(resource);
        return new Usage(spent, n.left(), n.resetsAt());
    }

    /** Whether an action costing this fits now at the current priority, and its cost line (number first). */
    public Estimate estimate(String resource, long cost) {
        recheckIfOld(resource);
        Now n = now(resource);
        long can = available(resource, priority());
        boolean fits = cost <= can;
        return new Estimate(fits, cost, can, line(cost + " " + n.unit(), fits, can));
    }

    /** A cost line, number first: "12 calls · 538 left", or "600 calls needed, 538 left until it resets". */
    private static String line(String amount, boolean fits, long can) {
        return fits ? amount + " · " + can + " left" : amount + " needed, " + can + " left until it resets";
    }

    /**
     * Whether optional work (e.g. refreshing a cache) is worth doing now: yes while the allowance can take it at this
     * priority; and a hint to do it now when lots is unused and the reset is near (it would be lost anyway).
     */
    public synchronized Affordable affordable(String resource, long cost, Priority priority) {
        Now n = now(resource);
        long can = available(resource, priority);
        Allowance a = allowance(resource);
        boolean near = n.resetsAt() != null
                && Duration.between(clock.instant(), n.resetsAt()).compareTo(a.period().length().dividedBy(10)) <= 0;
        boolean plenty = n.left() >= n.limit() / 2;
        if (cost > can) {
            return new Affordable(false, cost + " " + n.unit() + " needed, " + can + " left at this priority", false);
        }
        return new Affordable(true, cost + " " + n.unit() + " · " + can + " left", near && plenty);
    }

    // ---------------------------------------------------------------- inside

    private Allowance allowance(String resource) {
        Allowance a = allowances.get(resource);
        if (a == null) {
            throw new IllegalArgumentException("No allowance declared for " + resource);
        }
        return a;
    }

    private Watch watch(String resource) {
        return watching.computeIfAbsent(resource, k -> new Watch());
    }

    /** What doesn't add up for an API: certain when the API said it, possible when inferred from a repeated pattern. */
    private List<Warning> warnings(Allowance a) {
        Watch w = watching.get(a.resource());
        List<Warning> out = new ArrayList<>();
        if (unsure.contains(a.resource())) {
            out.add(new Warning("Not checked since the restart: optional work waits until the API says its count.", true));
        }
        if (rechecks.failed(a.resource())) {
            out.add(new Warning("Couldn't read the API's count: its usage check failed, so this is Steward's own count.", true));
        }
        if (w == null) {
            return out;
        }
        if (w.usedUpUntil != null && clock.instant().isBefore(w.usedUpUntil)) {
            out.add(new Warning("The API refused a call as its allowance is used up: nothing is sent until " + w.usedUpUntil + ".", true));
        }
        if (w.jump != null) {
            out.add(new Warning(w.jump, false));
        }
        if (w.saidLimit != null && w.saidLimit != a.limit()) {
            out.add(new Warning("The API says its limit is " + w.saidLimit + "; declared " + a.limit() + ".", true));
        }
        if (w.answersWithoutHeaders >= HEADERS_MISSED) {
            out.add(new Warning("No usage headers read in the last " + w.answersWithoutHeaders
                    + " answers: possibly the wrong header names.", false));
        }
        long off = w.costs.stream().filter(c -> c[0] != c[1]).count();
        if (w.costs.size() >= DRIFT_SEEN && off >= DRIFT_SEEN) {
            long real = Math.round(w.costs.stream().mapToLong(c -> c[1]).average().orElse(0));
            long declared = Math.round(w.costs.stream().mapToLong(c -> c[0]).average().orElse(0));
            out.add(new Warning("Possibly calls cost about " + real + " " + a.unit() + " each lately, not " + declared
                    + " as declared.", false));
        }
        w.actionCosts.values().stream().sorted().forEach(text -> out.add(new Warning(text, false)));
        if (w.shortWindows >= DRIFT_SEEN) {
            out.add(new Warning("Possibly these headers are a rate limit's, not the allowance: their reset keeps "
                    + "coming round within the hour.", false));
        }
        long faster = w.drops.stream().filter(d -> d[1] < d[0]).count();
        if (w.drops.size() >= DRIFT_SEEN && faster >= DRIFT_SEEN) {
            long gap = w.drops.stream().mapToLong(d -> Math.max(0, d[0] - d[1])).sum();
            out.add(new Warning("Possibly something else is using this key: the API's count fell " + gap
                    + " more than our calls lately.", false));
        }
        return out;
    }

    private static void remember(Deque<long[]> runs, long[] run) {
        runs.addLast(run);
        while (runs.size() > DRIFT_RUNS) {
            runs.removeFirst();
        }
    }

    /**
     * A reset within the hour that keeps moving on (a minute's window rolling over) means the headers are a rate
     * limit's; a reset further off (a day's) starts the count again.
     */
    private void noteReset(Allowance a, Instant reset) {
        if (reset == null) {
            return;
        }
        Watch w = watch(a.resource());
        if (Duration.between(clock.instant(), reset).compareTo(Duration.ofHours(1)) > 0) {
            w.shortReset = null;
            w.shortWindows = 0;
            return;
        }
        if (w.shortReset != null && reset.isAfter(w.shortReset.plusSeconds(30))) {
            w.shortWindows++;
        }
        w.shortReset = reset;
    }

    private Instant resetOf(String v, Headers.Reset as) {
        if (v == null || v.isBlank() || as == null) {
            return null;
        }
        try {
            return switch (as) {
                case EPOCH_SECONDS -> Instant.ofEpochSecond(Long.parseLong(v.trim()));
                case SECONDS_FROM_NOW -> clock.instant().plusSeconds(Long.parseLong(v.trim()));
                case ISO_8601 -> Instant.parse(v.trim());
            };
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The saved row, started again if its period is over (or a new one if there's none). */
    private AllowanceStore.Row current(Allowance a) {
        Instant now = clock.instant();
        AllowanceStore.Row r = saved.read(a.resource()).orElse(null);
        if (r == null || r.resetsAt() == null || !now.isBefore(r.resetsAt())) {
            if (r != null && r.resetsAt() != null) {
                unsure.remove(a.resource());               // a new period: nothing's been spent in it
            }
            r = new AllowanceStore.Row(r == null ? null : r.limit(), null, a.period().next(now),
                    r == null ? null : r.checkedAt(), 0);
            saved.write(a.resource(), r);
            Watch w = watching.get(a.resource());
            if (w != null) {
                w.drops.clear();
                w.jump = null;
                w.countedSince = 0;
            }
        }
        return r;
    }
}
