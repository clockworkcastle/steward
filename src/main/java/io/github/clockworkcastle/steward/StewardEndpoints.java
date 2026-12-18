package io.github.clockworkcastle.steward;

import java.io.Serializable;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;


import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.HashMap;
import java.util.HashSet;
import java.util.OptionalLong;

/**
 * An API's endpoints, from its Spring HTTP service interface: every call the app can make (its {@code @ForEach}
 * values), which are due (the fetch log and the allowance's stale-after rules), what they cost, and where their
 * responses go ({@code @SaveWith}). Calls of the interface are checked, counted, saved and logged; reads fetch first
 * only when due; plans take {@link #calls} like any work. In Spring Boot it sets itself up for each HTTP service group
 * named like an allowance; elsewhere {@link #register} wraps a client built by hand.
 * <pre>
 * List&lt;Fixture&gt; pl = endpoints.call(ScoresApi::fixtures, "PL").read(() -&gt; fixtures.findByLeague("PL"));
 * steward.plan().add(endpoints.calls(ScoresApi::fixtures)).estimate();   // "2 calls · 902 remaining · fits 451 times"
 * </pre>
 */
public final class StewardEndpoints {

    private static final System.Logger LOG = System.getLogger(StewardEndpoints.class.getName());

    /** An endpoint method as a reference: {@code ScoresApi::fixtures}. */
    public interface M1<A, R> extends Serializable { R call(A api); }
    public interface M2<A, P, R> extends Serializable { R call(A api, P p); }
    public interface M3<A, P, Q, R> extends Serializable { R call(A api, P p, Q q); }
    public interface M4<A, P, Q, S, R> extends Serializable { R call(A api, P p, Q q, S s); }

    /** What a read gave, how old it is, whether it fetched just now, and whether it's stale (the allowance was low). */
    public record Read<T>(T value, Duration age, boolean fetched, boolean stale) {
    }

    /** One call of an endpoint: "ScoresApi.fixtures" and its values by parameter name. A rule may take it in place of a record. */
    public record Call(String endpoint, Map<String, Object> args) {
        /** A value by its parameter's name (null: none). */
        public Object arg(String name) {
            return args.get(name);
        }

        /** The same, as text (null: none). */
        public String text(String name) {
            Object v = args.get(name);
            return v == null ? null : v.toString();
        }

        /** The same, as a number (null: none, or not a number). */
        public Long number(String name) {
            Object v = args.get(name);
            if (v instanceof Number n) {
                return n.longValue();
            }
            try {
                return v == null ? null : Long.valueOf(v.toString().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** Whether a call is due, how old what was saved is (null: never fetched), and why, in words. */
    record State(boolean due, Duration age, String why) {
    }

    final Steward steward;
    final EndpointRules rules;
    final Map<Method, Endpoint> endpoints = new ConcurrentHashMap<>();
    final Map<Class<?>, String> groups = new ConcurrentHashMap<>();               // interface → allowance
    private final EndpointFetcher fetcher;
    private volatile StalenessPolicy policy;
    volatile CallNames names;
    final ActionRules on = new ActionRules(this);

    /**
     * Outside Spring Boot: the instances the endpoints' rules name ({@code @ForEach(Leagues.class)} → a
     * {@code Leagues}); a rule class not given is made with its no-argument constructor.
     */
    public StewardEndpoints(Steward steward, Object... rules) {
        this(steward, null, Runnable::run);
        use(rules);
    }

    /**
     * {@code finder}: a rule class's instance (Spring Boot: a bean, else one built with its dependencies); {@code tx}
     * runs a save and its fetch log together (Spring Boot: in a transaction; plain Java: as it is).
     */
    StewardEndpoints(Steward steward, Function<Class<?>, Object> finder, Consumer<Runnable> tx) {
        this.steward = steward;
        this.rules = new EndpointRules(finder);
        this.fetcher = new EndpointFetcher(this, tx);
        steward.rules = on;                                  // steward.publish reaches @StaleOn
    }

    /** Instances of the classes the rules name, used in place of finding or making them (plain Java, tests). */
    public void use(Object... rules) {
        this.rules.use(rules);
    }

    /**
     * Saves with the fetch: called inside the app's own class while it makes a call, Steward runs it together with
     * noting the call as fetched, once the call returns; a save that fails notes nothing and leaves the call due.
     * Outside a call Steward makes, it just runs.
     */
    public static void save(Runnable save) {
        if (EndpointFetcher.SAVES.isBound()) {
            EndpointFetcher.SAVES.get().add(save);
        } else {
            save.run();
        }
    }

    /** A rule for staleness that needs logic (a past season: forever), asked before the allowance's stale-after rules. */
    public void use(StalenessPolicy policy) {
        this.policy = policy;
    }

    /** How call lists name values ("PL" → "Premier League"), with @Describe. */
    public void useNames(CallNames names) {
        this.names = names;
    }

    /**
     * The app's own class for an interface marked {@code @Spends("scores-api")}, its allowance read from the mark:
     * {@code register(ScoresApi.class, new SdkScoresApi(sdk))}. Use what this gives back.
     */
    public <T> T register(Class<T> api, T client) {
        Spends mark = TypedActions.spends(api);
        if (mark == null) {
            throw new IllegalArgumentException(api.getSimpleName()
                    + " isn't marked @Spends: mark it, or name its allowance: register(api, client, \"scores-api\")");
        }
        return register(api, client, mark.value());
    }

    /**
     * Outside Spring Boot: an API's interface built by hand ({@code HttpServiceProxyFactory}), whose client already
     * has Steward's {@link AllowanceInterceptor}. Use the client this gives back: its calls are saved and logged.
     */
    public <T> T register(Class<T> api, T client, String resource) {
        steward.allowance(resource);
        groups.put(api, resource);
        T wrapped = fetcher.wrap(api, client);
        check(api);
        return wrapped;
    }

    // ---- one call

    /** One call of an endpoint, to read, fetch if due, ask whether it's due, or evict: {@code call(ScoresApi::squad, 64)}. */
    public <A, R> EndpointCall call(M1<A, R> m) { return new EndpointCall(this, endpoint(m), new Object[0]); }
    public <A, P, R> EndpointCall call(M2<A, P, R> m, P p) { return new EndpointCall(this, endpoint(m), new Object[] {p}); }
    public <A, P, Q, R> EndpointCall call(M3<A, P, Q, R> m, P p, Q q) { return new EndpointCall(this, endpoint(m), new Object[] {p, q}); }
    public <A, P, Q, S, R> EndpointCall call(M4<A, P, Q, S, R> m, P p, Q q, S s) { return new EndpointCall(this, endpoint(m), new Object[] {p, q, s}); }

    /**
     * Any endpoint, however many parameters, by writing its call on a stand-in:
     * {@code call(OddsEndpoints.class, o -> o.odds("soccer_epl", "h2h", "skybet", 30))}.
     */
    public <A> EndpointCall call(Class<A> api, Consumer<A> call) { Called c = called(api, call); return new EndpointCall(this, c.e(), c.given()); }

    /** Reads inside fetch whatever their age: a Refresh button. */
    public static <T> T refetch(Supplier<T> work) {
        return ScopedValue.where(Fetches.REFETCH, Boolean.TRUE).call(work::get);
    }

    /** Reads inside never fetch: offline, or keeping calls for later. */
    public static <T> T savedOnly(Supplier<T> work) {
        return ScopedValue.where(Fetches.SAVED_ONLY, Boolean.TRUE).call(work::get);
    }

    // ---- 0.13's names (removed in 0.15)

    /** @deprecated {@code call(m).read(reader)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, R, T> T read(M1<A, R> m, Supplier<T> reader) { return call(m).read(reader); }
    /** @deprecated {@code call(m, p).read(reader)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, R, T> T read(M2<A, P, R> m, P p, Supplier<T> reader) { return call(m, p).read(reader); }
    /** @deprecated {@code call(m, p, q).read(reader)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, Q, R, T> T read(M3<A, P, Q, R> m, P p, Q q, Supplier<T> reader) { return call(m, p, q).read(reader); }
    /** @deprecated {@code call(m, p, q, s).read(reader)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, Q, S, R, T> T read(M4<A, P, Q, S, R> m, P p, Q q, S s, Supplier<T> reader) { return call(m, p, q, s).read(reader); }
    /** @deprecated {@code call(m, p).read(staleAfter, reader)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, R, T> T read(M2<A, P, R> m, P p, Duration staleAfter, Supplier<T> reader) { return call(m, p).read(staleAfter, reader); }
    /** @deprecated {@code call(m).readWithInfo(reader)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, R, T> Read<T> readWithInfo(M1<A, R> m, Supplier<T> reader) { return call(m).readWithInfo(reader); }
    /** @deprecated {@code call(m, p).readWithInfo(reader)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, R, T> Read<T> readWithInfo(M2<A, P, R> m, P p, Supplier<T> reader) { return call(m, p).readWithInfo(reader); }
    /** @deprecated {@code call(m, p, q).readWithInfo(reader)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, Q, R, T> Read<T> readWithInfo(M3<A, P, Q, R> m, P p, Q q, Supplier<T> reader) { return call(m, p, q).readWithInfo(reader); }
    /** @deprecated {@code call(m).evict()} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, R> void evict(M1<A, R> m) { call(m).evict(); }
    /** @deprecated {@code call(m, p).evict()} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, R> void evict(M2<A, P, R> m, P p) { call(m, p).evict(); }
    /** @deprecated {@code call(m, p, q).evict()} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, Q, R> void evict(M3<A, P, Q, R> m, P p, Q q) { call(m, p, q).evict(); }
    /** @deprecated {@code call(m, p).fetchedBefore(at)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, R> void fetched(M2<A, P, R> m, P p, Instant at) { call(m, p).fetchedBefore(at); }
    /** @deprecated {@code call(m, p, q).fetchedBefore(at)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, P, Q, R> void fetched(M3<A, P, Q, R> m, P p, Q q, Instant at) { call(m, p, q).fetchedBefore(at); }
    /** @deprecated {@code call(api, call).read(reader)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A, T> T read(Class<A> api, Consumer<A> call, Supplier<T> reader) { return call(api, call).read(reader); }
    /** @deprecated {@code call(api, call).evict()} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A> void evict(Class<A> api, Consumer<A> call) { call(api, call).evict(); }
    /** @deprecated {@code call(api, call).fetchedBefore(at)} */
    @Deprecated(since = "0.14", forRemoval = true)
    public <A> void fetched(Class<A> api, Consumer<A> call, Instant at) { call(api, call).fetchedBefore(at); }

    void fetchedBefore(Endpoint e, Object[] given, Instant at) {
        String key = e.key(full(e, given));
        if (steward.saved.readFetch(e.resource, key).isEmpty()) {
            steward.saved.writeFetch(e.resource, key, new AllowanceStore.FetchRow(at, 1));
        }
    }

    // ---- plans

    /**
     * Any endpoint, however many parameters, by writing its call on a stand-in: {@code endpoints.calls(OddsEndpoints.class,
     * o -> o.eventOdds(null, null, "btts", "skybet"))}. Values written are the same for every call it lists; null (or 0,
     * false) leaves a parameter to @ForEach, @With or forEach(...).
     */
    public <A> EndpointCalls calls(Class<A> api, Consumer<A> call) {
        Called c = called(api, call);
        return new EndpointCalls(this, c.e(), null, null, 1, EndpointRefs.record(api, call).args());
    }

    /** The endpoint a written call names, and its values as a read takes them (without those @With gives). */
    private record Called(Endpoint e, Object[] given) {
    }

    private <A> Called called(Class<A> api, Consumer<A> call) {
        EndpointRefs.Recorded r = EndpointRefs.record(api, call);
        Endpoint e = endpoints.get(r.method());
        if (e == null) {
            throw new IllegalArgumentException(api.getSimpleName() + "." + r.method().getName() + " isn't an endpoint Steward knows");
        }
        List<Object> given = new ArrayList<>();
        for (int i = 0; i < r.args().length; i++) {
            if (!e.with.containsKey(i)) {
                given.add(r.args()[i]);
            }
        }
        return new Called(e, given.toArray());
    }

    /** An endpoint's calls, as plan work: every value of its @ForEach, the due ones counted (all after plan.all()). */
    public <A, R> EndpointCalls calls(M1<A, R> m) { return new EndpointCalls(this, endpoint(m), null, null, 1); }
    public <A, P, R> EndpointCalls calls(M2<A, P, R> m) { return new EndpointCalls(this, endpoint(m), null, null, 1); }
    public <A, P, Q, R> EndpointCalls calls(M3<A, P, Q, R> m) { return new EndpointCalls(this, endpoint(m), null, null, 1); }
    public <A, P, Q, S, R> EndpointCalls calls(M4<A, P, Q, S, R> m) { return new EndpointCalls(this, endpoint(m), null, null, 1); }

    /** Every endpoint is checked: each rule class can be had, each after names a method. Spring Boot runs it once the beans are ready. */
    public void check() {
        groups.keySet().forEach(this::check);
    }

    // ---- Spring Boot's part

    /** An HTTP service group's interfaces, for its allowance (EndpointGroups, in Spring Boot). */
    void group(Class<?> type, String group) {
        groups.put(type, group);
    }

    /**
     * Steward's around a bean the app wrote for an interface marked @Spends (Spring Boot), the allowance its
     * annotation names; any other bean as it is.
     */
    Object wrapCalls(Object bean) {
        for (Class<?> type : bean.getClass().getInterfaces()) {
            Spends marked = TypedActions.spends(type);
            if (marked != null && !fetcher.clients.containsKey(type)) {
                steward.allowance(marked.value());
                groups.put(type, marked.value());
                return fetcher.wrap(type, bean);
            }
        }
        return bean;
    }

    /** The client the app gets: Steward's around the group's, for an interface of a group named like an allowance. */
    Object wrapIfEndpoint(Object bean) {
        for (Class<?> type : bean.getClass().getInterfaces()) {
            if (groups.containsKey(type) && !fetcher.clients.containsKey(type)) {
                return fetcher.wrap(type, bean);
            }
        }
        return bean;
    }

    // ---- the work

    <T> Read<T> readNow(Endpoint e, Object[] given, Duration staleAfter, Supplier<T> reader) {
        Object[] args = full(e, given);
        State s = state(e, args, staleAfter);
        if (!s.due() || Fetches.SAVED_ONLY.isBound()) {
            return new Read<>(reader.get(), s.age(), false, s.due());
        }
        try {
            fetch(e, args);
            return new Read<>(reader.get(), Duration.ZERO, true, false);
        } catch (Steward.Refused low) {
            if (Fetches.usableWhenLow(steward, e.resource, s.age())) {
                return new Read<>(reader.get(), s.age(), false, true);
            }
            throw low;
        }
    }

    /** Makes a call as Steward does in a read or a run: pages looped, saved, logged. */
    void fetch(Endpoint e, Object[] args) {
        fetcher.fetch(e, args);
    }

    State state(Endpoint e, Object[] args, Duration staleAfter) {
        Duration age = Fetches.age(steward, e.resource, e.key(args));
        if (Fetches.REFETCH.isBound()) {
            return new State(true, age, "asked for fresh");
        }
        if (e.save != null && !rules.has(e, args)) {
            return new State(true, age, "not saved");
        }
        if (age == null) {
            return new State(true, null, "never fetched");
        }
        String changed = e.listens.isEmpty() ? null : on.changedSince(e, args, steward.clock.instant().minus(age));
        if (changed != null) {
            return new State(true, age, changed);
        }
        Duration after = staleAfter != null ? staleAfter : rule(e, args);
        if (after == null) {
            return e.listens.isEmpty() ? new State(true, age, "no @Stale(after) or stale-after rule")
                    : new State(false, age, ActionRules.waiting(e));
        }
        return new State(age.compareTo(after) > 0, age, "fetched " + Fetches.words(age));
    }

    /** What one call costs: its @Cost, else what it's been learnt to cost from the API's headers, else 1. */
    long cost(Endpoint e, Object[] args) {
        if (e.declared()) {
            long cost = e.fixedCost;
            for (int i : e.costEach) {
                cost *= i < args.length ? EndpointRules.items(args[i]) : 0;
            }
            return cost;
        }
        return steward.likely(ActionInfo.of(e.resource, e.name, Cost.each(1)), 1, "");
    }

    /**
     * How many pages a call takes: what the app expects (@Pages expect, at most atMost), else learnt (the average of
     * its last 10 once there are 3, rounded up), else @Pages atMost.
     */
    long pages(Endpoint e, Object[] args) {
        if (!e.pages()) {
            return 1;
        }
        OptionalLong expected = rules.expectedPages(e, args);
        if (expected.isPresent() && expected.getAsLong() > 0) {
            return Math.min(expected.getAsLong(), e.pagesAtMost);
        }
        List<Long> seen = steward.saved.recentRuns(e.resource, "pages:" + e.name, e.key(args), 10);
        return seen.size() >= 3 ? (long) Math.ceil(seen.stream().mapToLong(Long::longValue).average().orElse(1)) : e.pagesAtMost;
    }

    /** Whether a call's page count is known (expected by the app, or learnt): not an "up to". */
    boolean pagesLearnt(Endpoint e, Object[] args) {
        OptionalLong expected = e.pages() ? rules.expectedPages(e, args) : OptionalLong.empty();
        return !e.pages() || expected.isPresent() && expected.getAsLong() > 0 || steward.saved.recentRuns(e.resource, "pages:" + e.name, e.key(args), 3).size() >= 3;
    }

    /** The @ForEach values now (empty: none, or not known yet). */
    Collection<?> values(Endpoint e) {
        Collection<?> v = rules.get(e.values).values();
        return v == null ? List.of() : v;
    }

    /** The most there can be while the @ForEach values aren't known yet (empty: none). */
    OptionalLong atMost(Endpoint e) {
        return e.values == null ? OptionalLong.empty() : rules.get(e.values).atMost();
    }

    /** A call's arguments with its @With values filled and primitives given a value (Steward's own calls). */
    Object[] withs(Endpoint e) {
        Class<?>[] types = e.method.getParameterTypes();
        Object[] args = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            args[i] = types[i] == boolean.class ? Boolean.FALSE : types[i].isPrimitive() ? EndpointRefs.defaultNumber(types[i]) : null;
        }
        e.with.forEach((i, x) -> args[i] = rules.get(x).value());
        return args;
    }

    void evict(Endpoint e, Object[] given) {
        steward.saved.evictFetch(e.resource, e.key(full(e, given)));
    }

    private Duration rule(Endpoint e, Object[] args) {
        StalenessPolicy p = policy;
        Duration byPolicy = p == null ? null : p.staleAfter(e.method, e.argMap(args));
        return byPolicy != null ? byPolicy : e.staleAfter(steward.allowance(e.resource));
    }

    private void check(Class<?> api) {
        Set<String> names = new HashSet<>();
        endpoints.values().stream().filter(e -> e.api == api).forEach(e -> names.add(e.method()));
        for (Endpoint e : endpoints.values()) {
            if (e.api != api) {
                continue;
            }
            if (e.after != null && !names.contains(e.after)) {
                throw new IllegalStateException(e.name + ": @ForEach after names no method of " + api.getSimpleName() + ": " + e.after);
            }
            rules.check(e);
            ActionRules.check(e);
            if (e.save != null && e.staleAfter(steward.allowance(e.resource)) == null && policy == null && e.listens.isEmpty()) {
                LOG.log(System.Logger.Level.WARNING, e.name + " has @SaveWith but no @Stale or stale-after rule for " + e.path
                        + ": every call of it is due");
            }
        }
    }

    /** Every endpoint Steward knows. */
    Collection<Endpoint> all() {
        return endpoints.values();
    }

    /** A method reference's endpoint: {@code ScoresApi::fixtures}. */
    Endpoint endpoint(Serializable ref) {
        Method m = EndpointRefs.method(ref);
        Endpoint e = endpoints.get(m);
        if (e == null) {
            throw new IllegalArgumentException(m.getDeclaringClass().getSimpleName() + "." + m.getName()
                    + " isn't an endpoint Steward knows: its interface isn't in a group named like an allowance, or registered");
        }
        return e;
    }

    /** Notes calls through a group's client that weren't any of its interface's methods (EndpointGroups). */
    void noteOutside(String group, Set<Class<?>> types) {
        fetcher.noteOutside(group, types);
    }

    /** The arguments a read or evict was given, the rest filled as Steward's own calls are. */
    Object[] full(Endpoint e, Object[] given) {
        Object[] args = withs(e);
        int fill = 0;
        for (int i = 0; i < args.length && fill < given.length; i++) {
            if (!e.with.containsKey(i)) {
                args[i] = given[fill++];
            }
        }
        if (e.pages()) {
            args[e.pageIndex] = 1;
        }
        return args;
    }
}
