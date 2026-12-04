package io.github.clockworkcastle.steward;

/**
 * A plan of actions on one resource, added up against what's left: e.g. a day's refreshes and feeds before they run.
 * All-or-nothing actions count at their most, step-by-step ones at their likely cost (learnt once there are runs);
 * optional actions must also fit what optional work may spend; items after the reset count against the next period. Made by steward.plan(resource).
 */
public final class Plan {

    /** What a plan adds up to, and its line, number first, e.g. "249 calls · fits · 653 to spare". */
    public record Total(long cost, long available, boolean fits, long afterTheReset, long optional, String text) {
    }

    private final Steward steward;
    private final String resource;
    private long now, later, optional;

    Plan(Steward steward, String resource) {
        this.steward = steward;
        this.resource = resource;
    }

    /** An action with so many units, under no particular settings. */
    public Plan add(Action action, long units) {
        return add(action, units, null);
    }

    /** An action with so many units, under these settings (as the app names them, e.g. "every 2 min"). */
    public Plan add(Action action, long units, String settings) {
        long cost = cost(action, units, settings);
        now += cost;
        if (action.priority() == Priority.OPTIONAL) {
            optional += cost;
        }
        return this;
    }

    /** An action that will run after the reset: it counts against the next period. */
    public Plan afterTheReset(Action action, long units, String settings) {
        later += cost(action, units, settings);
        return this;
    }

    /** The plan added up against what's left now less the reserve (and the next period, for items after the reset). */
    public Total total() {
        Steward.Now n = steward.now(resource);
        long can = steward.available(resource, Priority.NORMAL);
        long nextPeriod = Math.max(0, n.limit() - n.reserve());
        long canOptional = steward.available(resource, Priority.OPTIONAL);
        boolean optionalFits = optional <= canOptional;
        boolean fits = now <= can && later <= nextPeriod && optionalFits;
        String text = now + " " + n.unit() + " · " + (now <= can ? "fits · " + (can - now) + " to spare" : (now - can) + " short");
        if (!optionalFits) {
            text += " · " + optional + " of it optional, " + canOptional + " left for optional work";
        }
        if (later > 0) {
            text += " · " + later + " after the reset" + (later <= nextPeriod ? "" : ", more than a period gives");
        }
        return new Total(now, can, fits, later, optional, text);
    }

    private long cost(Action action, long units, String settings) {
        if (!action.resource().equals(resource)) {
            throw new IllegalArgumentException(action.name() + " is on " + action.resource() + ", not " + resource);
        }
        return steward.planned(action, units, settings);
    }
}
