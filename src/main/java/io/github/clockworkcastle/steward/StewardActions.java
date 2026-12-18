package io.github.clockworkcastle.steward;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * An app's declared actions and their calls lists, by name, and what a page asks about them: an estimate for one
 * action, an estimate for several as one plan, and an action's calls. Plain Java; Steward's web API (Spring Boot) and
 * Actuator endpoint answer from it. Asking spends and holds nothing: the work is checked again when it runs.
 */
public final class StewardActions {

    private final Steward steward;
    private final Map<String, ActionInfo> actions = new LinkedHashMap<>();
    private final Map<String, Calls> calls = new LinkedHashMap<>();
    private final Map<String, Class<? extends StewardAction>> classes = new LinkedHashMap<>();   // "live-refresh"

    private StewardActions(Steward steward, Collection<ActionInfo> declared, Collection<? extends Calls> lists) {
        this.steward = steward;
        for (ActionInfo a : declared) {
            if (actions.putIfAbsent(a.name(), a) != null) {
                throw new IllegalStateException("Two actions are named \"" + a.name() + "\": each needs its own name");
            }
        }
        for (Calls c : lists) {
            if (calls.putIfAbsent(c.action().name(), c) != null) {
                throw new IllegalStateException("Two calls lists for \"" + c.action().name() + "\": one each");
            }
            ActionInfo known = actions.putIfAbsent(c.action().name(), c.action());              // a calls list declares its action
            if (known != null && !known.resource().equals(c.action().resource())) {
                throw new IllegalStateException("Two actions are named \"" + known.name() + "\": each needs its own name");
            }
        }
    }

    /** These calls lists (two with one name fail here, naming it). */
    public static StewardActions of(Steward steward, Collection<? extends Calls> calls) {
        return new StewardActions(steward, List.of(), calls);
    }

    /** With the app's action classes too, by name in kebab case ("live-refresh"). */
    public static StewardActions of(Steward steward, Collection<? extends Calls> calls, Collection<Class<? extends StewardAction>> classes) {
        return of(steward, List.of(), calls, classes);
    }

    /** Steward's own and its tests': descriptions made in the package, with calls lists. */
    static StewardActions ofDeclared(Steward steward, Collection<ActionInfo> actions, Collection<? extends Calls> calls) {
        return new StewardActions(steward, actions, calls);
    }

    /** The same with action classes. */
    static StewardActions of(Steward steward, Collection<ActionInfo> actions, Collection<? extends Calls> calls,
                      Collection<Class<? extends StewardAction>> classes) {
        StewardActions a = new StewardActions(steward, actions, calls);
        for (Class<? extends StewardAction> c : classes) {
            String name = TypedActions.name(c);
            if (a.classes.putIfAbsent(name, c) != null) {
                throw new IllegalStateException("Two actions are named \"" + name + "\": each needs its own name");
            }
            if (TypedActions.costed(c)) {                    // by name with units too, like a declared action: as the class says
                ActionInfo own = TypedActions.action(c);
                ActionInfo known = a.actions.put(name, own);
                if (known != null && !known.resource().equals(own.resource())) {
                    throw new IllegalStateException("Two actions are named \"" + name + "\": each needs its own name");
                }
            } else if (a.actions.containsKey(name)) {
                throw new IllegalStateException("Two actions are named \"" + name + "\": each needs its own name");
            }
        }
        return a;
    }

    /** Whether this name is an action class ("live-refresh"). */
    public boolean isClass(String name) {
        return classes.containsKey(name);
    }

    /**
     * A part of a plan as asked for: an action and either its units, or its own calls list priced call by call
     * ({@code calls} "due": the calls due now, the default when no units are given; "all": every call, as from fresh).
     */
    public record Ask(String action, Long units, String calls) {
    }

    /** Whether to ask before an action class runs or is published: its own cost and what it sets off straight away. */
    public Estimate estimate(StewardAction action) {
        Plan plan = steward.plan().add(action);
        if (plan.api() == null) {
            throw new IllegalArgumentException(TypedActions.name(action.getClass()) + " costs nothing and sets nothing off");
        }
        return plan.estimate();
    }

    /** The same for an action class by name, built from its fields as text (the web API's query). */
    public Estimate estimate(String action, Map<String, String> fields) {
        Class<? extends StewardAction> c = classes.get(action);
        if (c == null) {
            throw new IllegalArgumentException("No action class named \"" + action + "\"");
        }
        return estimate(TypedActions.build(c, fields));
    }

    /**
     * What an action costs, worded, for these units (default 1): an action class built from its fields as text
     * ({@code price("extra-markets", 1, Map.of("markets", "btts,totals"))}: "2 credits"), else a declared action's cost.
     * No calls, nothing held.
     */
    public Price price(String action, long units, Map<String, String> fields) {
        checked(units);
        Class<? extends StewardAction> c = classes.get(action);
        ActionInfo a;
        long cost;
        if (c != null) {
            StewardAction built = TypedActions.build(c, fields);
            a = TypedActions.action(c, built.cost());
            cost = built.cost() * units;
        } else {
            a = action(action);
            cost = a.estimatedCost().total(units);
        }
        String unit = steward.balance(a.resource()).unit();
        return new Price(cost, unit, (a.upTo() && cost > 0 ? "up to " : "") + Units.of(cost, unit));
    }

    /** What an action costs: the number, its unit ("credits") and in words ("2 credits"). */
    public record Price(long cost, String unit, String text) {
    }

    /** The actions, by name, in the order given. */
    public Collection<ActionInfo> all() { return List.copyOf(actions.values()); }

    /** A declared action by name: IllegalArgumentException if there's none. */
    public ActionInfo action(String name) {
        ActionInfo a = name == null ? null : actions.get(name);
        if (a == null) {
            throw new IllegalArgumentException("No action named \"" + name + "\" is declared");
        }
        return a;
    }

    /** Whether to ask before this action runs for this many units (settings: what its learnt cost depends on, or null). */
    public Estimate estimate(String action, long units, String settings) {
        ActionInfo a = action(action);
        return steward.plan().add(new Job(a, checked(units), settings)).estimate();
    }

    /** Whether to ask before these run, as one plan; every part must be on the same API. */
    public Estimate estimate(List<Estimate.Part> parts) {
        return estimateFor(parts == null ? null : parts.stream().map(p -> new Ask(p.action(), p.units(), null)).toList());
    }

    /**
     * The same, each part given its units or priced from its own calls list (no units: its due calls; calls "all":
     * every call). The app says which calls (its lists); Steward counts and prices them.
     */
    public Estimate estimateFor(List<Ask> parts) {
        if (parts == null || parts.isEmpty()) {
            throw new IllegalArgumentException("A plan needs at least one part");
        }
        String resource = action(parts.get(0).action()).resource();
        Plan plan = steward.plan();
        for (Ask p : parts) {
            ActionInfo a = action(p.action());
            if (!a.resource().equals(resource)) {
                throw new IllegalArgumentException("One plan is for one API: " + p.action() + " is " + a.resource() + ", not " + resource);
            }
            if (p.units() != null && p.calls() != null) {
                throw new IllegalArgumentException(p.action() + ": give its units or its calls, not both");
            }
            plan.add(p.units() != null ? a.times(checked(p.units())) : listed(p.action(), p.calls()));
        }
        return plan.estimate();
    }

    /** Whether to ask before an action's calls run: its due calls, or every call ("all"), each at its own cost. */
    public Estimate estimate(String action, String calls) {
        return estimateFor(List.of(new Ask(action, null, calls == null ? "due" : calls)));
    }

    /** An action's calls list as work: its due calls ("due" or null), or all of them ("all", as if every one were due). */
    private Calls listed(String action, String which) {
        Calls c = calls.get(action);
        if (c == null) {
            throw new IllegalArgumentException("\"" + action + "\" has no calls list: give its units");
        }
        if (which == null || which.equals("due")) {
            return c;
        }
        if (!which.equals("all")) {
            throw new IllegalArgumentException("calls is \"due\" or \"all\", not \"" + which + "\"");
        }
        return Calls.of(c.action(), () -> c.calls().stream()
                .map(x -> new Calls.Call(x.label(), x.why(), x.group(), true, null, x.cost())).toList());
    }

    /** The calls this action would make: IllegalArgumentException if it isn't declared, NoSuchElementException if it has no calls list. */
    public Calls.Answer calls(String action) {
        action(action);
        Calls c = calls.get(action);
        if (c == null) {
            throw new NoSuchElementException("\"" + action + "\" has no calls list");
        }
        return c.answer(steward);
    }

    /** The calls list for this action on this API, or null (the Actuator endpoint's lookup). */
    Calls callsOn(String resource, String action) {
        Calls c = calls.get(action);
        return c != null && c.action().resource().equals(resource) ? c : null;
    }

    private static long checked(long units) {
        if (units < 0) {
            throw new IllegalArgumentException("units can't be negative: " + units);
        }
        return units;
    }
}
