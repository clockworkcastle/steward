package io.github.clockworkcastle.steward;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * StewardEndpoints' {@code @Stale(on)}: when an action happens, which of their calls go stale (matched by field name, kept in
 * the fetch log as "on:" rows, so it lasts over a restart), which are fetched straight away, and what an action would
 * set off, for estimates. StewardEndpoints' own; core, no Spring.
 */
final class ActionRules {

    private static final System.Logger LOG = System.getLogger(ActionRules.class.getName());

    private final StewardEndpoints endpoints;

    ActionRules(StewardEndpoints endpoints) {
        this.endpoints = endpoints;
    }

    /** It happened now: the matching calls go stale, and those marked now are fetched (what doesn't fit stays due). */
    void happened(StewardAction action) {
        Map<String, List<Object>> values = TypedActions.values(action);
        Instant now = endpoints.steward.clock.instant();
        List<Runnable> fetches = new ArrayList<>();
        for (Endpoint e : endpoints.all()) {
            for (Endpoint.Listen l : e.listens) {
                if (l.action() != action.getClass()) {
                    continue;
                }
                List<Integer> matched = matched(e, action.getClass());
                for (List<Object> combo : combos(matched, values, e)) {
                    endpoints.steward.saved.writeFetch(e.resource, key(e, matched, combo), new AllowanceStore.FetchRow(now, 0));
                }
                if (l.now()) {
                    for (Object[] args : calls(e, matched, values)) {
                        fetches.add(() -> fetchNow(e, args));
                    }
                }
            }
        }
        fetches.forEach(Runnable::run);
    }

    /** When an action this call goes stale on last happened, if after its fetch: its words ("GameFinished since it was fetched"); else null. */
    String changedSince(Endpoint e, Object[] args, Instant fetchedAt) {
        for (Endpoint.Listen l : e.listens) {
            List<Integer> matched = matched(e, l.action());
            List<Object> own = matched.stream().map(i -> args[i]).toList();
            Optional<AllowanceStore.FetchRow> on = endpoints.steward.saved.readFetch(e.resource, key(e, matched, own));
            if (on.isPresent() && on.get().fetchedAt().isAfter(fetchedAt)) {
                return l.action().getSimpleName() + " since it was fetched";
            }
        }
        return null;
    }

    /** Why a call that only goes stale on actions isn't due: "waiting for GameFinished". */
    static String waiting(Endpoint e) {
        return "waiting for " + String.join(" or ", e.listens.stream().map(l -> l.action().getSimpleName()).toList());
    }

    /** The calls an action would fetch straight away, as plan work: each at its endpoint's cost and pages. */
    List<Work> setsOff(StewardAction action) {
        Map<String, List<Object>> values = TypedActions.values(action);
        List<Work> out = new ArrayList<>();
        for (Endpoint e : endpoints.all()) {
            for (Endpoint.Listen l : e.listens) {
                if (l.action() == action.getClass() && l.now()) {
                    for (Object[] args : calls(e, matched(e, action.getClass()), values)) {
                        ActionInfo a = ActionInfo.of(e.resource, e.name, Cost.each(endpoints.cost(e, args))).at(e.priority());
                        out.add(new Job(a, endpoints.pages(e, args), ""));
                    }
                }
            }
        }
        return out;
    }

    /** At start: an action with fields that fill none of the endpoint's parameters stops it. */
    static void check(Endpoint e) {
        for (Endpoint.Listen l : e.listens) {
            List<String> fields = TypedActions.fieldNames(l.action());
            if (!fields.isEmpty() && matched(e, l.action()).isEmpty()) {
                throw new IllegalStateException(e.name + ": " + l.action().getSimpleName() + " has no field named like its parameters ("
                        + String.join(", ", shown(e)) + ")");
            }
        }
    }

    /** The parameters an action's fields fill, by name (not the page, not a key). */
    private static List<Integer> matched(Endpoint e, Class<?> action) {
        List<String> fields = TypedActions.fieldNames(action);
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < e.params.length; i++) {
            if (i != e.pageIndex && fields.contains(e.params[i])) {
                out.add(i);
            }
        }
        return out;
    }

    private static List<String> shown(Endpoint e) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < e.params.length; i++) {
            if (i != e.pageIndex && !e.with.containsKey(i)) {
                out.add(e.params[i]);
            }
        }
        return out;
    }

    /** Every combination of the matched parameters' values (a list field: each of its values). */
    private static List<List<Object>> combos(List<Integer> matched, Map<String, List<Object>> values, Endpoint e) {
        List<List<Object>> out = new ArrayList<>();
        out.add(new ArrayList<>());
        for (int i : matched) {
            List<List<Object>> next = new ArrayList<>();
            for (List<Object> so : out) {
                for (Object v : values.get(e.params[i])) {
                    List<Object> more = new ArrayList<>(so);
                    more.add(v);
                    next.add(more);
                }
            }
            out = next;
        }
        return out;
    }

    /** "on:GoalApi.results(league=PL)": when an action last made this call stale. */
    private static String key(Endpoint e, List<Integer> matched, List<Object> values) {
        List<String> parts = new ArrayList<>();
        for (int k = 0; k < matched.size(); k++) {
            parts.add(e.params[matched.get(k)] + "=" + values.get(k));
        }
        return "on:" + e.name + "(" + String.join(",", parts) + ")";
    }

    /**
     * The calls of this endpoint an action matches: its @ForEach calls whose values match, or, without @ForEach, one call
     * per combination when the action fills every parameter the app gives (none: not fetched now, only stale).
     */
    private List<Object[]> calls(Endpoint e, List<Integer> matched, Map<String, List<Object>> values) {
        List<Object[]> out = new ArrayList<>();
        if (e.forEachIndex >= 0 || e.forEachFields) {
            for (Object[] args : new EndpointCalls(endpoints, e, null, null, 1).listed()) {
                if (matches(e, matched, values, args)) {
                    out.add(args);
                }
            }
            return out;
        }
        for (int i = 0; i < e.params.length; i++) {
            if (i != e.pageIndex && !e.with.containsKey(i) && !matched.contains(i)) {
                return out;                                         // a value the action doesn't give: stale only
            }
        }
        for (List<Object> combo : combos(matched, values, e)) {
            Object[] args = endpoints.withs(e);
            for (int k = 0; k < matched.size(); k++) {
                args[matched.get(k)] = combo.get(k);
            }
            if (e.pages()) {
                args[e.pageIndex] = 1;
            }
            out.add(args);
        }
        return out;
    }

    private static boolean matches(Endpoint e, List<Integer> matched, Map<String, List<Object>> values, Object[] args) {
        for (int i : matched) {
            String arg = String.valueOf(args[i]);
            if (values.get(e.params[i]).stream().noneMatch(v -> String.valueOf(v).equals(arg))) {
                return false;
            }
        }
        return true;
    }

    private void fetchNow(Endpoint e, Object[] args) {
        try {
            endpoints.fetch(e, args);
        } catch (Steward.Refused low) {
            String key = e.key(args);
            endpoints.steward.watching.of(e.resource).actionCosts.put("now\n" + key, key + " left for later: " + low.getMessage());
            LOG.log(System.Logger.Level.INFO, key + " left for later: " + low.getMessage());
        }
    }
}
