package io.github.clockworkcastle.steward;

import java.util.function.Predicate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * What reserved runs are holding (ActionInfo.reserved): each holds its likely cost while it runs; what it spends comes off
 * its hold; other work can't spend what's still held; what's left of a hold is released when its run ends. In memory
 * (a restart ends the runs anyway).
 */
final class Holds {

    /** A run's hold: on an API, this much, less what the run has spent so far. */
    private record Hold(String resource, long held, LongSupplier spent) {
        long remaining() {
            return Math.max(0, held - spent.getAsLong());
        }
    }

    private final Map<Object, Hold> holds = new ConcurrentHashMap<>();

    void hold(Object run, String resource, long held, LongSupplier spent) {
        holds.put(run, new Hold(resource, held, spent));
    }

    void release(Object run) {
        holds.remove(run);
    }

    /** What other runs on this API still hold (the run asking, and any run it's inside, don't count against it). */
    long heldByOthers(String resource, Predicate<Object> asking) {
        return holds.entrySet().stream().filter(e -> e.getValue().resource().equals(resource) && !asking.test(e.getKey()))
                .mapToLong(e -> e.getValue().remaining()).sum();
    }
}
