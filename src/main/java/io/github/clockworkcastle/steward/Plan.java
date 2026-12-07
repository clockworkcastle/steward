package io.github.clockworkcastle.steward;

import java.util.ArrayList;
import java.util.List;

/**
 * The work an app is about to do, job by job, read before it runs: what it costs and how many more times it fits
 * ({@link #estimate}), or the choices to put to the person ({@link #confirmation}).
 * <pre>
 * steward.plan()
 *        .add(FIXTURES.times(5))
 *        .add(LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
 *        .afterTheReset(BACKFILL.times(40))
 *        .estimate();          // "125 calls · fits · 777 to spare · 40 after the reset"
 * </pre>
 * All-or-nothing actions count at their most, step-by-step ones at their likely cost (learnt once there are runs);
 * optional actions must also fit what optional work may spend; jobs after the reset count against the next period.
 * Every job must be on the same allowance. Made by steward.plan(). Reading it spends nothing.
 */
public final class Plan {

    /**
     * What a plan adds up to, and its line, number first: "249 calls · fits · 653 to spare", or for one job "about 81
     * calls · 707 remaining · fits 8 times".
     *
     * @param available what can be spent now at the plan's priority (the same as remaining())
     * @param howMany   how many times the plan fits in that (0: it doesn't; Long.MAX_VALUE: it costs nothing)
     */
    public record Total(long cost, long available, boolean fits, long afterTheReset, long optional, long howMany, String text) {

        /** What can be spent now at the plan's priority, as Balance says remaining. */
        public long remaining() {
            return available;
        }
    }

    /** One action in the plan, as added: run it with these units and settings (after the reset, if so). */
    public record Item(Action action, long units, String settings, boolean afterTheReset) {
    }

    private final Steward steward;
    private final Estimates estimates;
    private final List<Item> items = new ArrayList<>();
    private String resource;
    private long now, later, optional;

    Plan(Steward steward, Estimates estimates) {
        this.steward = steward;
        this.estimates = estimates;
    }

    /** A job (or an action, once) to do now. */
    public Plan add(Work work) {
        Job j = work.job();
        return add(j.action(), j.count(), j.key());
    }

    /** A job (or an action, once) to do after the reset: it counts against the next period. */
    public Plan afterTheReset(Work work) {
        Job j = work.job();
        return afterTheReset(j.action(), j.count(), j.key());
    }

    /** @deprecated use add(action.times(units)) (until 1.0) */
    @Deprecated
    public Plan add(Action action, long units) {
        return add(action, units, null);
    }

    /** @deprecated use add(action.times(units)) or add(action.every(…).over(…)) (until 1.0) */
    @Deprecated
    public Plan add(Action action, long units, String settings) {
        long cost = cost(action, units, settings);
        items.add(new Item(action, units, settings, false));
        now += cost;
        if (action.priority() == Priority.OPTIONAL) {
            optional += cost;
        }
        return this;
    }

    /** @deprecated use afterTheReset(action.times(units)) (until 1.0) */
    @Deprecated
    public Plan afterTheReset(Action action, long units, String settings) {
        later += cost(action, units, settings);
        items.add(new Item(action, units, settings, true));
        return this;
    }

    /** The plan's actions, in the order added. */
    public List<Item> items() {
        return List.copyOf(items);
    }

    /** Whether to ask the person before running the plan, why, and their choices (Offer). It holds nothing. */
    public Offer confirmation() {
        Item one = one();
        return one != null ? Offer.of(steward, one.action(), one.units(), one.settings()) : Offer.of(steward, this, resource());
    }

    /**
     * What the plan costs against what's remaining now less the reserve (and the next period, for jobs after the
     * reset), whether it fits and how many times. A plan of one job reads as that job: "6 calls · 902 remaining",
     * "up to 75 calls · …", "about 81 calls · 707 remaining · fits 8 times", "1000 calls needed, 902 remaining until it resets".
     */
    public Total estimate() {
        Item one = one();
        if (one == null) {
            return total();
        }
        synchronized (steward) {
            Steward.Estimate e = estimates.estimate(one.action(), one.units(), one.settings());
            long howMany = e.fits() ? estimates.room(one.action(), one.units(), one.settings()).times() : 0;
            String text = e.text() + (!e.fits() || howMany == Long.MAX_VALUE ? "" : howMany == 1 ? " · fits once" : " · fits " + howMany + " times");
            return new Total(e.cost(), e.remaining(), e.fits(), 0, one.action().priority() == Priority.OPTIONAL ? e.cost() : 0,
                    howMany, text);
        }
    }

    /** @deprecated use confirmation() (until 1.0) */
    @Deprecated
    public Offer offer() {
        return Offer.of(steward, this, resource());
    }

    /** @deprecated use estimate() (until 1.0): the same, but a plan of one job reads as a plan */
    @Deprecated
    public Total total() {
        String resource = resource();
        Steward.Balance n = steward.balance(resource);
        long can = steward.available(resource, Priority.NORMAL);
        long nextPeriod = Math.max(0, n.limit() - n.reserve());
        long canOptional = steward.available(resource, Priority.OPTIONAL);
        boolean optionalFits = optional <= canOptional;
        boolean fits = now <= can && later <= nextPeriod && optionalFits;
        String text = Units.of(now, n.unit()) + " · " + (now <= can ? "fits · " + (can - now) + " to spare" : (now - can) + " short");
        if (!optionalFits) {
            text += " · " + optional + " of it optional, " + canOptional + " remaining for optional work";
        }
        if (later > 0) {
            text += " · " + later + " after the reset" + (later <= nextPeriod ? "" : ", more than a period gives");
        }
        return new Total(now, can, fits, later, optional, fits ? times(can, now, optional, canOptional) : 0, text);
    }

    /** How many times a plan costing this fits (its optional part also within what optional work may spend). */
    private static long times(long can, long cost, long optional, long canOptional) {
        if (cost <= 0) {
            return Long.MAX_VALUE;
        }
        long times = can / cost;
        return optional > 0 ? Math.min(times, canOptional / optional) : times;
    }

    /** The plan's one job, if it has only one and it's for now (it then reads as that job). */
    private Item one() {
        return items.size() == 1 && !items.get(0).afterTheReset() ? items.get(0) : null;
    }

    /** On this allowance from the start (the deprecated plan(resource)). */
    Plan on(String resource) {
        steward.allowance(resource);
        this.resource = resource;
        steward.recheckIfOld(resource);
        return this;
    }

    private String resource() {
        if (resource == null) {
            throw new IllegalStateException("The plan has no jobs: add one before reading it");
        }
        return resource;
    }

    private long cost(Action action, long units, String settings) {
        if (resource == null) {
            resource = action.resource();
            steward.recheckIfOld(resource);
        }
        if (!action.resource().equals(resource)) {
            throw new IllegalArgumentException(action.name() + " is on " + action.resource() + ", not " + resource);
        }
        return steward.planned(action, units, settings);
    }
}
