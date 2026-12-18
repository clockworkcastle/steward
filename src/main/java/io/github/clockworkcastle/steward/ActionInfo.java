package io.github.clockworkcastle.steward;

import java.time.Duration;
import java.util.Objects;

/**
 * What Steward knows about an action: the allowance it spends, its name, its estimated cost of one, how it spends,
 * its priority, and whether its units are a most ("up to"). Steward makes these from an app's action classes
 * ({@link StewardAction}) and from endpoint calls, and hands them out to read ({@code job.action()}, {@code calls.action()},
 * {@code actions.action(name)}); an app declares work as an {@link StewardAction} class, never as one of these.
 */
public final class ActionInfo implements Work {

    /** How an action spends. */
    public enum Mode {
        /** All its calls or none: refused before it starts unless its most fits (a batch). */
        ALL_OR_NOTHING,
        /** Call by call, each checked: it stops where the allowance can't take the next (a feed, a loop). */
        STEP_BY_STEP
    }

    private final String resource;
    private final String name;
    private final Cost estimatedCost;
    private final Mode mode;
    private final Priority priority;
    private final boolean upTo;
    private final boolean holds;

    ActionInfo(String resource, String name, Cost estimatedCost, Mode mode, Priority priority, boolean upTo, boolean holds) {
        this.resource = resource;
        this.name = name;
        this.estimatedCost = estimatedCost;
        this.mode = mode;
        this.priority = priority;
        this.upTo = upTo;
        this.holds = holds;
    }

    /** An all-or-nothing action at normal priority (Steward's own, and its tests'). */
    static ActionInfo of(String resource, String name, Cost estimatedCost) {
        return new ActionInfo(resource, name, estimatedCost, Mode.ALL_OR_NOTHING, Priority.NORMAL, false, false);
    }

    /** Spends call by call, each checked, stopping when the allowance can't take the next. */
    ActionInfo stepByStep() {
        return new ActionInfo(resource, name, estimatedCost, Mode.STEP_BY_STEP, priority, upTo, holds);
    }

    /** Runs at this priority. */
    ActionInfo at(Priority p) {
        return new ActionInfo(resource, name, estimatedCost, mode, p, upTo, holds);
    }

    /** The units passed are the most it might need: "up to 75 calls". */
    ActionInfo ranged() {
        return new ActionInfo(resource, name, estimatedCost, mode, priority, true, holds);
    }

    /**
     * A run holds its likely cost while it runs (Steward.run): other work can't spend what it's counting on, it spends
     * from its hold, and what's left of the hold is released when it ends. For work that must not stop half way.
     */
    ActionInfo reserved() {
        return new ActionInfo(resource, name, estimatedCost, mode, priority, upTo, true);
    }

    /** This action so many times. */
    Job times(long count) {
        return new Job(this, count, null);
    }

    /** This action repeated at this frequency: {@code every(Duration.ofSeconds(120)).over(Duration.ofHours(2))} is 60. */
    Every every(Duration frequency) {
        return new Every(this, frequency);
    }

    /** Once. */
    @Override
    public Job job() {
        return times(1);
    }

    /** The allowance it spends ("goal-api"). */
    public String resource() { return resource; }

    /** Its name ("squads"). */
    public String name() { return name; }

    /** What one costs, as estimated (runs then learn the actual cost). */
    public Cost estimatedCost() { return estimatedCost; }

    /** All or nothing, or step by step. */
    public Mode mode() { return mode; }

    /** The priority it runs at. */
    public Priority priority() { return priority; }

    /** Its units are a most ("up to 75 calls"), not an exact count. */
    public boolean upTo() { return upTo; }

    /** A run holds its likely cost while it runs. */
    public boolean holds() { return holds; }

    @Override
    public boolean equals(Object o) {
        return o instanceof ActionInfo a && upTo == a.upTo && holds == a.holds && Objects.equals(resource, a.resource)
                && Objects.equals(name, a.name) && Objects.equals(estimatedCost, a.estimatedCost) && mode == a.mode
                && priority == a.priority;
    }

    @Override
    public int hashCode() {
        return Objects.hash(resource, name, estimatedCost, mode, priority, upTo, holds);
    }

    @Override
    public String toString() {
        return "ActionInfo[" + resource + " " + name + ", " + estimatedCost + ", " + mode + ", " + priority
                + (upTo ? ", up to" : "") + (holds ? ", holds" : "") + "]";
    }

    /** An action at a frequency, waiting for how long it goes on ({@link #over}). */
    public record Every(ActionInfo action, Duration frequency) {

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
}
