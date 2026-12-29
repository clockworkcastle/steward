package io.github.clockworkcastle.steward;

import java.util.List;

import io.github.clockworkcastle.steward.Estimate.Choice;

/**
 * The JSON of Steward's answers, for its web API and Actuator endpoint: records with the same simple names and fields
 * as the answer classes (Steward's Estimate, {@link Calls.Breakdown}, {@link Calls.Line}),
 * which have no public constructors. AnswersJsonTest keeps them in step.
 */
final class AnswersJson {

    private AnswersJson() {
    }

    record Estimate(boolean affordable, long cost, boolean upTo, long likely, long most, long remaining, long howMany,
                    String text, boolean ask, String why, List<Choice> choices,
                    boolean useItOrLoseIt, long afterTheReset, long optional, Steward.Balance usage, Level.Basis perRun) {
    }

    record Breakdown(String api, String action, Priority priority, String unit, int due, int total, String cost, long amount,
                  List<Line> calls) {

        static Breakdown of(Calls.Breakdown a) {
            return new Breakdown(a.api(), a.action(), a.priority(), a.unit(), a.due(), a.total(), a.cost(), a.amount(),
                    a.calls().stream().map(Line::of).toList());
        }
    }

    record Line(Integer order, String label, String why, String group, boolean due, String notDueBecause, long cost) {

        static Line of(Calls.Line l) {
            return new Line(l.order(), l.label(), l.why(), l.group(), l.due(), l.notDueBecause(), l.cost());
        }
    }
}
