package io.github.clockworkcastle.steward;

import java.util.ArrayList;
import java.util.List;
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
    Action action();

    /** Its calls in order, due or not, worked out from the app's own data (no calls). */
    List<Call> calls();

    /**
     * One call, in the app's words: what it is ("Oxford United · squad"), what it's for, a group to show it under (a
     * competition, a day; null: none), whether it's due now, and, when it isn't, why not ("saved after their last
     * game"; null: not said).
     */
    record Call(String label, String why, String group, boolean due, String notDueBecause) {

        /** A call with no reason given for not being due. */
        public Call(String label, String why, String group, boolean due) {
            this(label, why, group, due, null);
        }
    }

    /** An action class's calls ({@code Calls.of(Squads.class, ...)}): it must name its API (@StewardApi). */
    static Calls of(Class<? extends StewardAction> action, Supplier<List<Call>> calls) {
        return of(TypedActions.action(action), calls);
    }

    /** This action's calls, from this supplier (asked each time they're counted or answered). */
    static Calls of(Action action, Supplier<List<Call>> calls) {
        return new Calls() {
            @Override public Action action() { return action; }
            @Override public List<Call> calls() { return calls.get(); }
        };
    }

    /**
     * The answer: the API, the action's name, priority and unit, how many calls are due of how many, the due ones' cost
     * line ("2 calls", "up to 2 calls" for an "up to" action) and each call, the due ones numbered from 1 in order.
     */
    record Answer(String api, String action, Priority priority, String unit, int due, int total, String cost,
                  List<Item> calls) {
    }

    /** One call in the answer: {@code order} is its place among the due ones (null: not due). */
    record Item(Integer order, String label, String why, String group, boolean due, String notDueBecause) {
    }

    /** As a job: the action, as many times as calls are due now. */
    @Override
    default Job job() {
        return action().times(calls().stream().filter(Call::due).count());
    }

    /** Steward's answer for these calls: no calls made, nothing held. */
    default Answer answer(Steward steward) {
        Action a = action();
        String unit = steward.balance(a.resource()).unit();
        List<Item> items = new ArrayList<>();
        int due = 0;
        for (Call c : calls()) {
            items.add(new Item(c.due() ? ++due : null, c.label(), c.why(), c.group(), c.due(),
                    c.due() ? null : c.notDueBecause()));
        }
        long cost = a.estimatedCost().total(due);
        String line = (a.upTo() && cost > 0 ? "up to " : "") + Units.of(cost, unit);
        return new Answer(a.resource(), a.name(), a.priority(), unit, due, items.size(), line, List.copyOf(items));
    }
}
