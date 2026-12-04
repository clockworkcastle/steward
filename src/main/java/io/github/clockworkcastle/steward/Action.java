package io.github.clockworkcastle.steward;

/**
 * Something an app does with a resource, named, with its cost: e.g. "timetables", 1 call per station. Declared once
 * (a constant beside the code that does it), then estimated, run and planned through Steward, which learns what its
 * runs really cost.
 *
 * @param upTo the units passed are the most it might need (e.g. "up to 75 calls"), not what it will
 */
public record Action(String resource, String name, Cost cost, Mode mode, Priority priority, boolean upTo) {

    /** How an action spends. */
    public enum Mode {
        /** All its calls or none: refused before it starts unless its most fits (a batch). */
        ALL_OR_NOTHING,
        /** Call by call, each checked: it stops where the allowance can't take the next (a feed, a loop). */
        STEP_BY_STEP
    }

    /** An all-or-nothing action at normal priority. */
    public static Action of(String resource, String name, Cost cost) {
        return new Action(resource, name, cost, Mode.ALL_OR_NOTHING, Priority.NORMAL, false);
    }

    /** Spends call by call, each checked, stopping when the allowance can't take the next. */
    public Action stepByStep() {
        return new Action(resource, name, cost, Mode.STEP_BY_STEP, priority, upTo);
    }

    /** Runs at this priority. */
    public Action at(Priority p) {
        return new Action(resource, name, cost, mode, p, upTo);
    }

    /** The units passed are the most it might need: "up to 75 calls". */
    public Action ranged() {
        return new Action(resource, name, cost, mode, priority, true);
    }
}
