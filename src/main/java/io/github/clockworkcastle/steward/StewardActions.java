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
    boolean isClass(String name) {
        return classes.containsKey(name);
    }

    /**
     * Work asked for by name: an action and its units ({@code Ask.of("squads").units(12)}), an action class from its
     * fields as text ({@code Ask.of("extra-markets").fields(Map.of("markets", "btts"))}), or an action's own calls list,
     * call by call ({@code calls}: "due", the default when nothing else is given, or "all", as from fresh).
     * {@code settings}: what a learnt cost depends on (null: none).
     */
    public record Ask(String action, Long units, String calls, Map<String, String> fields, String settings) {

        /** This action, nothing else said yet. */
        public static Ask of(String action) {
            return new Ask(action, null, null, null, null);
        }

        /** For this many units. */
        public Ask units(long units) {
            return new Ask(action, units, calls, fields, settings);
        }

        /** Its own calls list: "due" or "all". */
        public Ask calls(String calls) {
            return new Ask(action, units, calls, fields, settings);
        }

        /** An action class's fields, as text. */
        public Ask fields(Map<String, String> fields) {
            return new Ask(action, units, calls, fields, settings);
        }

        /** What its learnt cost depends on. */
        public Ask settings(String settings) {
            return new Ask(action, units, calls, fields, settings);
        }
    }

    /**
     * Whether to ask before this work runs: an action class from its fields (its own cost and what it sets off), or an
     * action's units or calls list.
     */
    public Estimate estimate(Ask ask) {
        if (ask.units() == null && ask.calls() == null && classes.containsKey(ask.action())) {
            StewardAction built = TypedActions.build(classes.get(ask.action()), ask.fields() == null ? Map.of() : ask.fields());
            Plan plan = steward.plan().add(built);
            if (plan.api() == null) {
                throw new IllegalArgumentException(ask.action() + " costs nothing and sets nothing off");
            }
            return plan.estimate();
        }
        return estimate(List.of(ask));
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

    /**
     * Whether to ask before these run, as one plan; every part must be on the same API. Each part is given its units,
     * or priced from its own calls list (no units: its due calls; calls "all": every call).
     */
    public Estimate estimate(List<Ask> parts) {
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
            plan.add(p.units() == null ? listed(p.action(), p.calls())
                    : p.settings() == null ? a.times(checked(p.units())) : new Job(a, checked(p.units()), p.settings()));
        }
        return plan.estimate();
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
                .map(x -> new Calls.Entry(x.label(), x.why(), x.group(), true, null, x.cost())).toList());
    }

    /** The calls this action would make: IllegalArgumentException if it isn't declared, NoSuchElementException if it has no calls list. */
    public Calls.Breakdown calls(String action) {
        action(action);
        Calls c = calls.get(action);
        if (c == null) {
            throw new NoSuchElementException("\"" + action + "\" has no calls list");
        }
        return c.breakdown(steward);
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
