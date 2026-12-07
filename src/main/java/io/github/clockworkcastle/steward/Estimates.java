package io.github.clockworkcastle.steward;

import java.time.Clock;
import java.time.Duration;

/**
 * Steward's read-only answers before work: whether it fits and its cost line, how many more runs fit, whether optional
 * work is worth doing now. Each is worked out under Steward's lock from what it knows now; none spends anything.
 */
final class Estimates {

    private final Steward steward;
    private final Learnt learnt;
    private final Clock clock;

    Estimates(Steward steward, Learnt learnt, Clock clock) {
        this.steward = steward;
        this.learnt = learnt;
        this.clock = clock;
    }

    Steward.Estimate estimate(Action action, long units, String settings) {
        synchronized (steward) {
            Steward.Balance n = steward.balance(action.resource());
            long can = steward.available(action.resource(), action.priority());
            long cost = steward.planned(action, units, settings);
            String amount = amount(action, units, settings);
            boolean fits = cost <= can;
            return new Steward.Estimate(fits, cost, can, line(amount, fits, can));
        }
    }

    /** What work costs, as an estimate words it: "6 calls", "up to 75 calls", "about 132 calls" (learnt). */
    String amount(Action action, long units, String settings) {
        synchronized (steward) {
            String unit = steward.balance(action.resource()).unit();
            long cost = steward.planned(action, units, settings);
            return (learnt.learnt(action, settings) ? "about " : action.upTo() ? "up to " : "") + Units.of(cost, unit);
        }
    }

    Steward.Room room(Action action, long units, String settings) {
        synchronized (steward) {
            Steward.Balance n = steward.balance(action.resource());
            long can = steward.available(action.resource(), action.priority());
            long each = steward.planned(action, units, settings);
            if (each <= 0) {
                return new Steward.Room(Long.MAX_VALUE, 0, can, "costs nothing (" + Units.of(can, n.unit()) + " remaining)");
            }
            long times = can / each;
            String about = learnt.learnt(action, settings) ? "about " : action.upTo() ? "at least " : "";
            return new Steward.Room(times, each, can, about + times + " more (" + Units.of(each, n.unit()) + " each, " + can + " remaining)");
        }
    }

    Steward.Estimate estimate(String resource, long cost) {
        synchronized (steward) {
            Steward.Balance n = steward.balance(resource);
            long can = steward.available(resource, Steward.priority());
            boolean fits = cost <= can;
            return new Steward.Estimate(fits, cost, can, line(Units.of(cost, n.unit()), fits, can));
        }
    }

    Steward.Affordable affordable(String resource, long cost, Priority priority) {
        synchronized (steward) {
            Steward.Balance n = steward.balance(resource);
            long can = steward.available(resource, priority);
            Allowance a = steward.allowance(resource);
            boolean near = n.resetsAt() != null
                    && Duration.between(clock.instant(), n.resetsAt()).compareTo(a.period().length().dividedBy(10)) <= 0;
            boolean plenty = n.remaining() >= n.limit() / 2;
            if (cost > can) {
                return new Steward.Affordable(false, Units.of(cost, n.unit()) + " needed, " + can + " remaining at this priority", false);
            }
            return new Steward.Affordable(true, Units.of(cost, n.unit()) + " · " + can + " remaining", near && plenty);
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
