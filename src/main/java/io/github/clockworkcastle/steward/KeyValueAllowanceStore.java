package io.github.clockworkcastle.steward;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * AllowanceStore over an app's key-value storage: each row as one text value ("v1|…", fields split by "|", nothing as
 * an empty field). Runs keep their last 10, periods their last 31 (as the database store's readers ask for).
 */
final class KeyValueAllowanceStore implements AllowanceStore {

    private static final String V = "v1";
    private static final int RUNS_KEPT = 10;

    private final KeyValue kv;

    KeyValueAllowanceStore(KeyValue kv) {
        this.kv = kv;
    }

    @Override
    public synchronized Optional<Row> read(String resource) {
        String[] f = fields(kv.get(key(resource, "row")), 5);
        return f == null ? Optional.empty() : Optional.of(new Row(number(f[0]), number(f[1]), time(f[2]), time(f[3]), Long.parseLong(f[4])));
    }

    @Override
    public synchronized void write(String resource, Row row) {
        kv.put(key(resource, "row"), join(row.limit(), row.remaining(), row.resetsAt(), row.checkedAt(), row.spent()));
    }

    @Override
    public synchronized void recordRun(String resource, String action, String settings, long cost, Instant at) {
        String key = key(resource, "runs/" + action + "/" + settings);
        List<String> runs = new ArrayList<>(list(kv.get(key)));
        runs.add(0, String.valueOf(cost));
        kv.put(key, V + "|" + String.join(",", runs.subList(0, Math.min(RUNS_KEPT, runs.size()))));
    }

    @Override
    public synchronized List<Long> recentRuns(String resource, String action, String settings, int count) {
        return list(kv.get(key(resource, "runs/" + action + "/" + settings))).stream().limit(count).map(Long::valueOf).toList();
    }

    @Override
    public synchronized Optional<ShareRow> readShare(String resource, String who) {
        String[] f = fields(kv.get(key(resource, "share/" + who)), 2);
        return f == null ? Optional.empty() : Optional.of(new ShareRow(Long.parseLong(f[0]), time(f[1])));
    }

    @Override
    public synchronized void writeShare(String resource, String who, ShareRow row) {
        kv.put(key(resource, "share/" + who), join(row.spent(), row.resetsAt()));
    }

    @Override
    public synchronized void recordPeriod(String resource, PeriodRow row) {
        String key = key(resource, "periods");
        List<String> periods = new ArrayList<>(list(kv.get(key)));
        periods.add(0, String.join(";", text(row.starts()), String.valueOf(row.spent()), String.valueOf(row.refused()), text(row.ranOutAt())));
        kv.put(key, V + "|" + String.join(",", periods.subList(0, Math.min(History.KEPT, periods.size()))));
    }

    @Override
    public synchronized List<PeriodRow> recentPeriods(String resource, int count) {
        return list(kv.get(key(resource, "periods"))).stream().limit(count).map(p -> p.split(";", -1))
                .map(f -> new PeriodRow(time(f[0]), Long.parseLong(f[1]), Long.parseLong(f[2]), time(f[3]))).toList();
    }

    @Override
    public synchronized Optional<FetchRow> readFetch(String resource, String call) {
        String[] f = fields(kv.get(key(resource, "fetch/" + call)), 2);
        return f == null ? Optional.empty() : Optional.of(new FetchRow(time(f[0]), Integer.parseInt(f[1])));
    }

    @Override
    public synchronized void writeFetch(String resource, String call, FetchRow row) {
        kv.put(key(resource, "fetch/" + call), join(row.fetchedAt(), row.pages()));
    }

    @Override
    public synchronized void evictFetch(String resource, String call) {
        kv.remove(key(resource, "fetch/" + call));
    }

    private static String key(String resource, String what) {
        return "steward/" + resource + "/" + what;
    }

    private static String join(Object... values) {
        StringBuilder out = new StringBuilder(V);
        for (Object v : values) {
            out.append('|').append(v instanceof Instant i ? i.toString() : v == null ? "" : v.toString());
        }
        return out.toString();
    }

    /** A value's fields after its version, or null when there's none (or it's another version: started again). */
    private static String[] fields(String value, int count) {
        if (value == null || !value.startsWith(V + "|")) {
            return null;
        }
        String[] f = value.substring(V.length() + 1).split("\\|", -1);
        return f.length == count ? f : null;
    }

    private static List<String> list(String value) {
        if (value == null || !value.startsWith(V + "|") || value.length() == V.length() + 1) {
            return List.of();
        }
        return Arrays.asList(value.substring(V.length() + 1).split(","));
    }

    private static Long number(String f) {
        return f.isEmpty() ? null : Long.valueOf(f);
    }

    private static Instant time(String f) {
        return f.isEmpty() ? null : Instant.parse(f);
    }

    private static String text(Instant i) {
        return i == null ? "" : i.toString();
    }
}
