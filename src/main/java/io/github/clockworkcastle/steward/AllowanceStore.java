package io.github.clockworkcastle.steward;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Where Steward keeps each API's allowance: the app's database (JdbcAllowanceStore: kept across restarts), memory
 * (MemoryAllowanceStore: started again on a restart, then caught up from the API's own count), or a key-value store of
 * your own ({@link #of(KeyValue)}). A class of your own implementing this directly must override the fetch log's
 * methods too, or every endpoint call is always due (Steward warns).
 */
public interface AllowanceStore {

    /** One API's allowance as last known: null where nothing's known yet. */
    record Row(Long limit, Long remaining, Instant resetsAt, Instant checkedAt, long spent) {

    }

    Optional<Row> read(String resource);

    void write(String resource, Row row);

    /** Records what a run of an action cost under these settings ('' : none). */
    void recordRun(String resource, String action, String settings, long cost, Instant at);

    /** What the latest runs of an action under these settings cost, newest first: at most {@code count}. */
    List<Long> recentRuns(String resource, String action, String settings, int count);

    /** One person's spend on a pooled allowance this period (Steward.as). */
    record ShareRow(long spent, Instant resetsAt) {
    }

    /** A person's share as last saved (default: none: a store that doesn't keep shares keeps them in memory only). */
    default Optional<ShareRow> readShare(String resource, String who) {
        return Optional.empty();
    }

    /** Saves a person's share (default: not kept). */
    default void writeShare(String resource, String who, ShareRow row) {
    }

    /** A period as it ended (0.6): when it started, what was spent, what was refused, when it first ran out (null: it didn't). */
    record PeriodRow(Instant starts, long spent, long refused, Instant ranOutAt) {
    }

    /** Records a period as it ended (default: not kept). */
    default void recordPeriod(String resource, PeriodRow row) {
    }

    /** The latest periods, newest first: at most {@code count} (default: none kept). */
    default List<PeriodRow> recentPeriods(String resource, int count) {
        return List.of();
    }

    /** When an endpoint's call was last fetched and saved, and in how many pages (StewardEndpoints). */
    record FetchRow(Instant fetchedAt, int pages) {
    }

    /** When a call ("ScoresApi.fixtures(PL)") was last fetched and saved (default: not kept, so always due). */
    default Optional<FetchRow> readFetch(String resource, String call) {
        return Optional.empty();
    }

    /** Notes a call as fetched and saved (default: not kept). */
    default void writeFetch(String resource, String call, FetchRow row) {
    }

    /** Forgets a call's fetch, so it's due (default: nothing kept). */
    default void evictFetch(String resource, String call) {
    }

    /**
     * Somewhere of your own to keep Steward's numbers (Redis, a file, a cloud table): text values by key. Give it to
     * {@link AllowanceStore#of(KeyValue)} and Steward keeps everything through these three.
     */
    interface KeyValue {

        /** The value under this key (null: none). */
        String get(String key);

        /** Keeps this value under this key, replacing any. */
        void put(String key, String value);

        /** Forgets this key. */
        void remove(String key);
    }

    /**
     * A store over your own key-value storage: the count, runs, periods, shares and the fetch log, each as text under
     * a key starting {@code steward/}. Kept across restarts.
     */
    static AllowanceStore of(KeyValue values) {
        return new KeyValueAllowanceStore(values);
    }

    /** Whether what's spent survives a restart (memory: no, so Steward is careful until the API says its count). */
    default boolean keepsAcrossRestarts() {
        return true;
    }
}
