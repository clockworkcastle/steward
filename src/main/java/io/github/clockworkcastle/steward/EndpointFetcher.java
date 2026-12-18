package io.github.clockworkcastle.steward;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.transaction.support.TransactionOperations;

/**
 * Makes an endpoint's calls for StewardEndpoints: through Steward's proxy around the app's client, each call run as an
 * action (checked, paced, counted), its pages looped, its saves run with the fetch log's row, and calls made directly
 * while fresh noted.
 */
final class EndpointFetcher {

    /** Bound while Steward fetches (a read or a run): pages are looped and the fetch is logged. */
    static final ScopedValue<Boolean> FETCHING = ScopedValue.newInstance();
    /** Saves the app registered (StewardEndpoints.save) during the call being made. */
    static final ScopedValue<List<Runnable>> SAVES = ScopedValue.newInstance();
    private static final int DIRECT_WARNING_AT = 10;

    private final StewardEndpoints ep;
    private final TransactionOperations tx;
    final Map<Class<?>, Object> clients = new ConcurrentHashMap<>();      // interface → the client underneath
    private final Map<String, int[]> direct = new ConcurrentHashMap<>();  // a not-due call made directly: {day, times}
    private final Map<String, int[]> outside = new ConcurrentHashMap<>(); // calls outside the interface: {day, times}

    EndpointFetcher(StewardEndpoints ep, TransactionOperations tx) {
        this.ep = ep;
        this.tx = tx;
    }

    /** Makes a call as Steward does in a read or a run: pages looped, saved, logged. */
    void fetch(Endpoint e, Object[] args) {
        ScopedValue.where(FETCHING, Boolean.TRUE).call(() -> call(e, clients.get(e.api), args));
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
        long cost = ep.cost(e, args);
        ActionInfo action = ActionInfo.of(e.resource, e.name, Cost.each(cost)).at(e.priority());
        AtomicBoolean guarded = new AtomicBoolean();
        List<Runnable> saves = new ArrayList<>();
        Object response = ep.steward.run(new Job(action, 1, ""), () -> ScopedValue.where(Declared.COST, cost)
                .where(Declared.CALL, e.name).where(Declared.GUARDED, guarded).where(SAVES, saves).call(() -> {
                    ep.steward.pace(e.resource);
                    Object r = EndpointRefs.invoke(e.method, client, args);
                    if (!guarded.get()) {
                        count(e, args, r, cost);                // no guard saw it (an SDK): counted here
                    }
                    return r;
                })).result();
        if (!e.declared()) {
            ep.steward.watching.of(e.resource).actionCosts.remove(e.name + "\n");   // learnt, not declared: nothing to disagree with
        }
        if (e.save != null || !saves.isEmpty() || log) {
            tx.executeWithoutResult(status -> {
                saves.forEach(Runnable::run);
                if (e.save != null) {
                    ep.rules.save(e, args, response);
                }
                if (log) {
                    ep.steward.saved.writeFetch(e.resource, key, new AllowanceStore.FetchRow(ep.steward.clock.instant(), 1));
                }
            });
        }
        return response;
    }

    /** Counts a call no guard counted: from what @CountFrom says the API's count is, else at its cost. */
    private void count(Endpoint e, Object[] args, Object response, long cost) {
        Object remaining = e.countFrom == null ? null : ep.rules.remaining(e, response);
        if (remaining == null) {
            ep.steward.spent(e.resource, cost);
            return;
        }
        String value = String.valueOf(((Number) remaining).longValue());
        Answers.answered(ep.steward, ep.steward.allowance(e.resource), Headers.remaining("remaining"),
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
            if (ep.rules.last(e, onePage, last)) {
                break;
            }
        }
        Instant now = ep.steward.clock.instant();
        ep.steward.saved.writeFetch(e.resource, e.key(args), new AllowanceStore.FetchRow(now, pages));
        ep.steward.saved.recordRun(e.resource, "pages:" + e.name, e.key(args), pages, now);
        return last;
    }

    /** Steward's proxy around the app's client for an interface: each endpoint method a call Steward makes. */
    @SuppressWarnings("unchecked")
    <T> T wrap(Class<T> api, Object client) {
        String resource = ep.groups.get(api);
        Map<String, Integer> arity = new HashMap<>();
        for (Method m : api.getMethods()) {
            if (Endpoint.isEndpoint(api, m)) {
                String sameShape = m.getName() + "/" + m.getParameterCount();
                if (arity.merge(sameShape, 1, Integer::sum) > 1) {
                    throw new IllegalStateException(api.getSimpleName() + "." + m.getName() + ": two methods with "
                            + m.getParameterCount() + " parameters; Steward needs each endpoint to be one method (rename one)");
                }
                ep.endpoints.put(m, new Endpoint(api, m, resource));
            }
        }
        clients.put(api, client);
        return (T) Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[] {api}, (proxy, m, args) -> {
            Endpoint e = ep.endpoints.get(m);
            Object[] given = args == null ? new Object[0] : args;
            return e == null ? EndpointRefs.invoke(m, client, given) : call(e, client, given);
        });
    }

    private void noteDirect(Endpoint e, String key, Object[] args) {
        if (ep.state(e, args, null).due()) {
            return;
        }
        int times = count(direct, key);
        if (times >= DIRECT_WARNING_AT) {
            ep.steward.watching.of(e.resource).actionCosts.put("direct\n" + key, key + " called " + times
                    + " times today while fresh: read it from where it's saved");
        }
    }

    /** Warns of calls through a group's client today that weren't any of its interface's methods. */
    void noteOutside(String group, Set<Class<?>> types) {
        int times = count(outside, group);
        String names = String.join(" or ", types.stream().map(Class::getSimpleName).sorted().toList());
        ep.steward.watching.of(group).actionCosts.put("outside\n" + group, times + (times == 1 ? " call" : " calls")
                + " through " + group + "'s client today weren't any " + names + " method");
    }

    private int count(Map<String, int[]> counts, String key) {
        int today = (int) LocalDate.ofInstant(ep.steward.clock.instant(), ZoneOffset.UTC).toEpochDay();
        int[] c = counts.compute(key, (k, old) -> old == null || old[0] != today ? new int[] {today, 1} : new int[] {today, old[1] + 1});
        return c[1];
    }
}
