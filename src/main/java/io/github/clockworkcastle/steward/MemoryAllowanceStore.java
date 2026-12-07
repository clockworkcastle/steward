package io.github.clockworkcastle.steward;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps allowances in memory: no database needed, but a restart forgets what was spent. Steward then waits for the
 * API's own count (its next answer's headers, or its usage check) before letting optional work spend.
 */
public class MemoryAllowanceStore implements AllowanceStore {

    private static final int RUNS_KEPT = 10;

    private final Map<String, Row> rows = new ConcurrentHashMap<>();
    private final Map<String, Deque<Long>> runs = new ConcurrentHashMap<>();
    private final Map<String, ShareRow> shares = new ConcurrentHashMap<>();
    private final Map<String, Deque<PeriodRow>> periods = new ConcurrentHashMap<>();
    private final Map<String, FetchRow> fetches = new ConcurrentHashMap<>();

    @Override
    public Optional<FetchRow> readFetch(String resource, String call) {
        return Optional.ofNullable(fetches.get(resource + "\n" + call));
    }

    @Override
    public void writeFetch(String resource, String call, FetchRow row) {
        fetches.put(resource + "\n" + call, row);
    }

    @Override
    public void evictFetch(String resource, String call) {
        fetches.remove(resource + "\n" + call);
    }

    @Override
    public Optional<Row> read(String resource) {
        return Optional.ofNullable(rows.get(resource));
    }

    @Override
    public void write(String resource, Row row) {
        rows.put(resource, row);
    }

    @Override
    public void recordRun(String resource, String action, String settings, long cost, Instant at) {
        Deque<Long> latest = runs.computeIfAbsent(resource + "\n" + action + "\n" + settings, k -> new ArrayDeque<>());
        synchronized (latest) {
            latest.addFirst(cost);
            while (latest.size() > RUNS_KEPT) {
                latest.removeLast();
            }
        }
    }

    @Override
    public List<Long> recentRuns(String resource, String action, String settings, int count) {
        Deque<Long> latest = runs.get(resource + "\n" + action + "\n" + settings);
        if (latest == null) {
            return List.of();
        }
        synchronized (latest) {
            return latest.stream().limit(count).toList();
        }
    }

    @Override
    public Optional<ShareRow> readShare(String resource, String who) {
        return Optional.ofNullable(shares.get(resource + "\n" + who));
    }

    @Override
    public void writeShare(String resource, String who, ShareRow row) {
        shares.put(resource + "\n" + who, row);
    }

    @Override
    public void recordPeriod(String resource, PeriodRow row) {
        Deque<PeriodRow> latest = periods.computeIfAbsent(resource, k -> new ArrayDeque<>());
        synchronized (latest) {
            latest.addFirst(row);
            while (latest.size() > History.KEPT) {
                latest.removeLast();
            }
        }
    }

    @Override
    public List<PeriodRow> recentPeriods(String resource, int count) {
        Deque<PeriodRow> latest = periods.get(resource);
        if (latest == null) {
            return List.of();
        }
        synchronized (latest) {
            return latest.stream().limit(count).toList();
        }
    }

    @Override
    public boolean keepsAcrossRestarts() {
        return false;
    }
}
