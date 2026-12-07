package io.github.clockworkcastle.steward;

import java.time.Duration;

/**
 * Something an app does with a resource, named, with its estimated cost: e.g. "timetables", 1 call per station. Declared once
 * (a constant beside the code that does it), then estimated, run and planned through Steward, which learns what its
 * runs really cost. How many times it runs is the job's ({@link #times}, {@link #every}); on its own it counts as once.
 *
 * @param upTo the units passed are the most it might need (e.g. "up to 75 calls"), not what it will
 * @param holds a run holds its likely cost (Action.reserved) while it runs, so other work can't spend it (a followed game)
 */
public record Action(String resource, String name, Cost estimatedCost, Mode mode, Priority priority, boolean upTo, boolean holds) implements Work {

    /** How an action spends. */
    public enum Mode {
        /** All its calls or none: refused before it starts unless its most fits (a batch). */
        ALL_OR_NOTHING,
        /** Call by call, each checked: it stops where the allowance can't take the next (a feed, a loop). */
        STEP_BY_STEP
    }

    /** An all-or-nothing action at normal priority. */
    public static Action of(String resource, String name, Cost estimatedCost) {
        return new Action(resource, name, estimatedCost, Mode.ALL_OR_NOTHING, Priority.NORMAL, false, false);
    }

    /** Spends call by call, each checked, stopping when the allowance can't take the next. */
    public Action stepByStep() {
        return new Action(resource, name, estimatedCost, Mode.STEP_BY_STEP, priority, upTo, holds);
    }

    /** Runs at this priority. */
    public Action at(Priority p) {
        return new Action(resource, name, estimatedCost, mode, p, upTo, holds);
    }

    /** The units passed are the most it might need: "up to 75 calls". */
    public Action ranged() {
        return new Action(resource, name, estimatedCost, mode, priority, true, holds);
    }

    /**
     * A run holds its likely cost while it runs (Steward.run): other work can't spend what it's counting on, it spends
     * from its hold, and what's left of the hold is released when it ends. For work that must not stop half way.
     */
    public Action reserved() {
        return new Action(resource, name, estimatedCost, mode, priority, upTo, true);
    }

    /** This action so many times: 5 competitions, 40 pages. */
    public Job times(long count) {
        return new Job(this, count, null);
    }

    /** This action repeated at this frequency: {@code every(Duration.ofSeconds(120)).over(Duration.ofHours(2))} is 60. */
    public Every every(Duration frequency) {
        return new Every(this, frequency);
    }

    /** Once. */
    @Override
    public Job job() {
        return times(1);
    }

    /** An action at a frequency, waiting for how long it goes on ({@link #over}). */
    public record Every(Action action, Duration frequency) {

        public Every {
            if (frequency == null || frequency.isNegative() || frequency.isZero()) {
                throw new IllegalArgumentException(action.name() + ": every needs a positive frequency, not " + frequency);
            }
        }

        /** For this long: the count is span ÷ frequency, rounded down, at least 1. Its cost is learnt per frequency. */
        public Job over(Duration span) {
            if (span == null || span.isNegative() || span.isZero()) {
                throw new IllegalArgumentException(action.name() + ": over needs a positive span, not " + span);
            }
            long count = Math.max(1, span.toMillis() / frequency.toMillis());
            long ms = frequency.toMillis();
            return new Job(action, count, "every " + (ms % 1000 == 0 ? ms / 1000 + " s" : ms + " ms"));
        }
    }

    /** @deprecated use estimatedCost() (until 1.0) */
    @Deprecated
    public Cost cost() {
        return estimatedCost;
    }
}
