package io.github.clockworkcastle.steward;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Collections;
import java.util.OptionalLong;

/**
 * An endpoint's calls, as work a plan takes: one per value of its @ForEach (or per item given), each due or not. A plan
 * counts the due ones (all after plan.all()), lists them in its breakdown, and makes them in plan.run().
 * <pre>
 * steward.plan().add(endpoints.calls(ScoresApi::fixtures)).add(endpoints.calls(ScoresApi::squad)).estimate();
 * endpoints.calls(OddsApi::betWindow).forEach("eventId", followed).times(3);   // 3 windows a game
 * </pre>
 * Its cost is the endpoint's (its @Cost, or learnt), "up to" while its values aren't known yet, its pages aren't
 * learnt, or it's @StepByStep.
 */
public final class EndpointCalls implements Calls {

    private final StewardEndpoints endpoints;
    final Endpoint e;
    private final String param;
    private final Collection<?> items;
    private final int times;
    private final Object[] written;      // a written call's values (null, 0, false: not given): fixed for every call
    private final Class<? extends StewardAction> as;   // listed as this action (its name, priority, "up to")

    EndpointCalls(StewardEndpoints endpoints, Endpoint e, String param, Collection<?> items, int times) {
        this(endpoints, e, param, items, times, null, null);
    }

    EndpointCalls(StewardEndpoints endpoints, Endpoint e, String param, Collection<?> items, int times, Object[] written) {
        this(endpoints, e, param, items, times, written, null);
    }

    private EndpointCalls(StewardEndpoints endpoints, Endpoint e, String param, Collection<?> items, int times, Object[] written,
                          Class<? extends StewardAction> as) {
        this.endpoints = endpoints;
        this.e = e;
        this.param = param;
        this.items = items;
        this.times = times;
        this.written = written;
        this.as = as;
    }

    /**
     * Listed as an action class: its name ("extra-markets"), priority and "up to", each call still at its own cost
     * ({@code endpoints.calls(OddsEndpoints.class, o -> o.eventOdds(null, null, null, "skybet")).forEach(matches).as(ExtraMarkets.class)}).
     */
    public EndpointCalls as(Class<? extends StewardAction> action) {
        return new EndpointCalls(endpoints, e, param, items, times, written, action);
    }

    /** One call per item for this parameter, instead of the endpoint's @ForEach: {@code forEach("eventId", followed)}. */
    public EndpointCalls forEach(String param, Collection<?> items) {
        e.index(param, "forEach");
        return new EndpointCalls(endpoints, e, param, List.copyOf(items), times, written, as);
    }

    /**
     * One call per item, each a record whose fields fill the parameters of the same names, instead of the endpoint's
     * @ForEach: {@code forEach(List.of(new Match("soccer_epl", "e1")))}.
     */
    public EndpointCalls forEach(Collection<? extends Record> items) {
        return new EndpointCalls(endpoints, e, RECORDS, List.copyOf(items), times, written, as);
    }

    private static final String RECORDS = "\u0000records";   // forEach(items): records fill by name

    /** Each call this many times: a bet window's call per game, 3 windows each. */
    public EndpointCalls times(int n) {
        if (n < 0) {
            throw new IllegalArgumentException(e.name + ": times can't be negative (" + n + ")");
        }
        return new EndpointCalls(endpoints, e, param, items, n, written, as);
    }

    @Override
    public ActionInfo action() {
        List<Object[]> all = args();
        Object[] first = all.isEmpty() ? endpoints.withs(e) : all.get(0);
        if (as != null && all.isEmpty()) {
            return TypedActions.action(as);                  // nothing listed: the action as declared
        }
        long cost = endpoints.cost(e, first);
        if (as != null) {                                     // the action's name, priority and "up to"; the call's cost
            ActionInfo named = TypedActions.action(as, cost);
            return all.isEmpty() && endpoints.atMost(e).isPresent() || e.stepByStep ? named.ranged() : named;
        }
        ActionInfo a = ActionInfo.of(e.resource, e.name, Cost.each(cost)).at(e.priority());
        boolean unknown = all.isEmpty() && endpoints.atMost(e).isPresent();
        boolean pagesGuessed = e.pages() && all.stream().anyMatch(x -> !endpoints.pagesLearnt(e, x));
        return unknown || pagesGuessed || e.stepByStep ? a.ranged() : a;
    }

    @Override
    public List<Entry> calls() {
        List<Object[]> all = args();
        List<Entry> out = new ArrayList<>();
        OptionalLong atMost = all.isEmpty() ? endpoints.atMost(e) : OptionalLong.empty();
        if (atMost.isPresent()) {
            long most = atMost.getAsLong();
            String why = e.after != null ? "list known after " + e.after : "list not known yet";
            for (long i = 1; i <= most; i++) {
                out.add(new Entry(e.name + " (up to " + most + ", " + why + ")", null, null, true));
            }
            return out;
        }
        for (Object[] a : all) {
            StewardEndpoints.State s = endpoints.state(e, a, null);
            long pages = endpoints.pages(e, a);
            long cost = endpoints.cost(e, a);
            for (long p = 1; p <= pages; p++) {
                out.add(new Entry(label(a) + (pages > 1 ? " page " + p : ""), e.why.isBlank() ? null : e.why, group(a),
                        s.due(), s.due() ? null : e.notDue.isBlank() ? s.why() : e.notDue, cost));
            }
        }
        return out;
    }

    /** A handle for each call due now, to fetch, read or ask about: {@code for (EndpointCall c : calls.due()) c.fetchIfDue();}. */
    public List<EndpointCall> due() {
        return dueArgs().stream().map(a -> EndpointCall.of(endpoints, e, a)).toList();
    }

    /** The due calls' arguments, listed now (so after the call they depend on has run, its values are known). */
    List<Object[]> dueArgs() {
        return args().stream().filter(a -> endpoints.state(e, a, null).due()).toList();
    }

    /** Makes one call as Steward does: pages looped, the response saved, the fetch logged. */
    void fetch(Object[] args) {
        endpoints.fetch(e, args);
    }

    /** Whether a plan may make some of these calls and stop, rather than all or none. */
    boolean stepByStep() {
        return e.stepByStep;
    }

    /** Whether these calls' values come from another's (its @ForEach after), so that one runs first. */
    boolean waitsFor(EndpointCalls other) {
        return e.after != null && other.e.api == e.api && other.e.method().equals(e.after);
    }

    /** Every call it lists, due or not (ActionRules: which an action matches). */
    List<Object[]> listed() {
        return args();
    }

    /** A call as people read it: with @Describe, its values' names and what ("Premier League · results"); else its key. */
    private String label(Object[] a) {
        CallNames names = endpoints.names;
        if (e.what.isBlank() && names == null) {
            return e.key(a);
        }
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < e.params.length; i++) {
            if (i != e.pageIndex && !e.with.containsKey(i) && !given(i) && a[i] != null && e.argMap(a).containsKey(e.params[i])) {
                parts.add(name(e.params[i], a[i]));
            }
        }
        if (!e.what.isBlank()) {
            parts.add(e.what);
        }
        return String.join(" · ", parts);
    }

    /** The name of its @Describe group parameter's value (null: no group). */
    private String group(Object[] a) {
        if (e.group.isBlank()) {
            return null;
        }
        for (int i = 0; i < e.params.length; i++) {
            if (e.params[i].equals(e.group)) {
                CallNames names = endpoints.names;
                String g = names == null ? null : names.group(e.group, a[i]);
                return g != null ? g : String.valueOf(a[i]);
            }
        }
        return null;
    }

    private String name(String param, Object value) {
        CallNames names = endpoints.names;
        String n = names == null ? null : names.name(param, value);
        return n != null ? n : String.valueOf(value);
    }

    /** Each call's arguments: the endpoint's @With filled, one per value (or item), each {@code times} times. */
    private List<Object[]> args() {
        int index;
        Collection<?> values;
        boolean records = RECORDS.equals(param);
        if (records) {
            index = -1;
            values = items;
        } else if (param != null) {
            index = e.index(param, "forEach");
            values = items;
        } else if (e.forEachFields) {
            index = -1;
            values = endpoints.values(e);
        } else if (e.forEachIndex >= 0) {
            index = e.forEachIndex;
            values = endpoints.values(e);
        } else {
            index = -1;
            values = Collections.singletonList(null);
        }
        List<Object[]> out = new ArrayList<>();
        for (Object v : values) {
            for (int t = 0; t < times; t++) {
                Object[] a = endpoints.withs(e);
                for (int i = 0; written != null && i < written.length; i++) {
                    if (given(i)) {
                        a[i] = written[i];
                    }
                }
                if (index >= 0) {
                    a[index] = v;
                } else if ((records || param == null && e.forEachFields) && v != null && v.getClass().isRecord()) {
                    TypedActions.fields(v).forEach((name, value) -> {   // an item's fields fill the parameters by name
                        for (int i = 0; i < e.params.length; i++) {
                            if (e.params[i].equals(name)) {
                                a[i] = value;
                            }
                        }
                    });
                } else if (param == null && e.forEachFields && e.forEachIndex >= 0) {
                    a[e.forEachIndex] = v;                               // a plain value: the one parameter left
                }
                if (e.pages()) {
                    a[e.pageIndex] = 1;
                }
                out.add(a);
            }
        }
        return out;
    }

    /** Whether the written call gave this parameter a value (null, 0 and false count as not given). */
    private boolean given(int i) {
        if (written == null || i >= written.length || written[i] == null) {
            return false;
        }
        Object v = written[i];
        return !(v instanceof Boolean b && !b) && !(v instanceof Number n && n.doubleValue() == 0);
    }
}
