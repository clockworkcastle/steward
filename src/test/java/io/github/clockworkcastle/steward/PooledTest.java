package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** Pooled allowances (0.5): who a call is for, a per-user limit as a ceiling, and what's available to each person. */
class PooledTest {

    /** One key for everyone: 100,000 calls a month; each person at most 50 a day. */
    static StewardAllowance pool(long limit) {
        return new StewardAllowance() {
            public String resource() { return "scores-api"; }
            public long limit() { return limit; }
            public Period period() { return Period.MONTH; }
            public Mode mode() { return Mode.POOLED; }
            public PerUser perUser() { return new PerUser(50, Period.DAY); }
        };
    }

    final RateLimitsTest.Moving clock = new RateLimitsTest.Moving(PrioritiesTest.TEN_AM);

    Steward steward(long limit, AllowanceStore store) {
        return new Steward(List.of(pool(limit)), store, clock);
    }

    static void spend(Steward s, long cost) {
        s.spend("scores-api").cost(cost).run(() -> "ok");
    }

    @Test
    void sharedWorkIsThePoolsAndAPersonsCallsAreTheirsToo() {
        Steward s = steward(100_000, new MemoryAllowanceStore());
        spend(s, 60);                                                  // a scheduled refresh: nobody's
        Steward.as("anna", () -> { spend(s, 5); return null; });
        assertThat(s.balance("scores-api").spent()).isEqualTo(65);
        assertThat(s.balance("scores-api").mode()).isEqualTo(StewardAllowance.Mode.POOLED);
        assertThat(s.share("scores-api", "anna").spent()).isEqualTo(5);
        assertThat(s.share("scores-api", "anna").remaining()).isEqualTo(45);
    }

    @Test
    void whenTheirShareRunsOutTheRefusalSaysSo() {
        Steward s = steward(100_000, new MemoryAllowanceStore());
        Steward.as("ben", () -> { spend(s, 50); return null; });
        assertThatThrownBy(() -> Steward.as("ben", () -> { spend(s, 1); return null; }))
                .isInstanceOf(Steward.Refused.class).hasMessage("Your share: 50 of 50 calls used today, resets 00:00 UTC");
        Steward.as("anna", () -> { spend(s, 1); return null; });      // others still can
        spend(s, 1);                                                    // and so can shared work
    }

    @Test
    void aLimitNeverGivesWhatThePoolHasnt() {
        Steward s = steward(100, new MemoryAllowanceStore());
        Steward.as("anna", () -> { spend(s, 40); return null; });      // 10 left of her 50
        spend(s, 54);                                                   // the pool: 6 left
        assertThat(s.share("scores-api", "anna").available()).isEqualTo(6);
        ActionInfo squads = ActionInfo.of("scores-api", "squads", Cost.each(1)).ranged();
        Estimate offer = Steward.as("anna", () -> s.plan().add(new Job(squads, 10, null)).estimate());
        assertThat(offer.choice(Estimate.Kind.WHAT_FITS).units()).isEqualTo(6);
        assertThatThrownBy(() -> Steward.as("anna", () -> { spend(s, 10); return null; }))
                .hasMessageContaining("10 calls needed, 6 remaining");      // the pool's line: it's the pool that's short
    }

    @Test
    void aNewDayStartsTheirShareAgainButNotThePool() {
        Steward s = steward(100_000, new MemoryAllowanceStore());
        Steward.as("ben", () -> { spend(s, 50); return null; });
        clock.now = clock.now.plus(Duration.ofDays(1));
        assertThat(s.share("scores-api", "ben").remaining()).isEqualTo(50);
        assertThat(s.balance("scores-api").spent()).isEqualTo(50);
    }

    @Test
    void sharesAreKeptInTheDatabase(@TempDir Path tmp) {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        JdbcAllowanceStore store = new JdbcAllowanceStore(ds);
        store.createTable();
        Steward.as("anna", () -> { spend(steward(100_000, store), 5); return null; });
        assertThat(steward(100_000, store).share("scores-api", "anna").spent()).as("after a restart").isEqualTo(5);
    }

    @Test
    void aPerUserLimitNeedsAPooledAllowance() {
        StewardAllowance individual = new StewardAllowance() {
            public String resource() { return "scores-api"; }
            public long limit() { return 1000; }
            public Period period() { return Period.DAY; }
            public PerUser perUser() { return new PerUser(50, Period.DAY); }
        };
        assertThatThrownBy(() -> new Steward(List.of(individual), new MemoryAllowanceStore()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("isn't pooled");
        assertThat(new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore()).balance("scores-api").mode())
                .as("the default").isEqualTo(StewardAllowance.Mode.INDIVIDUAL);
    }
}
