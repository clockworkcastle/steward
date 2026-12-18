package io.github.clockworkcastle.steward;

import java.util.Objects;

/**
 * An action and how many times: the action is what one costs, the job is how many. Made by {@code action.times(count)}
 * or {@code action.every(frequency).over(span)}, then added to a plan or run.
 * <pre>
 * steward.plan().add(FIXTURES.times(5)).estimate();                                         // "5 calls · 902 remaining"
 * steward.plan().add(LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2))).estimate();   // 60 of them
 * </pre>
 *
 * Its {@code action()} is what one costs, {@code count()} how many this time, and {@code key()} what its actual cost is
 * learnt under ("every 120 s" for repeated work, else empty).
 */
public final class Job implements Work {

    private final ActionInfo action;
    private final long count;
    private final String key;

    Job(ActionInfo action, long count, String key) {
        if (action == null) {
            throw new IllegalArgumentException("A job needs an action");
        }
        if (count < 0) {
            throw new IllegalArgumentException(action.name() + ": the count can't be negative (" + count + ")");
        }
        this.action = action;
        this.count = count;
        this.key = key == null ? "" : key;
    }

    /** What one costs. */
    public ActionInfo action() { return action; }

    /** How many this time. */
    public long count() { return count; }

    /** What its actual cost is learnt under ("every 120 s"), else empty. */
    public String key() { return key; }

    @Override
    public Job job() {
        return this;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Job j && count == j.count && action.equals(j.action) && key.equals(j.key);
    }

    @Override
    public int hashCode() {
        return Objects.hash(action, count, key);
    }

    @Override
    public String toString() {
        return "Job[" + action.name() + " × " + count + (key.isEmpty() ? "" : ", " + key) + "]";
    }
}
