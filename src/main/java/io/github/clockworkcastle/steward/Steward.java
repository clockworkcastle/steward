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
 * Spends a small API allowance on what matters. It refuses a call before it's sent when the allowance can't take it
 * at the call's priority (optional work stops first, normal work at the reserve, essential work may spend it),
 * records what calls really cost (from the API's answers when they say), takes the API's own count when it gives one,
 * starts again each period, and keeps it in the database across restarts: an answer that says nothing wipes nothing.
 * It warns when its numbers and the API's disagree, saying how sure it is.
 * <p>Kept in the app's database, or in memory: after a restart in memory it doesn't know what was spent, so optional
 * work waits until the API says its count (its next answer, or its usage check: catchUp).
 * <p>Made by StewardAutoConfiguration from the app's Allowance beans; needs only the JDK and Spring.
 */
public class Steward {

    /** An allowance now, with any warnings about it. */
    public record Now(String api, String label, String unit, long limit, long spent, long left, long reserve,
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

    /** A call refused because the allowance can't take it (a 503: Steward says why). */
    public static class Refused extends IllegalStateException {
        Refused(String why) {
            super(why);
        }
    }

    /** Whether optional work is worth doing now, why, and whether it's a good time to (lots unused, the reset near). */
    public record Affordable(boolean yes, String why, boolean useItOrLoseIt) {
    }

    private static final ScopedValue<Priority> PRIORITY = ScopedValue.newInstance();
    private static final ScopedValue<Run> RUN = ScopedValue.newInstance();
    private static final int HEADERS_MISSED = 20, DRIFT_RUNS = 5, DRIFT_SEEN = 3, RUNS_AVERAGED = 10, RUNS_NEEDED = 3;

    /** An action running now, on an API: what it's spent so far (guarded calls and spends inside it add to it). */
    private record Run(String api, AtomicLong spent) {
    }

    private final Map<String, Allowance> allowances = new LinkedHashMap<>();
    private final AllowanceStore saved;
    private final Clock clock;
    private final Map<String, Watch> watching = new ConcurrentHashMap<>();
    /** APIs whose spending isn't known since the start (kept in memory): optional work waits for the API's count. */
    private final Set<String> unsure = ConcurrentHashMap.newKeySet();
    /** Calls refused per API since the start (for metrics). */
    private final Map<String, AtomicLong> refused = new ConcurrentHashMap<>();

    /** What's been noticed about an API's answers since the app started (not kept: patterns are re-learnt). */
    private static final class Watch {
        int answersWithoutHeaders;
        final Deque<long[]> costs = new ArrayDeque<>();       // [declared, real], newest last
        final Deque<long[]> drops = new ArrayDeque<>();       // [expected left, the API's left]
        Long saidLimit;
        final Map<String, String> actionCosts = new ConcurrentHashMap<>();    // per action and settings: learnt far from declared
        Instant shortReset;                                   // the last reset seen within the hour
        int shortWindows;                                     // times it came round again since
    }

    /** Waits between paced calls (tests replace it, to move their clock instead). */
    interface Waiting {
        void sleep(Duration d) throws InterruptedException;
    }

    private final Map<String, Deque<Instant>> paced = new ConcurrentHashMap<>();
    private Waiting waiting = d -> Thread.sleep(d);

    /** These allowances, kept here (the app's Allowance beans, through StewardAutoConfiguration). */
    public Steward(List<Allowance> allowances, AllowanceStore saved) {
        this(allowances, saved, Clock.systemUTC());
    }

    /** At this clock's time (tests). */
    public Steward(List<Allowance> allowances, AllowanceStore saved, Clock clock) {
        allowances.forEach(a -> this.allowances.put(a.api(), a));
        this.saved = saved;
        this.clock = clock;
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
    Charges charges(String api) {
        return allowance(api).charges();
    }

    /** What a call at this priority may still spend. */
    public synchronized long available(String api, Priority priority) {
        Now n = now(api);
        long floor = switch (priority) {
            case ESSENTIAL -> 0;
            case NORMAL -> n.reserve();
            case OPTIONAL -> unsure.contains(api) ? n.left()
                    : Math.max(n.reserve(), (long) Math.ceil(n.limit() * allowance(api).optionalFloor()));
        };
        return Math.max(0, n.left() - floor);
    }

    // ---------------------------------------------------------------- the allowance now

    /** Every declared allowance now, in declared order. */
    public synchronized List<Now> all() {
        return allowances.keySet().stream().map(this::now).toList();
    }

    /** One allowance now (a new period starts it again). IllegalArgumentException for one not declared. */
    public synchronized Now now(String api) {
        Allowance a = allowance(api);
        AllowanceStore.Row r = current(a);
        long limit = r.limit() != null ? r.limit() : a.limit();
        long left = r.left() != null ? r.left() : Math.max(0, limit - r.spent());
        return new Now(api, a.label(), a.unit(), limit, r.spent(), left, a.reserve(), r.resetsAt(), r.checkedAt(),
                r.left() != null && r.checkedAt() != null, warnings(a));
    }

    // ---------------------------------------------------------------- spending

    /** Refuses (IllegalStateException: a 503 saying why) a call the allowance can't take now, at the current priority. */
    public void check(String api, long cost) {
        check(api, cost, priority());
    }

    public synchronized void check(String api, long cost, Priority priority) {
        long can = available(api, priority);
        if (cost > can) {
            Now n = now(api);
            String held = switch (priority) {
                case ESSENTIAL -> "";
                case NORMAL -> n.reserve() > 0 ? " (" + n.reserve() + " kept spare)" : "";
                case OPTIONAL -> unsure.contains(api) ? " for optional work (it waits for the API's count after a restart)"
                        : " for optional work (it stops below " + Math.round(allowance(api).optionalFloor() * 100) + "%)";
            };
            throw refuse(api, cost + " " + n.unit() + " needed, " + can + " left" + held + " until it resets");
        }
    }

    /** Runs a call only if the allowance can take it at the current priority, then records it. A call that throws spends nothing. */
    public <T> T spend(String api, long cost, Supplier<T> call) {
        return spend(api, cost, priority(), call);
    }

    public <T> T spend(String api, long cost, Priority priority, Supplier<T> call) {
        check(api, cost, priority);
        pace(api);
        T answer = call.get();
        spent(api, cost);
        return answer;
    }

    /**
     * Runs a call that might cost up to {@code most}, then records what its answer says it cost: e.g. nothing for an
     * empty list, when only the app can tell. Checked at the most, at the current priority.
     */
    public <T> T spend(String api, long most, Supplier<T> call, ToLongFunction<T> cost) {
        check(api, most, priority());
        pace(api);
        T answer = call.get();
        spent(api, cost.applyAsLong(answer));
        return answer;
    }

    /** Records what a call spent (for calls whose cost is known only once they've answered). */
    public synchronized void spent(String api, long cost) {
        Allowance a = allowance(api);
        AllowanceStore.Row r = current(a);
        saved.write(api, new AllowanceStore.Row(r.limit(), r.left() == null ? null : Math.max(0, r.left() - cost),
                r.resetsAt(), r.checkedAt(), r.spent() + cost));
        counted(api, cost);
    }

    /**
     * What the API itself said (null: it didn't say that): its count wins over ours. An answer that says nothing
     * changes nothing.
     */
    public synchronized void said(String api, Long left, Long limit, Instant resetsAt) {
        if (left == null && limit == null && resetsAt == null) {
            return;
        }
        Allowance a = allowance(api);
        AllowanceStore.Row r = current(a);
        if (limit != null) {
            watch(api).saidLimit = limit;
        }
        if (left != null) {
            unsure.remove(api);
        }
        saved.write(api, new AllowanceStore.Row(limit != null ? limit : r.limit(), left != null ? left : r.left(),
                resetsAt != null ? resetsAt : r.resetsAt(), clock.instant(), r.spent()));
    }

    /**
     * An answer to a call that was declared to cost {@code declared}: reads the API's numbers from its headers (as the
     * allowance says where they are), records the call's real cost (the API's cost header, else what was left before
     * less after, else the declared cost) and what's left, and notes anything that doesn't add up. The guard calls this
     * for every answer, errors included.
     */
    public synchronized void answered(String api, Function<String, String> header, long declared) {
        Allowance a = allowance(api);
        Headers h = a.headers();
        Long left = number(read(header, h.left())), limit = number(read(header, h.limit())), cost = number(read(header, h.cost()));
        Instant reset = resetOf(read(header, h.reset()), h.resetIs());
        noteReset(a, reset);
        AllowanceStore.Row before = current(a);
        Watch w = watch(api);
        boolean heard = left != null || limit != null || cost != null || reset != null;
        w.answersWithoutHeaders = h.any() && !heard ? w.answersWithoutHeaders + 1 : 0;
        long expectedBefore = before.left() != null ? before.left() : Math.max(0, (before.limit() != null ? before.limit() : a.limit()) - before.spent());
        long real = cost != null ? cost : left != null && before.left() != null ? Math.max(0, before.left() - left) : declared;
        remember(w.costs, new long[] {declared, real});
        if (left != null && before.left() != null) {
            remember(w.drops, new long[] {expectedBefore - real, left});
        }
        if (limit != null) {
            w.saidLimit = limit;
        }
        if (left != null) {
            unsure.remove(api);
        }
        saved.write(api, new AllowanceStore.Row(limit != null ? limit : before.limit(),
                left != null ? left : before.left() == null ? null : Math.max(0, before.left() - real),
                reset != null ? reset : before.resetsAt(), heard ? clock.instant() : before.checkedAt(), before.spent() + real));
        counted(api, real);
    }

    /**
     * Keeps an API's pace (Allowance.pace), if it has one: returns once a call may go, waiting for a free slot, or
     * refuses (Refused) one that would wait longer than the pace allows. The guard and spend call it.
     */
    public void pace(String api) {
        Pace pace = allowance(api).pace();
        if (!pace.any()) {
            return;
        }
        Deque<Instant> recent = paced.computeIfAbsent(api, k -> new ArrayDeque<>());
        synchronized (recent) {                                   // waiters queue here, one slot each
            while (true) {
                Instant now = clock.instant();
                while (!recent.isEmpty() && !recent.peekFirst().isAfter(now.minus(pace.per()))) {
                    recent.removeFirst();
                }
                if (recent.size() < pace.calls()) {
                    recent.addLast(now);
                    return;
                }
                Duration wait = Duration.between(now, recent.peekFirst().plus(pace.per()));
                if (wait.compareTo(pace.longestWait()) > 0) {
                    throw refuse(api, "Too fast: " + pace.text() + ", the next can go in " + wait.toSeconds() + " s");
                }
                try {
                    waiting.sleep(wait);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new Refused("Stopped while waiting to keep " + pace.text());
                }
            }
        }
    }

    /** Calls refused on an API since the app started (the allowance couldn't take them, or too fast). */
    public long refusals(String api) {
        AtomicLong n = refused.get(api);
        return n == null ? 0 : n.get();
    }

    private Refused refuse(String api, String why) {
        refused.computeIfAbsent(api, k -> new AtomicLong()).incrementAndGet();
        return new Refused(why);
    }

    /** Waits with this instead of sleeping (tests). */
    void waitWith(Waiting w) {
        this.waiting = w;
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
        Run run = new Run(action.api(), new AtomicLong());
        if (action.mode() == Action.Mode.ALL_OR_NOTHING) {
            check(action.api(), action.cost().total(units), action.priority());
        }
        try {
            T result = ScopedValue.where(PRIORITY, action.priority()).where(RUN, run).call(work::get);
            synchronized (this) {
                saved.recordRun(action.api(), action.name(), key(settings), run.spent().get(), clock.instant());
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
        return runs.size() >= RUNS_NEEDED ? Math.round(runs.stream().mapToLong(Long::longValue).average().orElse(0))
                : action.cost().total(units);
    }

    /**
     * Whether an action fits now at its priority, and its line, number first: "6 calls · 902 left", "up to 75 calls
     * · 902 left", "about 81 calls · 902 left" (learnt from its runs), or "75 calls needed, 60 left until it resets".
     * All-or-nothing actions count at their most, step-by-step ones at their likely cost.
     */
    public synchronized Estimate estimate(Action action, long units, String settings) {
        Now n = now(action.api());
        long can = available(action.api(), action.priority());
        long cost = planned(action, units, settings);
        boolean learnt = action.mode() == Action.Mode.STEP_BY_STEP && runs(action, settings).size() >= RUNS_NEEDED;
        String amount = (learnt ? "about " : action.upTo() ? "up to " : "") + cost + " " + n.unit();
        boolean fits = cost <= can;
        return new Estimate(fits, cost, can, fits ? amount + " · " + can + " left" : amount + " needed, " + can + " left until it resets");
    }

    /**
     * How many more runs of an action fit now, at its priority: what's left divided by what a run costs (learnt from
     * its runs under these settings, once there are 3), e.g. "about 3 more (81 calls each, 262 left)". "At least" for
     * an "up to" action, counted at its most.
     */
    public synchronized Room room(Action action, long units, String settings) {
        Now n = now(action.api());
        long can = available(action.api(), action.priority());
        long each = planned(action, units, settings);
        boolean learnt = action.mode() == Action.Mode.STEP_BY_STEP && runs(action, settings).size() >= RUNS_NEEDED;
        if (each <= 0) {
            return new Room(Long.MAX_VALUE, 0, can, "costs nothing (" + can + " " + n.unit() + " left)");
        }
        long times = can / each;
        String about = learnt ? "about " : action.upTo() ? "at least " : "";
        return new Room(times, each, can, about + times + " more (" + each + " " + n.unit() + " each, " + can + " left)");
    }

    /** A plan of actions on this API, to add up before they run. */
    public Plan plan(String api) {
        allowance(api);
        return new Plan(this, api);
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
        long learnt = Math.round(runs.stream().mapToLong(Long::longValue).average().orElse(0));
        Map<String, String> notes = watch(action.api()).actionCosts;
        if (Math.abs(learnt - declared) * 3 > declared) {
            String under = key(settings).isEmpty() ? "" : " under \"" + settings + "\"";
            notes.put(key, "Possibly \"" + action.name() + "\" costs about " + learnt + " " + allowance(action.api()).unit()
                    + under + ", not " + declared + " as declared.");
        } else {
            notes.remove(key);
        }
    }

    private List<Long> runs(Action action, String settings) {
        allowance(action.api());
        return saved.recentRuns(action.api(), action.name(), key(settings), RUNS_AVERAGED);
    }

    private static String key(String settings) {
        return settings == null ? "" : settings;
    }

    /** Adds a spend to the action running now, if it's on this API. */
    private static void counted(String api, long cost) {
        if (RUN.isBound() && RUN.get().api().equals(api)) {
            RUN.get().spent().addAndGet(cost);
        }
    }

    /**
     * The API refused a call as too fast (429 Too Many Requests): nothing was spent, but what its headers say is still
     * taken (some APIs answer 429 when the allowance itself has run out).
     */
    public synchronized void refused(String api, Function<String, String> header) {
        Headers h = allowance(api).headers();
        Instant reset = resetOf(read(header, h.reset()), h.resetIs());
        noteReset(allowance(api), reset);
        said(api, number(read(header, h.left())), number(read(header, h.limit())), reset);
    }

    /**
     * Asks the API for its count through the allowance's usage check (Allowance.usage), when it has one: e.g. after a
     * restart in memory. Not synchronised: the check may call the API.
     */
    public void catchUp(String api) {
        Allowance.Count c = allowance(api).usage();
        if (c != null) {
            said(api, c.left(), c.limit(), c.resetsAt());
        }
    }

    /** Catches up every API whose spending isn't known (StewardAutoConfiguration calls this at start-up). */
    public void catchUp() {
        for (String api : List.copyOf(unsure)) {
            try {
                catchUp(api);
            } catch (RuntimeException e) {          // its next answer will say instead
                System.getLogger(Steward.class.getName()).log(System.Logger.Level.WARNING,
                        "Couldn't read " + api + "'s usage: " + e.getClass().getSimpleName());
            }
        }
    }

    // ---------------------------------------------------------------- showing it

    /** An answer's usage: what it spent and the allowance now. */
    public Usage usage(String api, long spent) {
        Now n = now(api);
        return new Usage(spent, n.left(), n.resetsAt());
    }

    /** Whether an action costing this fits now at the current priority, and its cost line (number first). */
    public Estimate estimate(String api, long cost) {
        Now n = now(api);
        long can = available(api, priority());
        boolean fits = cost <= can;
        String text = fits ? cost + " " + n.unit() + " · " + can + " left"
                : cost + " " + n.unit() + " needed, " + can + " left until it resets";
        return new Estimate(fits, cost, can, text);
    }

    /**
     * Whether optional work (e.g. refreshing a cache) is worth doing now: yes while the allowance can take it at this
     * priority; and a hint to do it now when lots is unused and the reset is near (it would be lost anyway).
     */
    public synchronized Affordable affordable(String api, long cost, Priority priority) {
        Now n = now(api);
        long can = available(api, priority);
        Allowance a = allowance(api);
        boolean near = n.resetsAt() != null
                && Duration.between(clock.instant(), n.resetsAt()).compareTo(a.period().length().dividedBy(10)) <= 0;
        boolean plenty = n.left() >= n.limit() / 2;
        if (cost > can) {
            return new Affordable(false, cost + " " + n.unit() + " needed, " + can + " left at this priority", false);
        }
        return new Affordable(true, cost + " " + n.unit() + " · " + can + " left", near && plenty);
    }

    // ---------------------------------------------------------------- inside

    private Allowance allowance(String api) {
        Allowance a = allowances.get(api);
        if (a == null) {
            throw new IllegalArgumentException("No allowance declared for " + api);
        }
        return a;
    }

    private Watch watch(String api) {
        return watching.computeIfAbsent(api, k -> new Watch());
    }

    /** What doesn't add up for an API: certain when the API said it, possible when inferred from a repeated pattern. */
    private List<Warning> warnings(Allowance a) {
        Watch w = watching.get(a.api());
        List<Warning> out = new ArrayList<>();
        if (unsure.contains(a.api())) {
            out.add(new Warning("Not checked since the restart: optional work waits until the API says its count.", true));
        }
        if (w == null) {
            return out;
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
            double avg = w.costs.stream().mapToLong(c -> c[1]).average().orElse(0);
            out.add(new Warning("Possibly calls cost more than declared: about " + Math.round(avg) + " " + a.unit()
                    + " each lately.", false));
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
        Watch w = watch(a.api());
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

    /** A header's value; "Name;key" is the key parameter of a structured header's first item. */
    private static String read(Function<String, String> header, String name) {
        if (name == null) {
            return null;
        }
        int semi = name.indexOf(';');
        if (semi < 0) {
            return header.apply(name);
        }
        String value = header.apply(name.substring(0, semi));
        return value == null ? null : parameter(value, name.substring(semi + 1));
    }

    /** A parameter of a structured header's first item: r is 15 in {@code "default";r=15;t=23}. */
    static String parameter(String value, String key) {
        for (String part : value.split(",", 2)[0].split(";")) {
            String p = part.trim();
            if (p.startsWith(key + "=")) {
                return p.substring(key.length() + 1).replace("\"", "").trim();
            }
        }
        return null;
    }

    private static Long number(String v) {
        try {
            return v == null || v.isBlank() ? null : Long.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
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
        AllowanceStore.Row r = saved.read(a.api()).orElse(null);
        if (r == null || r.resetsAt() == null || !now.isBefore(r.resetsAt())) {
            if (r != null && r.resetsAt() != null) {
                unsure.remove(a.api());               // a new period: nothing's been spent in it
            }
            r = new AllowanceStore.Row(r == null ? null : r.limit(), null, a.period().next(now),
                    r == null ? null : r.checkedAt(), 0);
            saved.write(a.api(), r);
            Watch w = watching.get(a.api());
            if (w != null) {
                w.drops.clear();
            }
        }
        return r;
    }
}
