package io.github.clockworkcastle.steward;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.sqlite.SQLiteDataSource;

/**
 * An app with no Spring at all, as a Dropwizard or plain Java app would use Steward: run by NoSpringTest in a class
 * loader that holds only Steward, this class and SQLite's driver. Uses nothing but the JDK, Steward and JDBC.
 */
public final class PlainJavaApp {

    private PlainJavaApp() {
    }

    /**
     * Spends 3 of the day's 1,000 calls, then starts again over the same database: what's left each time. Then a call
     * defined by hand, read twice (fetched once), and a plan of its calls for two leagues (one due).
     */
    public static long[] run(String databaseFile) {
        SQLiteDataSource data = new SQLiteDataSource();
        data.setUrl("jdbc:sqlite:" + Path.of(databaseFile));
        Allowance scores = new Allowance() {
            public String resource() { return "scores-api"; }
            public long limit() { return 1000; }
            public Period period() { return Period.DAY; }
        };
        Clock tenAm = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);

        JdbcAllowanceStore store = new JdbcAllowanceStore(data);
        store.createTable();
        Steward steward = new Steward(List.of(scores), store, tenAm);
        for (int i = 0; i < 3; i++) {
            steward.call("scores-api").run(() -> "GET /fixtures/PL");
        }
        long before = steward.balance("scores-api").remaining();

        Steward restarted = new Steward(List.of(scores), new JdbcAllowanceStore(data), tenAm);   // the app starts again
        long afterRestart = restarted.balance("scores-api").remaining();

        java.util.Map<String, String> kept = new java.util.HashMap<>();
        int[] sent = {0};
        var fixtures = restarted.call("scores-api", "fixtures")
                .fetch((String league) -> { sent[0]++; return "fixtures of " + league; })
                .staleAfter(java.time.Duration.ofHours(6))
                .saveWith(kept::put)
                .forEach(() -> List.of("PL", "ELC"));
        fixtures.read("PL", () -> kept.get("PL"));
        fixtures.read("PL", () -> kept.get("PL"));
        long due = restarted.plan().add(fixtures.calls()).due().size();
        return new long[] { before, afterRestart, sent[0], due };
    }
}
