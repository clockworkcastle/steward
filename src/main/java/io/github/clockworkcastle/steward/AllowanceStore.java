package io.github.clockworkcastle.steward;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Where Steward keeps each API's allowance: the app's database (AllowanceRepository: kept across restarts) or memory
 * (MemoryAllowanceStore: started again on a restart, then caught up from the API's own count).
 */
public interface AllowanceStore {

    /** One API's allowance as last known: null where nothing's known yet. */
    record Row(Long limit, Long left, Instant resetsAt, Instant checkedAt, long spent) {
    }

    Optional<Row> read(String resource);

    void write(String resource, Row row);

    /** Records what a run of an action cost under these settings ('' : none). */
    void recordRun(String resource, String action, String settings, long cost, Instant at);

    /** What the latest runs of an action under these settings cost, newest first: at most {@code count}. */
    List<Long> recentRuns(String resource, String action, String settings, int count);

    /** Whether what's spent survives a restart (memory: no, so Steward is careful until the API says its count). */
    default boolean keepsAcrossRestarts() {
        return true;
    }
}
