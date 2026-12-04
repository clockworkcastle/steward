package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Kept in memory: no database, and after a restart it catches up from the API's own count before background work. */
class MemoryStoreTest {

    static final String UNSURE = "Not checked since the restart: background work waits until the API says its count.";

    /** 500 credits a month; says nothing in its answers, but has a usage endpoint (here: 400 left). */
    static final Allowance WITH_USAGE_CHECK = new Allowance() {
        public String api() { return "usage-api"; }
        public String label() { return "Example Usage API"; }
        public String unit() { return "credits"; }
        public long limit() { return 500; }
        public Period period() { return Period.MONTH; }
        public Count usage() { return new Count(400L, 500L, null); }
    };

    Steward started(Clock clock) {
        return new Steward(List.of(PrioritiesTest.WEATHER, WITH_USAGE_CHECK), new MemoryAllowanceStore(), clock);
    }

    @Test
    void afterARestartBackgroundWorkWaitsForTheApisCount() {
        Steward steward = started(Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC));

        assertThat(steward.available("weather-api", Priority.BACKGROUND)).isZero();
        assertThat(steward.available("weather-api", Priority.NORMAL)).isEqualTo(950);       // the rest goes on as before
        assertThat(steward.now("weather-api").warnings()).extracting(Steward.Warning::text).containsExactly(UNSURE);
        assertThatThrownBy(() -> steward.check("weather-api", 1, Priority.BACKGROUND))
                .hasMessage("1 calls needed, 0 left for background work (it waits for the API's count after a restart) until it resets");

        steward.answered("weather-api", Map.of("X-RateLimit-Remaining", "700")::get, 1);     // the first answer says it
        assertThat(steward.now("weather-api").left()).isEqualTo(700);
        assertThat(steward.available("weather-api", Priority.BACKGROUND)).isEqualTo(400);  // 700 less the 30% floor
        assertThat(steward.now("weather-api").warnings()).isEmpty();
    }

    @Test
    void anApiWithAUsageEndpointCatchesUpAtTheStart() {
        Steward steward = started(Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC));

        steward.catchUp();                                                                  // as at start-up

        assertThat(steward.now("usage-api").left()).isEqualTo(400);
        assertThat(steward.available("usage-api", Priority.BACKGROUND)).isEqualTo(250);    // 400 less 150 (30% of 500)
        assertThat(steward.available("weather-api", Priority.BACKGROUND)).isZero();        // no usage check: still waits
    }

    @Test
    void aNewPeriodIsKnownToBeUnspent() {
        RateLimitsTest.Moving clock = new RateLimitsTest.Moving(Instant.parse("2026-12-04T23:59:00Z"));
        Steward steward = started(clock);
        assertThat(steward.available("weather-api", Priority.BACKGROUND)).isZero();

        clock.now = Instant.parse("2026-12-05T00:01:00Z");                                  // past midnight: a new day
        assertThat(steward.available("weather-api", Priority.BACKGROUND)).isEqualTo(700);
    }

    @Test
    void inTheDatabaseItIsKnownAfterARestart() throws Exception {
        java.nio.file.Path db = java.nio.file.Files.createTempFile("steward", ".db");
        try {
            org.sqlite.SQLiteDataSource ds = new org.sqlite.SQLiteDataSource();
            ds.setUrl("jdbc:sqlite:" + db);
            AllowanceRepository saved = new AllowanceRepository(org.springframework.jdbc.core.simple.JdbcClient.create(ds));
            saved.createTable();
            Clock tenAm = Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC);
            new Steward(List.of(PrioritiesTest.WEATHER), saved, tenAm).spent("weather-api", 100);

            Steward restarted = new Steward(List.of(PrioritiesTest.WEATHER), saved, tenAm);
            assertThat(restarted.now("weather-api").spent()).isEqualTo(100);
            assertThat(restarted.available("weather-api", Priority.BACKGROUND)).isEqualTo(600);
            assertThat(restarted.now("weather-api").warnings()).isEmpty();
        } finally {
            java.nio.file.Files.deleteIfExists(db);
        }
    }
}
