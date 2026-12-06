package io.github.clockworkcastle.steward;

/**
 * Something an app does with a resource, named, with its cost: e.g. "timetables", 1 call per station. Declared once
 * (a constant beside the code that does it), then estimated, run and planned through Steward, which learns what its
 * runs really cost.
 *
 * @param upTo the units passed are the most it might need (e.g. "up to 75 calls"), not what it will
 * @param holds a run holds its likely cost (Action.reserved) while it runs, so other work can't spend it (a followed game)
 */
public record Action(String resource, String name, Cost cost, Mode mode, Priority priority, boolean upTo, boolean holds) {

    /** How an action spends. */
    public enum Mode {
        /** All its calls or none: refused before it starts unless its most fits (a batch). */
        ALL_OR_NOTHING,
        /** Call by call, each checked: it stops where the allowance can't take the next (a feed, a loop). */
        STEP_BY_STEP
    }

    /** An all-or-nothing action at normal priority. */
    public static Action of(String resource, String name, Cost cost) {
        return new Action(resource, name, cost, Mode.ALL_OR_NOTHING, Priority.NORMAL, false, false);
    }

    /** Spends call by call, each checked, stopping when the allowance can't take the next. */
    public Action stepByStep() {
        return new Action(resource, name, cost, Mode.STEP_BY_STEP, priority, upTo, holds);
    }

    /** Runs at this priority. */
    public Action at(Priority p) {
        return new Action(resource, name, cost, mode, p, upTo, holds);
    }

    /** The units passed are the most it might need: "up to 75 calls". */
    public Action ranged() {
        return new Action(resource, name, cost, mode, priority, true, holds);
    }

    /**
     * A run holds its likely cost while it runs (Steward.run): other work can't spend what it's counting on, it spends
     * from its hold, and what's left of the hold is released when it ends. For work that must not stop half way.
     */
    public Action reserved() {
        return new Action(resource, name, cost, mode, priority, upTo, true);
    }
}
