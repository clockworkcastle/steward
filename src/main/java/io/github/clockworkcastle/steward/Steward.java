package io.github.clockworkcastle.steward;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Manages an app's limited APIs and priorities: their calls or credits. It refuses a call before it runs when the
 * allowance can't take it at the call's priority (optional work stops first, normal work at the reserve, essential
 * work may spend it), takes the API's own count from its responses, and learns what work really costs.
 *
 * <p>Which to use:
 * <table>
 *   <caption>Ways to spend an allowance</caption>
 *   <tr><th>You have</th><th>Use</th></tr>
 *   <tr><td>A Spring HTTP interface, a {@code RestClient} or Java's {@code HttpClient}</td>
 *       <td>nothing more: its calls are checked and counted ({@code AllowanceInterceptor}, {@code AllowanceHttpClient})</td></tr>
 *   <tr><td>A vendor SDK, or any call of your own</td>
 *       <td>{@link #spend(String) spend("scores-api").run(...)}, or {@code @Spends} on a Spring bean's method</td></tr>
 *   <tr><td>Work you've declared as an action</td>
 *       <td>{@link #run(StewardAction, java.util.function.Supplier) run(action, ...)}</td></tr>
 *   <tr><td>Background work that should stop first</td>
 *       <td>{@link #at(Priority, java.util.function.Supplier) Steward.at(Priority.OPTIONAL, ...)} around it</td></tr>
 *   <tr><td>A question: can I afford this?</td><td>{@link #estimate}</td></tr>
 *   <tr><td>Data you keep a copy of</td><td>{@link StewardEndpoints}: {@code endpoints.call(ScoresApi::fixtures, "PL").read(...)}</td></tr>
 * </table>
 * Tests: {@link #forTests(StewardAllowance...)}. Writing an adapter for another HTTP client: {@link #hooks()}.
 */
public class Steward {

    /** An allowance's balance: its limit, what's spent and remaining, the reserve, when it starts again, its warnings. */
    public record Balance(String resource, String label, String unit, long limit, long spent, long remaining, long reserve,
                          Instant resetsAt, Instant checkedAt, boolean fromApi, List<Warning> warnings, StewardAllowance.Mode mode) {

        /** What normal calls may still spend: remaining less the reserve (never below 0). */
        public long available() {
            return Math.max(0, remaining - reserve);
        }
    }

    /** One person's share of a pooled allowance: their ceiling, spent, left, its reset, and what's available to them now. */
    public record Share(String user, long limit, long spent, long remaining, Instant resetsAt, long available) {

    }

    /** Something Steward noticed: certain when the API said it, else possible (inferred from a repeated pattern). */
    public record Warning(String text, boolean certain) {
    }

    /** An answer's usage: what it spent, what's left, when it starts again. */
    public record Usage(long spent, long remaining, Instant resetsAt) {

    }

    /** Whether a planned action fits, and its cost line, e.g. "12 calls · 488 remaining". */
    /** What a run of an action spent, and why it stopped early (null: it finished). */
    public record Ran<T>(T result, long spent, String stopped) {

        public boolean finished() {
            return stopped == null;
        }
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
    private static final ScopedValue<Priority> PRIORITY = ScopedValue.newInstance();
    private static final ScopedValue<Run> RUN = ScopedValue.newInstance();
    private static final ScopedValue<String> USER = ScopedValue.newInstance();
    
    /**
     * An action running now, on an API: what it's spent so far (guarded calls and spends inside it add to it), and the
     * run it's inside, if any (an endpoint call inside an action): what it spends counts towards that run too.
     */
    private record Run(String resource, AtomicLong spent, Run outer) {
        boolean within(Object other) {
            for (Run r = this; r != null; r = r.outer()) {
                if (r == other) {
                    return true;
                }
            }
            return false;
        }
    }

    private final Map<String, StewardAllowance> allowances = new LinkedHashMap<>();
    final AllowanceStore saved;
    final Clock clock;
    final Watching watching = new Watching();
    volatile ActionRules rules;                                    // endpoints' @Stale(on), once there are endpoints
    /** APIs whose spending isn't known since the start (kept in memory): optional work waits for the API's count. */
    final Set<String> unsure = ConcurrentHashMap.newKeySet();
    /** Calls refused per API since the start (for metrics). */
    private final Map<String, AtomicLong> refusalCounts = new ConcurrentHashMap<>();

    private final Pacer pacer;
    private final Rechecks rechecks;
    private final Learnt learnt;
    final Estimates estimates;                                   // Offer reads it (package)
    private final Shares shares;
    private final Holds holds = new Holds();
    private final Levels levels = new Levels(this);
    private final History history;
    private final Hooks hooks = new Hooks(this);

    /** These allowances, kept here (the app's StewardAllowance beans, through StewardAutoConfiguration). */
    public Steward(List<StewardAllowance> allowances, AllowanceStore saved) {
        this(allowances, saved, Clock.systemUTC());
    }

    /**
     * For tests: these allowances kept in memory, each API's count taken as heard (all of its limit left), so optional
     * work runs as it would in a running app. {@code new Steward(...)} in memory waits for the API's count first.
     */
    public static Steward forTests(StewardAllowance... allowances) {
        return forTests(Clock.systemUTC(), allowances);
    }

    /** The same, at this clock's time. */
    public static Steward forTests(Clock clock, StewardAllowance... allowances) {
        Steward s = new Steward(List.of(allowances), new MemoryAllowanceStore(), clock);
        s.unsure.clear();
        return s;
    }

    /** At this clock's time (tests). */
    public Steward(List<StewardAllowance> allowances, AllowanceStore saved, Clock clock) {
        for (StewardAllowance a : allowances) {
            if (this.allowances.putIfAbsent(a.resource(), a) != null) {
                throw new IllegalArgumentException("Two allowances are named " + a.resource());
            }
            if (a.perUser() != null && a.mode() != StewardAllowance.Mode.POOLED) {
                throw new IllegalArgumentException(a.resource() + " has a per-user limit but isn't pooled (StewardAllowance.mode)");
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
        this.learnt = new Learnt(saved);
        this.estimates = new Estimates(this, learnt, clock);
        this.shares = new Shares(saved, clock);
        this.history = new History(saved);
        if (!saved.keepsAcrossRestarts()) {
            unsure.addAll(this.allowances.keySet());
        }
    }

    /** Runs work at a priority: calls through a guard (or spend without one) inside it count at that priority. */
    public static <T> T at(Priority priority, Supplier<T> work) {
        return ScopedValue.where(PRIORITY, priority).call(work::get);
    }

    /** The priority work is running at now (NORMAL outside Steward.at). */
    public static Priority priority() {
        return PRIORITY.isBound() ? PRIORITY.get() : Priority.NORMAL;
    }

    /**
     * Runs work for a person (a pooled allowance's per-user limit): calls inside count towards the pool and them, and
     * what's available inside is the smaller of what's left of their limit and what the pool can give. Work outside
     * any {@code as} (scheduled fetches, data everyone reads) is the pool's only. Pass an id, never personal data.
     */
    public static <T> T as(String user, Supplier<T> work) {
        return ScopedValue.where(USER, user).call(work::get);
    }

    /** Who work is running for now (null outside Steward.as). */
    public static String user() {
        return USER.isBound() ? USER.get() : null;
    }

    /** Which answers an API charges for (its allowance's Charges). */
    Charges charges(String resource) {
        return allowance(resource).charges();
    }

    /** What a call at this priority may still spend. */
    public synchronized long available(String resource, Priority priority) {
        Balance n = balance(resource);
        Watching.Watch w = watching.peek(resource);
        if (w != null && w.usedUp(clock.instant())) {
            return 0;                                      // the API said it's used up: nothing goes till then
        }
        long floor = switch (priority) {
            case ESSENTIAL -> 0;
            case NORMAL -> n.reserve();
            case OPTIONAL -> unsure.contains(resource) ? n.remaining()
                    : Math.max(n.reserve(), (long) Math.ceil(n.limit() * allowance(resource).optionalFloor()));
        };
        long pool = Math.max(0, n.remaining() - floor - holds.heldByOthers(resource, held -> RUN.isBound() && RUN.get().within(held)));
        StewardAllowance a = allowance(resource);
        return user() != null && Shares.limited(a) ? Math.min(pool, shares.left(a, user())) : pool;
    }

    /** A person's share of a pooled allowance now (IllegalArgumentException if it has no per-user limit). */
    public synchronized Share share(String resource, String user) {
        return ScopedValue.where(USER, (String) null).call(() -> shares.share(allowance(resource), user, available(resource, priority())));
    }

    /** Every declared allowance's balance, in declared order. */
    public synchronized List<Balance> all() {
        return allowances.keySet().stream().map(this::balance).toList();
    }

    /** An allowance's balance now (a new period starts it again); never calls the API. IllegalArgumentException for one not declared. */
    public synchronized Balance balance(String resource) {
        StewardAllowance a = allowance(resource);
        AllowanceStore.Row r = current(a);
        return new Balance(resource, a.label(), a.unit(), limitOf(a, r), r.spent(), leftOf(a, r), a.reserve(), r.resetsAt(), r.checkedAt(),
                r.remaining() != null && r.checkedAt() != null, history.withRunningOut(a, levels.withForecast(a, r, clock.instant(),
                watching.warnings(a, unsure.contains(resource), rechecks.failed(resource), clock.instant()))), a.mode());
    }

    /** Refuses (Steward.Refused: a 503 saying why) a call the allowance can't take now, at the current priority. */
    void check(String resource, long cost) {
        check(resource, cost, priority());
    }

    void check(String resource, long cost, Priority priority) {
        recheckIfOld(resource);
        checkNow(resource, cost, priority);
    }

    private synchronized void checkNow(String resource, long cost, Priority priority) {
        long can = available(resource, priority);
        if (cost > can) {
            Balance n = balance(resource);
            String held = switch (priority) {
                case ESSENTIAL -> "";
                case NORMAL -> n.reserve() > 0 ? " (" + n.reserve() + " kept spare)" : "";
                case OPTIONAL -> unsure.contains(resource) ? " for optional work (it waits for the API's count after a restart)"
                        : " for optional work (it stops below " + Math.round(allowance(resource).optionalFloor() * 100) + "%)";
            };
            StewardAllowance a = allowance(resource);
            if (user() != null && Shares.limited(a) && shares.left(a, user()) < cost && shares.left(a, user()) == can) {
                throw refuse(resource, shares.refusal(a, user()));      // their share ran out, not the pool
            }
            history.refused(resource, cost, priority, clock.instant());
            throw refuse(resource, Units.of(cost, n.unit()) + " needed, " + can + " remaining" + held + " until it resets");
        }
    }

    /**
     * What a client adapter or a test tells Steward (a response's headers, what the API said, a call to check first):
     * for writing an adapter of your own, or setting the count in a test. Apps don't need it otherwise.
     */
    public Hooks hooks() {
        return hooks;
    }

    /** Spending on a call you make yourself (no interface): {@code steward.spend("scores-api").cost(2).run(() -> sdk.odds("ev-1"))}. */
    public Spend spend(String resource) {
        allowance(resource);
        return new Spend(this, resource, 1, null, null);
    }


    /** Records what a call spent (for calls whose cost is known only once they've answered). */
    synchronized void spent(String resource, long cost) {
        StewardAllowance a = allowance(resource);
        charge(a, current(a), cost);
        watching.of(resource).countedSince += cost;
        counted(resource, cost);
    }

    /**
     * What the API itself said (null: it didn't say that): its count wins over ours. An answer that says nothing
     * changes nothing.
     */
    synchronized void said(String resource, Long remaining, Long limit, Instant resetsAt) {
        Answers.said(this, allowance(resource), remaining, limit, resetsAt);
    }

    /**
     * An answer to a call that was declared to cost {@code declared}: reads the API's numbers from its headers (as the
     * allowance says where they are), records the call's real cost (the API's cost header, else what was left before
     * less after, else the declared cost) and what's left, and notes anything that doesn't add up. The guard calls this
     * for every answer, errors included.
     */
    void answered(String resource, Function<String, String> header, long declared) {
        Answers.answered(this, allowance(resource), header, declared);
    }

    /**
     * Keeps an API's pace (StewardAllowance.pace), if it has one: returns once a call may go, waiting for a free slot, or
     * refuses (Refused) one that would wait longer than the pace allows. The guard and spend call it.
     */
    void pace(String resource) {
        try {
            pacer.keep(resource, allowance(resource).pace());
        } catch (Refused tooFast) {
            refusalCounts.computeIfAbsent(resource, k -> new AtomicLong()).incrementAndGet();
            throw tooFast;
        }
    }

    /** Calls refused on an API since the app started (the allowance couldn't take them, or too fast). */
    long refusals(String resource) {
        AtomicLong n = refusalCounts.get(resource);
        return n == null ? 0 : n.get();
    }

    private Refused refuse(String resource, String why) {
        refusalCounts.computeIfAbsent(resource, k -> new AtomicLong()).incrementAndGet();
        Watching.Watch w = watching.peek(resource);
        Instant until = w != null && w.usedUp(clock.instant()) ? w.usedUpUntil : balance(resource).resetsAt();
        Duration wait = until == null ? null : Duration.between(clock.instant(), until);
        return new Refused(why, wait == null || wait.isNegative() ? null : wait);
    }

    /** Waits with this instead of sleeping (tests). */
    void waitWith(Pacer.Waiting w) {
        pacer.waiting = w;
    }

    /** Says an action happened (free, or noticed): endpoints @Stale(on) it go stale, or are fetched now. */
    public void publish(StewardAction action) { ActionRules r = rules; if (r != null) { r.happened(action); } }
    /** Runs an action class (its @Spends and @Cost); once it finishes, it has happened (publish). */
    public <T> Ran<T> run(StewardAction action, Supplier<T> work) { return TypedActions.run(this, action, "", work); }

    /**
     * Runs a job: at its action's priority, every guarded call and spend inside it counts towards the run, and what the
     * run spent is recorded under the job's key ("every 120 s"), so its actual cost is learnt. An all-or-nothing action
     * is refused (Refused) before it starts unless its most fits; a step-by-step one stops where the allowance can't
     * take the next call, and says so (Ran.stopped). Only runs that finish are learnt from.
     */
    public <T> Ran<T> run(Work job, Supplier<T> work) {
        Job j = job.job();
        ActionInfo action = j.action();
        long units = j.count();
        String settings = j.key();
        Run run = new Run(action.resource(), new AtomicLong(), RUN.isBound() ? RUN.get() : null);
        if (action.mode() == ActionInfo.Mode.ALL_OR_NOTHING) {
            check(action.resource(), action.estimatedCost().total(units), action.priority());
        }
        if (action.held()) {
            holds.hold(run, action.resource(), likely(action, units, settings), run.spent()::get);   // released below
        }
        try {
            T result = ScopedValue.where(PRIORITY, action.priority()).where(RUN, run).call(work::get);
            synchronized (this) {
                saved.recordRun(action.resource(), action.name(), Learnt.key(settings), run.spent().get(), clock.instant());
                learnt.compareWithDeclared(action, units, settings, allowance(action.resource()).unit(),
                        watching.of(action.resource()).actionCosts);
            }
            return new Ran<>(result, run.spent().get(), null);
        } catch (Refused low) {
            if (action.mode() == ActionInfo.Mode.ALL_OR_NOTHING) {
                throw low;
            }
            return new Ran<>(null, run.spent().get(), "Stopped: " + low.getMessage());
        } finally {
            holds.release(run);
        }
    }

    /** What a run is likely to cost: the average of its last 10 runs under these settings once there are 3, else declared. */
    synchronized long likely(ActionInfo action, long units, String settings) {
        allowance(action.resource());
        return learnt.likely(action, units, settings);
    }

    /** The most a run has cost lately: the highest of its last 10 once there are 3, else declared. */
    synchronized long most(ActionInfo action, long units, String settings) {
        allowance(action.resource());
        return learnt.most(action, units, settings);
    }

    /**
     * How heavy work costing {@code each} is on this allowance: how many runs a period covers, against the app's bands
     * (inside Steward.as on a pooled allowance with a per-user limit: the person's limit).
     */
    /** What a level for a run costing {@code each} is worked out from, now (an Estimate's perRun). */
    synchronized Level.Basis levelBasis(String resource, long each) {
        return levels.basis(resource, each);
    }

    synchronized Level level(String resource, long each, Level.Bands bands) {
        return levels.level(resource, each, bands);
    }

    /** At the rate spent so far this period: when it would run out (null: it lasts, or too early to tell). */
    public synchronized Forecast forecast(String resource) {
        StewardAllowance a = allowance(resource);
        return levels.forecast(a, current(a), clock.instant());
    }

    /** The work about to be done, job by job, to estimate or confirm before it runs (its allowance is its jobs'). */
    public Plan plan() {
        return new Plan(this, estimates);
    }

    /** What an action counts as in a check or a plan: all-or-nothing at its most, step-by-step at its likely cost. */
    long planned(ActionInfo action, long units, String settings) {
        return action.mode() == ActionInfo.Mode.ALL_OR_NOTHING ? action.estimatedCost().total(units) : likely(action, units, settings);
    }

    /** Adds a spend to the action running now, if it's on this API, and to the person it's for (Steward.as). */
    void counted(String resource, long cost) {
        for (Run r = RUN.isBound() ? RUN.get() : null; r != null; r = r.outer()) {   // and every run it's inside
            if (r.resource().equals(resource)) {
                r.spent().addAndGet(cost);
            }
        }
        StewardAllowance a = allowance(resource);
        if (user() != null && Shares.limited(a)) {
            shares.add(a, user(), cost);
        }
    }

    /** Whether this answer means the API refused the call as the allowance used up (StewardAllowance.usedUp). */
    boolean usedUp(String resource, int status, Long retryAfterSeconds) {
        return allowance(resource).usedUp(status, retryAfterSeconds);
    }

    /**
     * The API refused a call because the allowance is used up: nothing was spent, and the count is put right from its
     * headers if it has them, else from the usage check if there is one, else by sending nothing until the Retry-After
     * or the reset. Not synchronised: the usage check may call the API.
     */
    void refusedByApi(String resource, Function<String, String> header, Long retryAfterSeconds) {
        rechecks.refusedByApi(allowance(resource), header, retryAfterSeconds);
    }

    /** Sends nothing on this API until then (the API refused a call as used up; null: until the reset). */
    synchronized void usedUpUntil(StewardAllowance a, Instant until) {
        watching.of(a.resource()).usedUpUntil = until != null ? until : current(a).resetsAt();
    }

    /** Asks the usage check first, outside the lock, when the API's own number is older than the re-check time. */
    void recheckIfOld(String resource) {
        StewardAllowance a = allowance(resource);
        Instant heard;
        synchronized (this) {
            heard = current(a).checkedAt();
        }
        rechecks.ifOld(a, heard);
    }

    /** What the usage check said: the API's count, and the check's own cost (StewardAllowance.usageCost). */
    synchronized void checked(StewardAllowance a, StewardAllowance.Count c) {
        said(a.resource(), c.remaining(), c.limit(), c.resetsAt());
        if (a.usageCost() > 0) {
            charge(a, current(a), a.usageCost());
        }
    }

    /** Takes a cost off what's left (when the API has said it) and adds it to what's spent. */
    private void charge(StewardAllowance a, AllowanceStore.Row r, long cost) {
        saved.write(a.resource(), new AllowanceStore.Row(r.limit(), r.remaining() == null ? null : Math.max(0, r.remaining() - cost),
                r.resetsAt(), r.checkedAt(), r.spent() + cost));
    }

    /** The limit: the API's when it has said it, else the declared one (the fallback). */
    static long limitOf(StewardAllowance a, AllowanceStore.Row r) {
        return r.limit() != null ? r.limit() : a.limit();
    }

    /** What's left: the API's number when it has said it (less what's been spent since), else the limit less what's spent. */
    static long leftOf(StewardAllowance a, AllowanceStore.Row r) {
        return r.remaining() != null ? r.remaining() : Math.max(0, limitOf(a, r) - r.spent());
    }

    /** A Retry-After header's seconds from now (a number, or an HTTP date). */
    Long retryAfterSeconds(String header) {
        return Headers.retryAfterSeconds(header, clock.instant());
    }

    /**
     * The API refused a call as too fast (429 Too Many Requests): nothing was spent, but what its headers say is still
     * taken (some APIs answer 429 when the allowance itself has run out).
     */
    synchronized void rateLimited(String resource, Function<String, String> header) {
        Answers.rateLimited(this, allowance(resource), header);
    }

    /** Asks the API's usage check now (StewardAllowance.usage), if it has one. A failure is logged and warned, never thrown. */
    void catchUp(String resource) {
        rechecks.askNow(allowance(resource));     // a failure is logged and warned, as for any re-check
    }

    /** Catches up every API whose spending isn't known (StewardAutoConfiguration calls this at start-up). */
    void catchUp() {
        List.copyOf(unsure).forEach(this::catchUp);
    }

    /** An answer's usage: what it spent and the allowance now. */
    Usage usage(String resource, long spent) {
        return estimates.usage(resource, spent);
    }

    /**
     * Whether work is affordable now, what it costs, how many more fit, its line, and the choices to put to the person:
     * one Estimate, for an action, {@code action.times(n)}, {@code action.every(..).over(..)} or a calls list. Spends nothing.
     */
    public Estimate estimate(Work work) {
        return plan().add(work).estimate();
    }

    /** The same for an action class (with what it sets off straight away). */
    public Estimate estimate(StewardAction action) {
        return plan().add(action).estimate();
    }

    /** The same for a cost with no action behind it, at the current priority (Steward.at). */
    public Estimate estimate(String resource, long cost) {
        recheckIfOld(resource);
        return plan().add(new Job(ActionInfo.of(resource, "work", Cost.each(1)).at(priority()), cost, "")).estimate();
    }

    StewardAllowance allowance(String resource) {
        StewardAllowance a = allowances.get(resource);
        if (a == null) {
            throw new IllegalArgumentException("No allowance declared for " + resource);
        }
        return a;
    }

    /** The saved row, started again if its period is over (or a new one if there's none). */
    AllowanceStore.Row current(StewardAllowance a) {
        Instant now = clock.instant();
        AllowanceStore.Row r = saved.read(a.resource()).orElse(null);
        if (r == null || r.resetsAt() == null || !now.isBefore(r.resetsAt())) {
            if (r != null && r.resetsAt() != null) {
                unsure.remove(a.resource());               // a new period: nothing's been spent in it
                history.closed(a, r);
            }
            r = new AllowanceStore.Row(r == null ? null : r.limit(), null, a.period().next(now),
                    r == null ? null : r.checkedAt(), 0);
            saved.write(a.resource(), r);
            watching.newPeriod(a.resource());
        }
        return r;
    }
}
