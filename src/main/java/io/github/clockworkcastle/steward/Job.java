package io.github.clockworkcastle.steward;

/**
 * An action and how many times: the action is what one costs, the job is how many. Made by {@code action.times(count)}
 * or {@code action.every(frequency).over(span)}, then added to a plan or run.
 * <pre>
 * steward.plan().add(FIXTURES.times(5)).estimate();                                         // "5 calls · 902 remaining"
 * steward.plan().add(LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2))).estimate();   // 60 of them
 * </pre>
 *
 * @param count how many this time
 * @param key   what its actual cost is learnt under: "every 120 s" for repeated work, else empty
 */
public record Job(ActionInfo action, long count, String key) implements Work {

    public Job {
        if (action == null) {
            throw new IllegalArgumentException("A job needs an action");
        }
        if (count < 0) {
            throw new IllegalArgumentException(action.name() + ": the count can't be negative (" + count + ")");
        }
        key = key == null ? "" : key;
    }

    @Override
    public Job job() {
        return this;
    }
}
