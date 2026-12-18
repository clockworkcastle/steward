package io.github.clockworkcastle.steward;

import java.util.List;

/**
 * Whether work is affordable now, and everything else a page needs before it runs: one answer, from
 * {@code steward.estimate(work)}, {@code steward.estimate(resource, cost)} or {@code plan.estimate()}. It spends nothing
 * and holds nothing, so the chosen work is checked again when it runs.
 * <pre>
 * Estimate e = steward.estimate(new Squads().times(12));
 * e.affordable();   // true: it fits now at its priority
 * e.text();         // "12 calls · 850 remaining · fits 70 times"
 * e.ask();          // whether to ask the person first; e.why(), e.choices() for the pop-up
 * e.level(Level.Bands.of(60, 25));   // Low / Medium / High / No Usage
 * </pre>
 *
 * The answer: {@code affordable}, {@code text} (number first), {@code howMany} more fit (0: none; Long.MAX_VALUE: it
 * costs nothing). The numbers: {@code cost} (all-or-nothing work at its most, step-by-step at its likely cost),
 * {@code upTo} (an "at most" count), {@code likely} and {@code most} (learnt from runs, else declared),
 * {@code remaining} (what can be spent now at its priority), {@code afterTheReset} and {@code optional} (a plan's work
 * after the reset, and its optional part). The pop-up: {@code ask}, {@code why} (null: no need to ask),
 * {@code choices}. The hints: {@code useItOrLoseIt} (lots unused and the reset near), {@code usage} (the allowance now),
 * {@code perRun} (what {@link #level} works from).
 */
public record Estimate(boolean affordable, long cost, boolean upTo, long likely, long most, long remaining, long howMany,
                       String text, boolean ask, String why, List<Choice> choices, boolean useItOrLoseIt,
                       long afterTheReset, long optional, Steward.Balance usage, Level.Basis perRun) {

    /** All of it; what fits (an "at most" or step-by-step action); only the important parts (a plan); not now. */
    public enum Kind {
        ALL, WHAT_FITS, IMPORTANT_ONLY, NOT_NOW
    }

    /** One choice: how many units (an action's) or which parts (a plan's), what that costs, whether it's affordable, and its line. */
    public record Choice(Kind kind, long units, long cost, boolean affordable, String text, List<Part> parts) {

        public Choice {
            parts = List.copyOf(parts);
        }
    }

    /** One part of a plan's choice: an action by name and its units. */
    public record Part(String action, long units) {
    }

    public Estimate {
        choices = List.copyOf(choices);
    }

    /** The choice of this kind, or null if it isn't offered. */
    public Choice choice(Kind kind) {
        return choices.stream().filter(c -> c.kind() == kind).findFirst().orElse(null);
    }

    /** How heavy one run of this work is against the app's bands: Low, Medium, High, or None when it costs nothing. */
    public Level level(Level.Bands bands) {
        return Level.of(perRun, bands);
    }
}
