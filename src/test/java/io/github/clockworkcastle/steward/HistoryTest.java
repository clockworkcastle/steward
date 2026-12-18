package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** Keeps running out (0.6): each period recorded as it ends, and the warning with how much would cover it. */
class HistoryTest {

    final RateLimitsTest.Moving clock = new RateLimitsTest.Moving(Instant.parse("2026-11-01T09:00:00Z"));

    Steward steward(AllowanceStore store) {
        return new Steward(List.of(LevelsTest.allowance("scores-api", 1000, StewardAllowance.Period.DAY, "calls")), store, clock);
    }

    /** Seven days: on {@code ranOut} of them, all 1,000 spent by morning and 350 more asked for at 18:10; else 500. */
    void week(Steward s, int ranOut) {
        for (int day = 0; day < 7; day++) {
            clock.now = Instant.parse("2026-11-01T09:00:00Z").plus(Duration.ofDays(day));
            if (day < ranOut) {
                s.spend("scores-api").cost(1000).run(() -> "ok");
                clock.now = clock.now.plus(Duration.ofMinutes(9 * 60 + 10));
                try {
                    s.spend("scores-api").cost(350).run(() -> "ok");
                } catch (Steward.Refused expected) {
                    // ran out
                }
            } else {
                s.spend("scores-api").cost(500).run(() -> "ok");
            }
        }
        clock.now = Instant.parse("2026-11-08T09:00:00Z");            // the 7th day ends
    }

    static List<String> warnings(Steward s) {
        return s.balance("scores-api").warnings().stream().map(Steward.Warning::text).toList();
    }

    @Test
    void fourOfSevenDays() {
        Steward s = steward(new MemoryAllowanceStore());
        week(s, 4);
        assertThat(warnings(s)).contains("Ran out on 4 of the last 7 days (around 18:10): about 1,400 calls a day would cover what was asked for.");
    }

    @Test
    void twoOfSevenIsNoPattern() {
        Steward s = steward(new MemoryAllowanceStore());
        week(s, 2);
        assertThat(warnings(s)).noneMatch(w -> w.startsWith("Ran out"));
    }

    @Test
    void keptAcrossARestart(@TempDir Path tmp) {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        JdbcAllowanceStore store = new JdbcAllowanceStore(ds);
        store.createTable();
        week(steward(store), 3);
        assertThat(warnings(steward(store))).anyMatch(w -> w.startsWith("Ran out on 3 of the last 7 days"));
    }
}
