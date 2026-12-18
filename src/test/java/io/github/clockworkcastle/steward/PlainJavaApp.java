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

    /** Spends 3 of the day's 1,000 calls, then starts again over the same database: what's left each time. */
    public static long[] run(String databaseFile) {
        SQLiteDataSource data = new SQLiteDataSource();
        data.setUrl("jdbc:sqlite:" + Path.of(databaseFile));
        StewardAllowance scores = new StewardAllowance() {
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
        return new long[] { before, restarted.balance("scores-api").remaining() };
    }

    /** Without Spring, what a page asks (web-api's StewardActions): the line for 12 squads of the day's 1,000 calls. */
    public static String confirm() {
        StewardAllowance scores = new StewardAllowance() {
            public String resource() { return "scores-api"; }
            public long limit() { return 1000; }
            public Period period() { return Period.DAY; }
        };
        Steward steward = new Steward(List.of(scores), new MemoryAllowanceStore());
        StewardActions actions = StewardActions.ofDeclared(steward, List.of(ActionInfo.of("scores-api", "squads", Cost.each(1))), List.of());
        return actions.confirmation("squads", 12, null).choices().get(0).text();
    }
}
