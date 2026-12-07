package io.github.clockworkcastle.steward;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Each API's allowance as last known, and what actions' runs cost, in the app's database: steward_allowance and
 * steward_run (Steward's own tables: steward/schema.sql).
 *
 * @deprecated since 0.2.0, for removal in 1.0: use {@link JdbcAllowanceStore}, which needs no Spring
 *             ({@code new JdbcAllowanceStore(dataSource)}).
 */
@Deprecated(since = "0.2.0", forRemoval = true)
public class AllowanceRepository implements AllowanceStore {

    private final JdbcClient db;

    public AllowanceRepository(JdbcClient db) {
        this.db = db;
    }

    /** Runs older than this are dropped as new ones come (the average uses the last 10). */
    private static final Duration RUNS_KEPT_FOR = Duration.ofDays(90);

    /** Makes Steward's tables if they aren't there (safe to run again): each statement of steward/schema.sql. */
    public void createTable() {
        try (InputStream in = AllowanceRepository.class.getResourceAsStream("/steward/schema.sql")) {
            if (in == null) {
                throw new IllegalStateException("steward/schema.sql is missing from the jar");
            }
            String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("--[^\\n]*", "");
            for (String statement : sql.split(";")) {
                if (!statement.isBlank()) {
                    db.sql(statement.trim()).update();
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public Optional<Row> read(String api) {
        return db.sql("SELECT call_limit, remaining, resets_at, checked_at, spent FROM steward_allowance WHERE api = ?")
                .param(api)
                .query((rs, i) -> new Row(whole(rs.getObject(1)), whole(rs.getObject(2)), time(rs.getString(3)),
                        time(rs.getString(4)), rs.getLong(5)))
                .optional();
    }

    @Override
    public void write(String api, Row r) {                       // plain SQL (no upsert): any database
        int changed = db.sql("UPDATE steward_allowance SET call_limit = ?, remaining = ?, resets_at = ?, checked_at = ?, spent = ? "
                        + "WHERE api = ?")
                .params(r.limit(), r.remaining(), text(r.resetsAt()), text(r.checkedAt()), r.spent(), api).update();
        if (changed == 0) {
            db.sql("INSERT INTO steward_allowance (api, call_limit, remaining, resets_at, checked_at, spent) VALUES (?, ?, ?, ?, ?, ?)")
                    .params(api, r.limit(), r.remaining(), text(r.resetsAt()), text(r.checkedAt()), r.spent()).update();
        }
    }

    @Override
    public void recordRun(String api, String action, String settings, long cost, Instant at) {
        db.sql("INSERT INTO steward_run (api, action, settings, cost, ran_at) VALUES (?, ?, ?, ?, ?)")
                .params(api, action, settings, cost, text(at)).update();
        db.sql("DELETE FROM steward_run WHERE api = ? AND action = ? AND settings = ? AND ran_at < ?")
                .params(api, action, settings, text(at.minus(RUNS_KEPT_FOR))).update();
    }

    @Override
    public List<Long> recentRuns(String api, String action, String settings, int count) {
        return db.sql("SELECT cost FROM steward_run WHERE api = ? AND action = ? AND settings = ? ORDER BY ran_at DESC LIMIT ?")
                .params(api, action, settings, count)
                .query((rs, i) -> rs.getLong(1)).list();
    }

    private static String text(Instant t) {
        return t == null ? null : t.toString();
    }

    private static Long whole(Object o) {
        return o instanceof Number n ? n.longValue() : null;
    }

    private static Instant time(String v) {
        try {
            return v == null || v.isBlank() ? null : Instant.parse(v);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
