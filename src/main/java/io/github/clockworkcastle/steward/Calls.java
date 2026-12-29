package io.github.clockworkcastle.steward;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * One action and the calls it will make this time: an app's list, in the order the work makes them (the order What
 * Fits cuts them in), each with whether it's due now, built from the app's own data and settings each time it's asked.
 * Only the app knows its calls; Steward counts them and answers the rest (the API, the action's priority, the unit, how
 * many are due, their order and cost). Add it to a plan ({@code steward.plan().add(fixtures)}: its due calls, or all of
 * them after {@code plan.all()}), run it, or answer it ({@link #answer(Steward)}); declared as a Spring bean it's also on
 * {@code /actuator/steward/{api}/{action}}.
 */
public non-sealed interface Calls extends Work {

    /** The declared action whose calls these are. */
    ActionInfo action();

    /** Its calls in order, due or not, worked out from the app's own data (no calls). */
    List<Entry> calls();

    /**
     * One call, in the app's words: what it is ("Oxford United · squad"), what it's for, a group to show it under (a
     * competition, a day; null: none), whether it's due now, and, when it isn't, why not ("saved after their last
     * game"; null: not said), and what it costs (null: the action's cost per unit).
     */
    record Entry(String label, String why, String group, boolean due, String notDueBecause, Long cost) {

        /** A call at the action's cost per unit. */
        public Entry(String label, String why, String group, boolean due, String notDueBecause) {
            this(label, why, group, due, notDueBecause, null);
        }

        /** A call with no reason given for not being due. */
        public Entry(String label, String why, String group, boolean due) {
            this(label, why, group, due, null, null);
        }
    }

    /** An action class's calls ({@code Calls.of(Squads.class, ...)}): it must name its API (@Spends). */
    static Calls of(Class<? extends StewardAction> action, Supplier<List<Entry>> calls) {
        return of(TypedActions.action(action), calls);
    }

    /** This action's calls, from this supplier (asked each time they're counted or answered). */
    static Calls of(ActionInfo action, Supplier<List<Entry>> calls) {
        return new Calls() {
            @Override public ActionInfo action() { return action; }
            @Override public List<Entry> calls() { return calls.get(); }
        };
    }

    /**
     * The answer: the API, the action's name, priority and unit, how many calls are due of how many, the due ones' cost
     * line ("24 credits", "up to 2 calls" for an "up to" action) and as a number, and each call with its own cost, the
     * due ones numbered from 1 in order.
     */
    final class Breakdown {

        private final String api;
        private final String action;
        private final Priority priority;
        private final String unit;
        private final int due;
        private final int total;
        private final String cost;
        private final long amount;
        private final List<Line> calls;

        Breakdown(String api, String action, Priority priority, String unit, int due, int total, String cost, long amount, List<Line> calls) {
            this.api = api;
            this.action = action;
            this.priority = priority;
            this.unit = unit;
            this.due = due;
            this.total = total;
            this.cost = cost;
            this.amount = amount;
            this.calls = List.copyOf(calls);
        }

        public String api() {
            return api;
        }

        public String action() {
            return action;
        }

        public Priority priority() {
            return priority;
        }

        public String unit() {
            return unit;
        }

        public int due() {
            return due;
        }

        public int total() {
            return total;
        }

        public String cost() {
            return cost;
        }

        public long amount() {
            return amount;
        }

        public List<Line> calls() {
            return calls;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Breakdown o && Objects.equals(api, o.api) && Objects.equals(action, o.action) && Objects.equals(priority, o.priority) && Objects.equals(unit, o.unit) && due == o.due && total == o.total && Objects.equals(cost, o.cost) && amount == o.amount && Objects.equals(calls, o.calls);
        }

        @Override
        public int hashCode() {
            return Objects.hash(api, action, priority, unit, due, total, cost, amount, calls);
        }

        @Override
        public String toString() {
            return "Breakdown[api=" + api + ", action=" + action + ", priority=" + priority + ", unit=" + unit + ", due=" + due + ", total=" + total + ", cost=" + cost + ", amount=" + amount + ", calls=" + calls + "]";
        }
    }

    /** One call in the answer: {@code order} is its place among the due ones (null: not due), and what it costs. */
    final class Line {

        private final Integer order;
        private final String label;
        private final String why;
        private final String group;
        private final boolean due;
        private final String notDueBecause;
        private final long cost;

        Line(Integer order, String label, String why, String group, boolean due, String notDueBecause, long cost) {
            this.order = order;
            this.label = label;
            this.why = why;
            this.group = group;
            this.due = due;
            this.notDueBecause = notDueBecause;
            this.cost = cost;
        }

        public Integer order() {
            return order;
        }

        public String label() {
            return label;
        }

        public String why() {
            return why;
        }

        public String group() {
            return group;
        }

        public boolean due() {
            return due;
        }

        public String notDueBecause() {
            return notDueBecause;
        }

        public long cost() {
            return cost;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Line o && Objects.equals(order, o.order) && Objects.equals(label, o.label) && Objects.equals(why, o.why) && Objects.equals(group, o.group) && due == o.due && Objects.equals(notDueBecause, o.notDueBecause) && cost == o.cost;
        }

        @Override
        public int hashCode() {
            return Objects.hash(order, label, why, group, due, notDueBecause, cost);
        }

        @Override
        public String toString() {
            return "Line[order=" + order + ", label=" + label + ", why=" + why + ", group=" + group + ", due=" + due + ", notDueBecause=" + notDueBecause + ", cost=" + cost + "]";
        }
    }

    /** As a job: the action, as many times as calls are due now. */
    @Override
    default Job job() {
        return action().times(calls().stream().filter(Entry::due).count());
    }

    /** Steward's answer for these calls: no calls made, nothing held. */
    default Breakdown breakdown(Steward steward) {
        ActionInfo a = action();
        String unit = steward.balance(a.resource()).unit();
        List<Line> items = new ArrayList<>();
        int due = 0;
        long own = 0;
        boolean priced = false;                                       // a call says its own cost
        for (Entry c : calls()) {
            long each = c.cost() != null ? c.cost() : a.estimatedCost().total(1);
            priced |= c.cost() != null;
            if (c.due()) {
                own += each;
            }
            items.add(new Line(c.due() ? ++due : null, c.label(), c.why(), c.group(), c.due(),
                    c.due() ? null : c.notDueBecause(), each));
        }
        long cost = priced ? own : a.estimatedCost().total(due);
        String line = (a.upTo() && cost > 0 ? "up to " : "") + Units.of(cost, unit);
        return new Breakdown(a.resource(), a.name(), a.priority(), unit, due, items.size(), line, cost, List.copyOf(items));
    }
}
