package io.github.clockworkcastle.steward;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

/**
 * Each API's allowance as last known, and what actions' runs cost, in the app's database over plain JDBC, so any Java
 * app can keep them: steward_allowance and steward_run (Steward's own tables: steward/schema.sql). Plain SQL, no
 * upserts: any database. A connection per call, held only for its statements.
 * <pre>
 * Steward steward = new Steward(List.of(new ScoresAllowance()), new JdbcAllowanceStore(dataSource));
 * </pre>
 */
public class JdbcAllowanceStore implements AllowanceStore {

    /** Runs older than this are dropped as new ones come (the average uses the last 10). */
    private static final Duration RUNS_KEPT_FOR = Duration.ofDays(90);

    private final DataSource data;

    public JdbcAllowanceStore(DataSource data) {
        this.data = data;
    }

    /** Makes Steward's tables if they aren't there (safe to run again): each statement of steward/schema.sql. */
    public void createTable() {
        String sql;
        try (InputStream in = JdbcAllowanceStore.class.getResourceAsStream("/steward/schema.sql")) {
            if (in == null) {
                throw new IllegalStateException("steward/schema.sql is missing from the jar");
            }
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("--[^\\n]*", "");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        for (String statement : sql.split(";")) {
            if (!statement.isBlank()) {
                update(statement.trim());
            }
        }
    }

    @Override
    public Optional<Row> read(String api) {
        return query("SELECT call_limit, remaining, resets_at, checked_at, spent FROM steward_allowance WHERE api = ?",
                rs -> new Row(whole(rs.getObject(1)), whole(rs.getObject(2)), time(rs.getString(3)), time(rs.getString(4)), rs.getLong(5)),
                api).stream().findFirst();
    }

    @Override
    public void write(String api, Row r) {
        int changed = update("UPDATE steward_allowance SET call_limit = ?, remaining = ?, resets_at = ?, checked_at = ?, spent = ? WHERE api = ?",
                r.limit(), r.remaining(), text(r.resetsAt()), text(r.checkedAt()), r.spent(), api);
        if (changed == 0) {
            update("INSERT INTO steward_allowance (api, call_limit, remaining, resets_at, checked_at, spent) VALUES (?, ?, ?, ?, ?, ?)",
                    api, r.limit(), r.remaining(), text(r.resetsAt()), text(r.checkedAt()), r.spent());
        }
    }

    @Override
    public void recordRun(String api, String action, String settings, long cost, Instant at) {
        update("INSERT INTO steward_run (api, action, settings, cost, ran_at) VALUES (?, ?, ?, ?, ?)", api, action, settings, cost, text(at));
        update("DELETE FROM steward_run WHERE api = ? AND action = ? AND settings = ? AND ran_at < ?",
                api, action, settings, text(at.minus(RUNS_KEPT_FOR)));
    }

    @Override
    public List<Long> recentRuns(String api, String action, String settings, int count) {
        return query("SELECT cost FROM steward_run WHERE api = ? AND action = ? AND settings = ? ORDER BY ran_at DESC LIMIT ?",
                rs -> rs.getLong(1), api, action, settings, count);
    }

    @Override
    public Optional<FetchRow> readFetch(String api, String call) {
        return query("SELECT fetched_at, pages FROM steward_fetch WHERE api = ? AND request = ?",
                rs -> new FetchRow(time(rs.getString(1)), rs.getInt(2)), api, call).stream().filter(r -> r.fetchedAt() != null).findFirst();
    }

    @Override
    public void writeFetch(String api, String call, FetchRow r) {
        int changed = update("UPDATE steward_fetch SET fetched_at = ?, pages = ? WHERE api = ? AND request = ?", text(r.fetchedAt()), r.pages(), api, call);
        if (changed == 0) {
            update("INSERT INTO steward_fetch (api, request, fetched_at, pages) VALUES (?, ?, ?, ?)", api, call, text(r.fetchedAt()), r.pages());
        }
    }

    @Override
    public void evictFetch(String api, String call) {
        update("DELETE FROM steward_fetch WHERE api = ? AND request = ?", api, call);
    }

    @Override
    public Optional<ShareRow> readShare(String api, String who) {
        return query("SELECT spent, resets_at FROM steward_share WHERE api = ? AND who = ?",
                rs -> new ShareRow(rs.getLong(1), time(rs.getString(2))), api, who).stream().findFirst();
    }

    @Override
    public void writeShare(String api, String who, ShareRow r) {
        int changed = update("UPDATE steward_share SET spent = ?, resets_at = ? WHERE api = ? AND who = ?", r.spent(), text(r.resetsAt()), api, who);
        if (changed == 0) {
            update("INSERT INTO steward_share (api, who, spent, resets_at) VALUES (?, ?, ?, ?)", api, who, r.spent(), text(r.resetsAt()));
        }
    }

    @Override
    public void recordPeriod(String api, PeriodRow p) {
        update("INSERT INTO steward_period (api, starts_at, spent, refused, ran_out_at) VALUES (?, ?, ?, ?, ?)",
                api, text(p.starts()), p.spent(), p.refused(), text(p.ranOutAt()));
        update("DELETE FROM steward_period WHERE api = ? AND starts_at NOT IN "
                + "(SELECT starts_at FROM steward_period WHERE api = ? ORDER BY starts_at DESC LIMIT " + History.KEPT + ")", api, api);
    }

    @Override
    public List<PeriodRow> recentPeriods(String api, int count) {
        return query("SELECT starts_at, spent, refused, ran_out_at FROM steward_period WHERE api = ? ORDER BY starts_at DESC LIMIT ?",
                rs -> new PeriodRow(time(rs.getString(1)), rs.getLong(2), rs.getLong(3), time(rs.getString(4))), api, count);
    }

    private interface Mapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private <T> List<T> query(String sql, Mapper<T> mapper, Object... params) {
        try (Connection c = data.getConnection(); PreparedStatement s = prepare(c, sql, params); ResultSet rs = s.executeQuery()) {
            List<T> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(mapper.map(rs));
            }
            return rows;
        } catch (SQLException e) {
            throw new IllegalStateException("Steward couldn't read its tables", e);
        }
    }

    private int update(String sql, Object... params) {
        try (Connection c = data.getConnection(); PreparedStatement s = prepare(c, sql, params)) {
            return s.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Steward couldn't write its tables", e);
        }
    }

    private static PreparedStatement prepare(Connection c, String sql, Object... params) throws SQLException {
        PreparedStatement s = c.prepareStatement(sql);
        for (int i = 0; i < params.length; i++) {
            s.setObject(i + 1, params[i]);
        }
        return s;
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
