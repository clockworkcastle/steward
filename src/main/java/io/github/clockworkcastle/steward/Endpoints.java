package io.github.clockworkcastle.steward;

import java.io.Serializable;
import java.lang.invoke.MethodType;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.reflect.UndeclaredThrowableException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.clockworkcastle.steward.endpoint.StewardApi;

import org.springframework.expression.AccessException;
import org.springframework.expression.BeanResolver;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.util.ClassUtils;

/**
 * An API's endpoints, from its Spring HTTP service interface: every call the app can make (its {@code @ForEach}
 * values), which are due (the fetch log and the allowance's stale-after rules), what they cost, and where their
 * responses go ({@code @SaveWith}). Calls of the interface are checked, counted, saved and logged; reads fetch first
 * only when due; plans take {@link #calls} like any work. In Spring Boot it sets itself up for each HTTP service group
 * named like an allowance; elsewhere {@link #register} wraps a client built by hand.
 * <pre>
 * List&lt;Fixture&gt; pl = endpoints.read(ScoresApi::fixtures, "PL", () -&gt; fixtures.findByLeague("PL"));
 * steward.plan().add(endpoints.calls(ScoresApi::fixtures)).estimate();   // "2 calls · 902 remaining · fits 451 times"
 * </pre>
 */
public final class Endpoints {

    private static final ScopedValue<Boolean> FETCHING = ScopedValue.newInstance();
    private static final Pattern BEAN_CALL = Pattern.compile("@(\\w+)\\.(\\w+)\\(");
    private static final int DIRECT_WARNING_AT = 10;
    private static final System.Logger LOG = System.getLogger(Endpoints.class.getName());

    /** An endpoint method as a reference: {@code ScoresApi::fixtures}. */
    public interface M1<A, R> extends Serializable { R call(A api); }
    public interface M2<A, P, R> extends Serializable { R call(A api, P p); }
    public interface M3<A, P, Q, R> extends Serializable { R call(A api, P p, Q q); }
    public interface M4<A, P, Q, S, R> extends Serializable { R call(A api, P p, Q q, S s); }

    /** What a read gave, how old it is, whether it fetched just now, and whether it's stale (the allowance was low). */
    public record Read<T>(T value, Duration age, boolean fetched, boolean stale) {
    }

    /** One call of an endpoint: "ScoresApi.fixtures" and its arguments by name. */
    public record Call(String endpoint, Map<String, Object> args) {
        public Object arg(String name) {
            return args.get(name);
        }
    }

    /** Whether a call is due, how old what was saved is (null: never fetched), and why, in words. */
    record State(boolean due, Duration age, String why) {
    }

    final Steward steward;
    private final BeanResolver beans;
    private final TransactionOperations tx;
    private final ExpressionParser parser = new SpelExpressionParser();
    private final Map<Method, Endpoint> endpoints = new ConcurrentHashMap<>();
    private final Map<Class<?>, String> groups = new ConcurrentHashMap<>();       // interface → allowance
    private final Map<Class<?>, Object> clients = new ConcurrentHashMap<>();      // interface → the client underneath
    private final Map<String, int[]> direct = new ConcurrentHashMap<>();          // a not-due call made directly: {day, times}
    private final Map<String, int[]> outside = new ConcurrentHashMap<>();         // calls outside the interface: {day, times}
    private volatile StalenessPolicy policy;
    volatile CallNames names;
    final ActionRules on = new ActionRules(this);

    /** Outside Spring Boot: the beans the expressions name ({@code @settings} → the "settings" entry). */
    public Endpoints(Steward steward, Map<String, ?> beans) {
        this(steward, (context, name) -> {
            Object bean = beans.get(name);
            if (bean == null) {
                throw new AccessException("No bean named " + name);
            }
            return bean;
        }, TransactionOperations.withoutTransaction());
    }

    Endpoints(Steward steward, BeanResolver beans, TransactionOperations tx) {
        this.steward = steward;
        this.beans = beans;
        this.tx = tx;
        steward.rules = on;                                  // steward.publish reaches @StaleOn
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
     * The app's own class for an interface marked {@code @StewardApi("scores-api")}, its allowance read from the mark:
     * {@code register(ScoresApi.class, new SdkScoresApi(sdk))}. Use what this gives back.
     */
    public <T> T register(Class<T> api, T client) {
        StewardApi mark = api.getAnnotation(StewardApi.class);
        if (mark == null) {
            throw new IllegalArgumentException(api.getSimpleName()
                    + " isn't marked @StewardApi: mark it, or name its allowance: register(api, client, \"scores-api\")");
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
        T wrapped = wrap(api, client);
        check(api);
        return wrapped;
    }

    // ---- reads

    /** The data, fetched first if its call is due: {@code read(ScoresApi::fixtures, "PL", () -> fixtures.findByLeague("PL"))}. */
    public <A, R, T> T read(M1<A, R> m, Supplier<T> reader) { return readNow(endpoint(m), new Object[0], null, reader).value(); }
    public <A, P, R, T> T read(M2<A, P, R> m, P p, Supplier<T> reader) { return readNow(endpoint(m), new Object[] {p}, null, reader).value(); }
    public <A, P, Q, R, T> T read(M3<A, P, Q, R> m, P p, Q q, Supplier<T> reader) { return readNow(endpoint(m), new Object[] {p, q}, null, reader).value(); }
    public <A, P, Q, S, R, T> T read(M4<A, P, Q, S, R> m, P p, Q q, S s, Supplier<T> reader) { return readNow(endpoint(m), new Object[] {p, q, s}, null, reader).value(); }

    /** The same, stale after this long this time (a match day: 10 minutes). */
    public <A, P, R, T> T read(M2<A, P, R> m, P p, Duration staleAfter, Supplier<T> reader) { return readNow(endpoint(m), new Object[] {p}, staleAfter, reader).value(); }

    /** The same, with how old it is and whether it fetched or is stale: "updated 2 hours ago". */
    public <A, R, T> Read<T> readWithInfo(M1<A, R> m, Supplier<T> reader) { return readNow(endpoint(m), new Object[0], null, reader); }
    public <A, P, R, T> Read<T> readWithInfo(M2<A, P, R> m, P p, Supplier<T> reader) { return readNow(endpoint(m), new Object[] {p}, null, reader); }
    public <A, P, Q, R, T> Read<T> readWithInfo(M3<A, P, Q, R> m, P p, Q q, Supplier<T> reader) { return readNow(endpoint(m), new Object[] {p, q}, null, reader); }

    /** Due now: the next read or plan fetches it (the app knows it changed). */
    public <A, R> void evict(M1<A, R> m) { evict(endpoint(m), new Object[0]); }
    public <A, P, R> void evict(M2<A, P, R> m, P p) { evict(endpoint(m), new Object[] {p}); }
    public <A, P, Q, R> void evict(M3<A, P, Q, R> m, P p, Q q) { evict(endpoint(m), new Object[] {p, q}); }

    /** Reads inside fetch whatever their age: a Refresh button. */
    public static <T> T refetch(Supplier<T> work) {
        return ScopedValue.where(Fetches.REFETCH, Boolean.TRUE).call(work::get);
    }

    /** Reads inside never fetch: offline, or keeping calls for later. */
    public static <T> T savedOnly(Supplier<T> work) {
        return ScopedValue.where(Fetches.SAVED_ONLY, Boolean.TRUE).call(work::get);
    }

    /**
     * When a call was last fetched, as the app knew it before Steward did (its own markers): written only if Steward
     * has no fetch for it yet, so moving an app onto endpoints doesn't fetch everything again. Makes no call.
     */
    public <A, P, R> void fetched(M2<A, P, R> m, P p, Instant at) { fetched(endpoint(m), new Object[] {p}, at); }
    public <A, P, Q, R> void fetched(M3<A, P, Q, R> m, P p, Q q, Instant at) { fetched(endpoint(m), new Object[] {p, q}, at); }

    private void fetched(Endpoint e, Object[] given, Instant at) {
        String key = e.key(full(e, given));
        if (steward.saved.readFetch(e.resource, key).isEmpty()) {
            steward.saved.writeFetch(e.resource, key, new AllowanceStore.FetchRow(at, 1));
        }
    }

    // ---- plans

    /** An endpoint's calls, as plan work: every value of its @ForEach, the due ones counted (all after plan.all()). */
    public <A, R> EndpointCalls calls(M1<A, R> m) { return new EndpointCalls(this, endpoint(m), null, null, 1); }
    public <A, P, R> EndpointCalls calls(M2<A, P, R> m) { return new EndpointCalls(this, endpoint(m), null, null, 1); }
    public <A, P, Q, R> EndpointCalls calls(M3<A, P, Q, R> m) { return new EndpointCalls(this, endpoint(m), null, null, 1); }
    public <A, P, Q, S, R> EndpointCalls calls(M4<A, P, Q, S, R> m) { return new EndpointCalls(this, endpoint(m), null, null, 1); }

    /** Every endpoint is checked: each expression's beans and methods exist, each after names a method. Spring Boot runs it once the beans are ready. */
    public void check() {
        groups.keySet().forEach(this::check);
    }

    // ---- Spring Boot's part

    /** An HTTP service group's interfaces, for its allowance (EndpointGroups, in Spring Boot). */
    void group(Class<?> type, String group) {
        groups.put(type, group);
    }

    /**
     * Steward's around a bean the app wrote for an interface marked @StewardApi (Spring Boot), the allowance its
     * annotation names; any other bean as it is.
     */
    Object wrapCalls(Object bean) {
        for (Class<?> type : bean.getClass().getInterfaces()) {
            io.github.clockworkcastle.steward.endpoint.StewardApi marked =
                    type.getAnnotation(io.github.clockworkcastle.steward.endpoint.StewardApi.class);
            if (marked != null && !clients.containsKey(type)) {
                steward.allowance(marked.value());
                groups.put(type, marked.value());
                return wrap(type, bean);
            }
        }
        return bean;
    }

    /** The client the app gets: Steward's around the group's, for an interface of a group named like an allowance. */
    Object wrapIfEndpoint(Object bean) {
        for (Class<?> type : bean.getClass().getInterfaces()) {
            if (groups.containsKey(type) && !clients.containsKey(type)) {
                return wrap(type, bean);
            }
        }
        return bean;
    }

    // ---- the work

    private <T> Read<T> readNow(Endpoint e, Object[] given, Duration staleAfter, Supplier<T> reader) {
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
        ScopedValue.where(FETCHING, Boolean.TRUE).call(() -> call(e, clients.get(e.api), args));
    }

    State state(Endpoint e, Object[] args, Duration staleAfter) {
        Duration age = Fetches.age(steward, e.resource, e.key(args));
        if (Fetches.REFETCH.isBound()) {
            return new State(true, age, "asked for fresh");
        }
        if (e.has != null && !Boolean.TRUE.equals(eval(e.has, e, args, null))) {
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
            return e.listens.isEmpty() ? new State(true, age, "no @StaleAfter or stale-after rule")
                    : new State(false, age, ActionRules.waiting(e));
        }
        return new State(age.compareTo(after) > 0, age, "fetched " + Fetches.words(age));
    }

    /** What one call costs: its @Cost, else what it's been learnt to cost from the API's headers, else 1. */
    long cost(Endpoint e, Object[] args) {
        if (e.fixedCost != null) {
            return e.fixedCost;
        }
        if (e.cost != null) {
            return ((Number) eval(e.cost, e, args, null)).longValue();
        }
        return steward.likely(Action.of(e.resource, e.name, Cost.each(1)), 1, "");
    }

    /** How many pages a call takes: learnt (the average of its last 10 once there are 3, rounded up), else @Pages atMost. */
    long pages(Endpoint e, Object[] args) {
        if (!e.pages()) {
            return 1;
        }
        List<Long> seen = steward.saved.recentRuns(e.resource, "pages:" + e.name, e.key(args), 10);
        return seen.size() >= 3 ? (long) Math.ceil(seen.stream().mapToLong(Long::longValue).average().orElse(1)) : e.pagesAtMost;
    }

    boolean pagesLearnt(Endpoint e, Object[] args) {
        return !e.pages() || steward.saved.recentRuns(e.resource, "pages:" + e.name, e.key(args), 3).size() >= 3;
    }

    /** The @ForEach values now (empty: none, or not known yet). */
    Collection<?> values(Endpoint e) {
        Object v = eval(e.values, e, new Object[e.params.length], null);
        if (v == null) {
            return List.of();
        }
        return v instanceof Collection<?> c ? c : v.getClass().isArray() ? Arrays.asList((Object[]) v) : List.of(v);
    }

    /** @ForEach atMost now. */
    long atMost(Endpoint e) {
        return ((Number) eval(e.atMost, e, new Object[e.params.length], null)).longValue();
    }

    /** A call's arguments with its @With values filled and primitives given a value (Steward's own calls). */
    Object[] withs(Endpoint e) {
        Class<?>[] types = e.method.getParameterTypes();
        Object[] args = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            args[i] = types[i] == boolean.class ? Boolean.FALSE : types[i].isPrimitive() ? defaultNumber(types[i]) : null;
        }
        e.with.forEach((i, x) -> args[i] = eval(x, e, args, null));
        return args;
    }

    private Object call(Endpoint e, Object client, Object[] args) {
        if (e.pages() && FETCHING.isBound()) {
            return pagesOf(e, client, args);
        }
        return once(e, client, args, !e.pages());
    }

    private Object once(Endpoint e, Object client, Object[] args, boolean log) {
        String key = e.key(args);
        if (!FETCHING.isBound() && !Fetches.REFETCH.isBound()) {
            noteDirect(e, key, args);
        }
        long cost = cost(e, args);
        Action action = Action.of(e.resource, e.name, Cost.each(cost)).at(e.priority());
        java.util.concurrent.atomic.AtomicBoolean guarded = new java.util.concurrent.atomic.AtomicBoolean();
        Object response = steward.run(new Job(action, 1, ""), () -> ScopedValue.where(Declared.COST, cost)
                .where(Declared.CALL, e.name).where(Declared.GUARDED, guarded).call(() -> {
                    steward.pace(e.resource);
                    Object r = invoke(e.method, client, args);
                    if (!guarded.get()) {
                        count(e, args, r, cost);                // no guard saw it (an SDK): counted here
                    }
                    return r;
                })).result();
        if (e.fixedCost == null && e.cost == null) {
            steward.watching.of(e.resource).actionCosts.remove(e.name + "\n");   // learnt, not declared: nothing to disagree with
        }
        if (e.save != null || log) {
            tx.executeWithoutResult(status -> {
                if (e.save != null) {
                    eval(e.save, e, args, response);
                }
                if (log) {
                    steward.saved.writeFetch(e.resource, key, new AllowanceStore.FetchRow(steward.clock.instant(), 1));
                }
            });
        }
        return response;
    }

    /** Counts a call no guard counted: from what @CountFrom says the API's count is, else at its cost. */
    private void count(Endpoint e, Object[] args, Object response, long cost) {
        Object remaining = e.countFrom == null ? null : eval(e.countFrom, e, args, response);
        if (remaining == null) {
            steward.spent(e.resource, cost);
            return;
        }
        String value = String.valueOf(((Number) remaining).longValue());
        Answers.answered(steward, steward.allowance(e.resource), Headers.remaining("remaining"),
                h -> "remaining".equalsIgnoreCase(h) ? value : null, cost);
    }

    private Object pagesOf(Endpoint e, Object client, Object[] args) {
        Object last = null;
        int pages = 0;
        for (int page = 1; page <= e.pagesAtMost; page++) {
            Object[] onePage = args.clone();
            onePage[e.pageIndex] = page;
            last = once(e, client, onePage, false);
            pages++;
            if (Boolean.TRUE.equals(eval(e.until, e, onePage, last))) {
                break;
            }
        }
        Instant now = steward.clock.instant();
        steward.saved.writeFetch(e.resource, e.key(args), new AllowanceStore.FetchRow(now, pages));
        steward.saved.recordRun(e.resource, "pages:" + e.name, e.key(args), pages, now);
        return last;
    }

    private void evict(Endpoint e, Object[] given) {
        steward.saved.evictFetch(e.resource, e.key(full(e, given)));
    }

    private Duration rule(Endpoint e, Object[] args) {
        StalenessPolicy p = policy;
        Duration byPolicy = p == null ? null : p.staleAfter(e.method, e.argMap(args));
        return byPolicy != null ? byPolicy : e.staleAfter(steward.allowance(e.resource));
    }

    @SuppressWarnings("unchecked")
    private <T> T wrap(Class<T> api, Object client) {
        String resource = groups.get(api);
        Map<String, Integer> arity = new java.util.HashMap<>();
        for (Method m : api.getMethods()) {
            if (Endpoint.isEndpoint(api, m)) {
                String sameShape = m.getName() + "/" + m.getParameterCount();
                if (arity.merge(sameShape, 1, Integer::sum) > 1) {
                    throw new IllegalStateException(api.getSimpleName() + "." + m.getName() + ": two methods with "
                            + m.getParameterCount() + " parameters; Steward needs each endpoint to be one method (rename one)");
                }
                endpoints.put(m, new Endpoint(api, m, resource, parser));
            }
        }
        clients.put(api, client);
        return (T) Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[] {api}, (proxy, m, args) -> {
            Endpoint e = endpoints.get(m);
            Object[] given = args == null ? new Object[0] : args;
            return e == null ? invoke(m, client, given) : call(e, client, given);
        });
    }

    private void check(Class<?> api) {
        Set<String> names = new java.util.HashSet<>();
        endpoints.values().stream().filter(e -> e.api == api).forEach(e -> names.add(e.method()));
        for (Endpoint e : endpoints.values()) {
            if (e.api != api) {
                continue;
            }
            if (e.after != null && !names.contains(e.after)) {
                throw new IllegalStateException(e.name + ": @ForEach after names no method of " + api.getSimpleName() + ": " + e.after);
            }
            e.source.forEach((where, text) -> checkBeans(e, where, text));
            ActionRules.check(e);
            if (e.save != null && e.staleAfter(steward.allowance(e.resource)) == null && policy == null && e.listens.isEmpty()) {
                LOG.log(System.Logger.Level.WARNING, e.name + " has @SaveWith but no @StaleAfter or stale-after rule for " + e.path
                        + ": every call of it is due");
            }
        }
    }

    private void checkBeans(Endpoint e, String where, String text) {
        Matcher m = BEAN_CALL.matcher(text);
        while (m.find()) {
            Object bean;
            try {
                bean = beans.resolve(new StandardEvaluationContext(), m.group(1));
            } catch (AccessException | RuntimeException missing) {
                throw new IllegalStateException(e.name + ": " + where + ": no bean named " + m.group(1));
            }
            String method = m.group(2);
            if (Arrays.stream(ClassUtils.getUserClass(bean).getMethods()).noneMatch(x -> x.getName().equals(method))) {
                throw new IllegalStateException(e.name + ": " + where + ": no method " + method + "() on bean " + m.group(1));
            }
        }
    }

    Object eval(Expression x, Endpoint e, Object[] args, Object response) {
        StandardEvaluationContext context = new StandardEvaluationContext();
        context.setBeanResolver(beans);
        for (int i = 0; i < e.params.length && i < args.length; i++) {
            context.setVariable(e.params[i], args[i]);
        }
        if (response != null) {
            context.setVariable("response", response);
        }
        return x.getValue(context);
    }

    /** Every endpoint Steward knows. */
    java.util.Collection<Endpoint> all() {
        return endpoints.values();
    }

    /** A method reference's endpoint: {@code ScoresApi::fixtures}. */
    Endpoint endpoint(Serializable ref) {
        Method m = method(ref);
        Endpoint e = endpoints.get(m);
        if (e == null) {
            throw new IllegalArgumentException(m.getDeclaringClass().getSimpleName() + "." + m.getName()
                    + " isn't an endpoint Steward knows: its interface isn't in a group named like an allowance, or registered");
        }
        return e;
    }

    /** The arguments a read or evict was given, the rest filled as Steward's own calls are. */
    private Object[] full(Endpoint e, Object[] given) {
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

    private void noteDirect(Endpoint e, String key, Object[] args) {
        if (state(e, args, null).due()) {
            return;
        }
        int times = count(direct, key);
        if (times >= DIRECT_WARNING_AT) {
            steward.watching.of(e.resource).actionCosts.put("direct\n" + key, key + " called " + times
                    + " times today while fresh: read it from where it's saved");
        }
    }

    void noteOutside(String group, Set<Class<?>> types) {
        int times = count(outside, group);
        String names = String.join(" or ", types.stream().map(Class::getSimpleName).sorted().toList());
        steward.watching.of(group).actionCosts.put("outside\n" + group, times + (times == 1 ? " call" : " calls")
                + " through " + group + "'s client today weren't any " + names + " method");
    }

    private int count(Map<String, int[]> counts, String key) {
        int today = (int) LocalDate.ofInstant(steward.clock.instant(), ZoneOffset.UTC).toEpochDay();
        int[] c = counts.compute(key, (k, old) -> old == null || old[0] != today ? new int[] {today, 1} : new int[] {today, old[1] + 1});
        return c[1];
    }

    private static Object invoke(Method m, Object target, Object[] args) {
        try {
            return m.invoke(target, args);
        } catch (InvocationTargetException failed) {
            Throwable cause = failed.getCause();
            if (cause instanceof RuntimeException r) {
                throw r;
            }
            if (cause instanceof Error err) {
                throw err;
            }
            throw new UndeclaredThrowableException(cause);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Steward couldn't call " + m, e);
        }
    }

    private static Method method(Serializable ref) {
        try {
            Method replace = ref.getClass().getDeclaredMethod("writeReplace");
            replace.setAccessible(true);
            SerializedLambda l = (SerializedLambda) replace.invoke(ref);
            Class<?> owner = Class.forName(l.getImplClass().replace('/', '.'), false, ref.getClass().getClassLoader());
            for (Method m : owner.getMethods()) {
                if (m.getName().equals(l.getImplMethodName())
                        && MethodType.methodType(m.getReturnType(), m.getParameterTypes()).toMethodDescriptorString().equals(l.getImplMethodSignature())) {
                    return m;
                }
            }
            throw new IllegalArgumentException("Not a method of an API's interface: " + l.getImplMethodName());
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Pass an endpoint as a method reference, such as ScoresApi::fixtures", e);
        }
    }

    private static Object defaultNumber(Class<?> type) {
        // each branch an Object: mixed in one ?: they'd all be widened to a double (0.0 for a long)
        return type == long.class ? (Object) 0L : type == double.class ? (Object) 0.0 : type == float.class ? (Object) 0f
                : type == char.class ? (Object) '\0' : type == short.class ? (Object) (short) 0 : type == byte.class ? (Object) (byte) 0 : (Object) 0;
    }
}
