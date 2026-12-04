package io.github.clockworkcastle.steward;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Each API's allowance as last known, in steward_allowance (Steward's own table: steward/schema.sql). */
public class AllowanceRepository {

    /** One API's row: null where nothing's known yet. */
    public record Row(Long limit, Long left, Instant resetsAt, Instant checkedAt, long spent) {
    }

    private final JdbcClient db;

    public AllowanceRepository(JdbcClient db) {
        this.db = db;
    }

    /** Makes Steward's table if it isn't there (safe to run again). */
    public void createTable() {
        try (InputStream in = AllowanceRepository.class.getResourceAsStream("/steward/schema.sql")) {
            if (in == null) {
                throw new IllegalStateException("steward/schema.sql is missing from the jar");
            }
            db.sql(new String(in.readAllBytes(), StandardCharsets.UTF_8)).update();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public Optional<Row> read(String api) {
        return db.sql("SELECT call_limit, remaining, resets_at, checked_at, spent FROM steward_allowance WHERE api = ?")
                .param(api)
                .query((rs, i) -> new Row(whole(rs.getObject(1)), whole(rs.getObject(2)), time(rs.getString(3)),
                        time(rs.getString(4)), rs.getLong(5)))
                .optional();
    }

    public void write(String api, Row r) {
        db.sql("INSERT INTO steward_allowance (api, call_limit, remaining, resets_at, checked_at, spent) VALUES (?, ?, ?, ?, ?, ?) "
                        + "ON CONFLICT(api) DO UPDATE SET call_limit = excluded.call_limit, remaining = excluded.remaining, "
                        + "resets_at = excluded.resets_at, checked_at = excluded.checked_at, spent = excluded.spent")
                .params(api, r.limit(), r.left(), text(r.resetsAt()), text(r.checkedAt()), r.spent()).update();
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
