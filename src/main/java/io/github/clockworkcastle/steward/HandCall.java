package io.github.clockworkcastle.steward;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

/**
 * A call defined by hand, without an interface (a vendor SDK's method, a request through Java's HttpClient), with
 * everything an endpoint's annotations say: cost, importance, stale-after, saver, pages, for-each values, after and
 * step by step. Define it once (a field or a bean), then call it, read it, or add its {@link #calls()} to a plan.
 * <pre>
 * var fixtures = steward.call("scores-api", "fixtures")
 *         .fetch((String league) -&gt; sdk.fixtures(league))
 *         .forEach(settings::leagues)
 *         .staleAfter(Duration.ofHours(6))
 *         .saveWith((league, list) -&gt; repo.saveAll(list));
 * fixtures.read("PL", () -&gt; repo.findByLeague("PL"));        // fetched only when stale
 * </pre>
 * Immutable: each option gives a new one. Core: no Spring.
 *
 * @param <A> its argument (a league, an id; a record when it needs several)
 * @param <R> its response
 */
public final class HandCall<A, R> {

    private static final int DIRECT_WARNING_AT = 10;
    /** What a countFrom's number is called, for Steward's reading of the API's numbers. */
    private static final String REMAINING = "remaining";

    /** {@code steward.call(resource, name)}, before {@code fetch} says what the call is. */
    public static final class Named {
        private final Steward steward;
        private final String resource, name;

        Named(Steward steward, String resource, String name) {
            this.steward = steward;
            this.resource = resource;
            this.name = name;
        }

        /** The call itself, from its argument: {@code fetch((String league) -> sdk.fixtures(league))}. */
        public <A, R> HandCall<A, R> fetch(Function<? super A, ? extends R> call) {
            return new HandCall<>(steward, resource, name, (a, page) -> call.apply(a), false);
        }

        /** A call that comes a page at a time, from its argument and the page (1 first): see {@link HandCall#pages}. */
        public <A, R> HandCall<A, R> fetchPage(BiFunction<? super A, Integer, ? extends R> call) {
            return new HandCall<>(steward, resource, name, call::apply, true);
        }
    }

    final Steward steward;
    final String resource, name;
    private final BiFunction<? super A, Integer, ? extends R> call;
    final boolean paged;
    private final Map<String, int[]> direct;               // shared by its copies: {day, times} per call
    Long cost;
    ToLongFunction<? super A> costOf;
    Priority importance;
    Duration staleAfter;
    Function<? super A, Duration> staleAfterOf;
    BiConsumer<? super A, ? super R> save;
    Predicate<? super A> has;
    int pagesAtMost = 1;
    Predicate<? super R> lastPage;
    Supplier<? extends Collection<? extends A>> values;
    LongSupplier upTo;
    HandCall<?, ?> after;
    boolean stepByStep;
    Function<? super R, Long> remainingOf;

    private HandCall(Steward steward, String resource, String name, BiFunction<? super A, Integer, ? extends R> call,
                     boolean paged) {
        this(steward, resource, name, call, paged, new ConcurrentHashMap<>());
    }

    private HandCall(Steward steward, String resource, String name, BiFunction<? super A, Integer, ? extends R> call,
                     boolean paged, Map<String, int[]> direct) {
        this.steward = steward;
        this.resource = resource;
        this.name = name;
        this.call = call;
        this.paged = paged;
        this.direct = direct;
    }

    // ---- what it is

    /** What one call costs (default: learnt from the API's numbers, 1 until then). */
    public HandCall<A, R> cost(long cost) {
        return with(c -> { c.cost = cost; c.costOf = null; });
    }

    /** What one call costs, from its argument: {@code cost(odds -> odds.markets().size())}. */
    public HandCall<A, R> cost(ToLongFunction<? super A> cost) {
        return with(c -> { c.costOf = cost; c.cost = null; });
    }

    /** How important its calls are: the priority they run at (default: the caller's, else NORMAL). */
    public HandCall<A, R> importance(Priority importance) {
        return with(c -> c.importance = importance);
    }

    /** How long after it's fetched its data goes stale and a read fetches again (StalenessPolicy.FOREVER: never). */
    public HandCall<A, R> staleAfter(Duration staleAfter) {
        return with(c -> c.staleAfter = staleAfter);
    }

    /** The same, from its argument, asked first (null: as the rules say): {@code season -> season.isPast() ? FOREVER : null}. */
    public HandCall<A, R> staleAfter(Function<? super A, Duration> staleAfter) {
        return with(c -> c.staleAfterOf = staleAfter);
    }

    /** Where its response goes: your code, given the argument and the response (each page, for pages). */
    public HandCall<A, R> saveWith(BiConsumer<? super A, ? super R> save) {
        return with(c -> c.save = save);
    }

    /** Whether its data is still where it was saved: false makes it due (an in-memory cache after a restart). */
    public HandCall<A, R> has(Predicate<? super A> has) {
        return with(c -> c.has = has);
    }

    /** It comes a page at a time (fetchPage): at most this many, until {@code last} says a page was the last. */
    public HandCall<A, R> pages(int atMost, Predicate<? super R> last) {
        if (!paged) {
            throw new IllegalStateException(name + ": pages need fetchPage((arg, page) -> ...), not fetch");
        }
        return with(c -> { c.pagesAtMost = Math.max(1, atMost); c.lastPage = last; });
    }

    /** One call for each of these, asked each time they're needed: {@code forEach(settings::leagues)}. */
    public HandCall<A, R> forEach(Supplier<? extends Collection<? extends A>> values) {
        return with(c -> c.values = values);
    }

    /** While its for-each values aren't known yet (empty), at most this many: estimates say "up to". */
    public HandCall<A, R> upTo(long most) {
        return upTo(() -> most);
    }

    public HandCall<A, R> upTo(LongSupplier most) {
        return with(c -> c.upTo = most);
    }

    /** Its for-each values come from what this call saves: a plan makes that one first. */
    public HandCall<A, R> after(HandCall<?, ?> first) {
        return with(c -> c.after = first);
    }

    /** A plan may make some of its calls, in order, stopping where the allowance can't take the next. */
    public HandCall<A, R> stepByStep() {
        return with(c -> c.stepByStep = true);
    }

    /** Where the response says the API's remaining count, when an SDK shows it: the count follows it, and costs are learnt from it. */
    public HandCall<A, R> countFrom(Function<? super R, Long> remaining) {
        return with(c -> c.remainingOf = remaining);
    }

    // ---- using it

    /** Makes the call now (every page): sent, counted, saved and noted. */
    public R call(A arg) {
        String key = key(arg);
        if (!Fetches.REFETCH.isBound() && !due(arg, Fetches.age(steward, resource, key), null)) {
            noteDirect(key);
        }
        return fetchNow(arg);
    }

    /** The data, fetched first if the call is due: {@code read("PL", () -> repo.findByLeague("PL"))}. */
    public <T> T read(A arg, Supplier<T> reader) {
        return readNow(arg, null, reader).value();
    }

    /** The same, stale after this long this time (a match day: 10 minutes). */
    public <T> T read(A arg, Duration staleAfter, Supplier<T> reader) {
        return readNow(arg, staleAfter, reader).value();
    }

    /** The same, with how old it is and whether it fetched or is stale: "updated 2 hours ago". */
    public <T> Endpoints.Read<T> readWithInfo(A arg, Supplier<T> reader) {
        return readNow(arg, null, reader);
    }

    /** Due now: the next read or plan fetches it (the app knows it changed). */
    public void evict(A arg) {
        steward.saved.evictFetch(resource, key(arg));
    }

    /** Its calls, as plan work: one for each for-each value, the due ones counted (all after plan.all()). */
    public HandCalls<A, R> calls() {
        return new HandCalls<>(this, null, 1);
    }

    // ---- the work

    private <T> Endpoints.Read<T> readNow(A arg, Duration override, Supplier<T> reader) {
        Duration age = Fetches.age(steward, resource, key(arg));
        boolean due = due(arg, age, override);
        if (!due || Fetches.SAVED_ONLY.isBound()) {
            return new Endpoints.Read<>(reader.get(), age, false, due);
        }
        try {
            fetchNow(arg);
        } catch (Steward.Refused low) {
            if (Fetches.usableWhenLow(steward, resource, age)) {
                return new Endpoints.Read<>(reader.get(), age, false, true);
            }
            throw low;
        }
        return new Endpoints.Read<>(reader.get(), Duration.ZERO, true, false);
    }

    /** Whether a call is due: never fetched, stale, its data gone, or asked for fresh. */
    boolean due(A arg, Duration age, Duration override) {
        return why(arg, age, override) != null;
    }

    /** Why a call is due (null: it isn't). */
    String why(A arg, Duration age, Duration override) {
        if (Fetches.REFETCH.isBound()) {
            return "asked for fresh";
        }
        if (has != null && !has.test(arg)) {
            return "not saved";
        }
        if (age == null) {
            return "never fetched";
        }
        Duration after = override != null ? override : staleAfterOf(arg);
        if (after == null) {
            return "no stale-after";
        }
        return age.compareTo(after) > 0 ? "stale" : null;
    }

    /** When it goes stale: its own rule from the argument, else the allowance's rule for its name, else its stale-after. */
    private Duration staleAfterOf(A arg) {
        Duration byArg = staleAfterOf == null ? null : staleAfterOf.apply(arg);
        if (byArg != null) {
            return byArg;
        }
        Duration rule = steward.allowance(resource).staleAfter().get(Allowance.CALL_RULE + name);
        return rule != null ? rule : staleAfter;
    }

    /** Fetches every page, saves each, and notes the call. */
    R fetchNow(A arg) {
        R last = null;
        int pages = 0;
        for (int page = 1; page <= pagesAtMost; page++) {
            last = once(arg, page);
            pages++;
            if (save != null) {
                save.accept(arg, last);
            }
            if (!paged || lastPage == null || lastPage.test(last)) {
                break;
            }
        }
        Fetches.noted(steward, resource, key(arg), pages);
        if (paged) {
            steward.saved.recordRun(resource, "pages:" + name, key(arg), pages, steward.clock.instant());
        }
        return last;
    }

    /** One request: checked, paced, sent, and counted (by a guard it goes through, else here), its cost learnt. */
    private R once(A arg, int page) {
        long c = cost(arg);
        Action action = Action.of(resource, name, Cost.each(c)).at(priority());
        AtomicBoolean guarded = new AtomicBoolean();
        R response = steward.run(new Job(action, 1, ""), () -> ScopedValue.where(Declared.COST, c)
                .where(Declared.GUARDED, guarded).call(() -> {
                    steward.pace(resource);
                    R r = call.apply(arg, page);
                    if (!guarded.get()) {
                        count(r, c);
                    }
                    return r;
                })).result();
        if (cost == null && costOf == null) {
            steward.watching.of(resource).actionCosts.remove(name + "\n");   // learnt, not declared: nothing to disagree with
        }
        return response;
    }

    /** Counts a call no guard counted: from what the response says is remaining (countFrom), else at its cost. */
    private void count(R response, long declared) {
        Long remaining = remainingOf == null ? null : remainingOf.apply(response);
        if (remaining == null) {
            steward.spent(resource, declared);
            return;
        }
        Answers.answered(steward, steward.allowance(resource), Headers.remaining(REMAINING),
                h -> REMAINING.equalsIgnoreCase(h) ? String.valueOf(remaining) : null, declared);
    }

    /** What one call costs: its own, else learnt from the API's numbers, else 1. */
    long cost(A arg) {
        if (costOf != null) {
            return costOf.applyAsLong(arg);
        }
        if (cost != null) {
            return cost;
        }
        return steward.likely(Action.of(resource, name, Cost.each(1)), 1, "");
    }

    Priority priority() {
        return importance != null ? importance : Steward.priority();
    }

    /** "fixtures(PL)": the fetch log's name for a call. */
    String key(A arg) {
        return name + "(" + (arg == null ? "" : String.valueOf(arg)) + ")";
    }

    /** How many pages a call takes: learnt (the average of its last 10 once there are 3, rounded up), else its most. */
    long pages(A arg) {
        if (!paged) {
            return 1;
        }
        List<Long> seen = steward.saved.recentRuns(resource, "pages:" + name, key(arg), 10);
        return seen.size() >= 3 ? (long) Math.ceil(seen.stream().mapToLong(Long::longValue).average().orElse(1)) : pagesAtMost;
    }

    boolean pagesLearnt(A arg) {
        return !paged || steward.saved.recentRuns(resource, "pages:" + name, key(arg), 3).size() >= 3;
    }

    private void noteDirect(String key) {
        int today = (int) LocalDate.ofInstant(steward.clock.instant(), ZoneOffset.UTC).toEpochDay();
        int[] c = direct.compute(key, (k, old) -> old == null || old[0] != today ? new int[] {today, 1} : new int[] {today, old[1] + 1});
        if (c[1] >= DIRECT_WARNING_AT) {
            steward.watching.of(resource).actionCosts.put("direct\n" + key, key + " called " + c[1]
                    + " times today while fresh: read it from where it's saved");
        }
    }

    private HandCall<A, R> with(java.util.function.Consumer<HandCall<A, R>> change) {
        HandCall<A, R> c = new HandCall<>(steward, resource, name, call, paged, direct);
        c.cost = cost;
        c.costOf = costOf;
        c.importance = importance;
        c.staleAfter = staleAfter;
        c.staleAfterOf = staleAfterOf;
        c.save = save;
        c.has = has;
        c.pagesAtMost = pagesAtMost;
        c.lastPage = lastPage;
        c.values = values;
        c.upTo = upTo;
        c.after = after;
        c.stepByStep = stepByStep;
        c.remainingOf = remainingOf;
        change.accept(c);
        return c;
    }
}
