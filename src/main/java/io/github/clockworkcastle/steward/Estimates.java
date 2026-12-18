package io.github.clockworkcastle.steward;

import java.time.Clock;
import java.time.Duration;

/**
 * Steward's read-only answers before work: whether it fits and its cost line, how many more runs fit, whether optional
 * work is worth doing now. Each is worked out under Steward's lock from what it knows now; none spends anything.
 */
final class Estimates {

    /** Whether work costing this fits now at its priority, what can be spent, and its line (the core of an Estimate). */
    record Fit(boolean fits, long cost, long remaining, String text) {
    }


    private final Steward steward;
    private final Learnt learnt;
    private final Clock clock;

    Estimates(Steward steward, Learnt learnt, Clock clock) {
        this.steward = steward;
        this.learnt = learnt;
        this.clock = clock;
    }

    Fit estimate(ActionInfo action, long units, String settings) {
        synchronized (steward) {
            Steward.Balance n = steward.balance(action.resource());
            long can = steward.available(action.resource(), action.priority());
            long cost = steward.planned(action, units, settings);
            String amount = amount(action, units, settings);
            boolean fits = cost <= can;
            return new Fit(fits, cost, can, line(amount, fits, can));
        }
    }

    /** What work costs, as an estimate words it: "6 calls", "up to 75 calls", "about 132 calls" (learnt). */
    String amount(ActionInfo action, long units, String settings) {
        synchronized (steward) {
            String unit = steward.balance(action.resource()).unit();
            long cost = steward.planned(action, units, settings);
            return (learnt.learnt(action, settings) ? "about " : action.upTo() ? "up to " : "") + Units.of(cost, unit);
        }
    }

    /** How many more runs of this action fit in what's available now at its priority (Long.MAX_VALUE: it costs nothing). */
    long howMany(ActionInfo action, long units, String settings) {
        synchronized (steward) {
            long can = steward.available(action.resource(), action.priority());
            long each = steward.planned(action, units, settings);
            return each <= 0 ? Long.MAX_VALUE : can / each;
        }
    }

    Fit estimate(String resource, long cost) {
        synchronized (steward) {
            Steward.Balance n = steward.balance(resource);
            long can = steward.available(resource, Steward.priority());
            boolean fits = cost <= can;
            return new Fit(fits, cost, can, line(Units.of(cost, n.unit()), fits, can));
        }
    }

    /** Lots unused (half or more) and the reset within a tenth of the period: spend it or lose it. */
    boolean useItOrLoseIt(String resource) {
        synchronized (steward) {
            Steward.Balance n = steward.balance(resource);
            StewardAllowance a = steward.allowance(resource);
            boolean near = n.resetsAt() != null
                    && Duration.between(clock.instant(), n.resetsAt()).compareTo(a.period().length().dividedBy(10)) <= 0;
            return near && n.remaining() >= n.limit() / 2;
        }
    }

    Steward.Usage usage(String resource, long spent) {
        Steward.Balance n = steward.balance(resource);
        return new Steward.Usage(spent, n.remaining(), n.resetsAt());
    }

    /** A cost line, number first: "12 calls · 538 remaining", or "600 calls needed, 538 remaining until it resets". */
    static String line(String amount, boolean fits, long can) {
        return fits ? amount + " · " + can + " remaining" : amount + " needed, " + can + " remaining until it resets";
    }
}
