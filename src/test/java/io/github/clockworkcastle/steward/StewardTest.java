package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.sqlite.SQLiteDataSource;


/** Steward keeps an app within each API's allowance (the api-allowance spec). */
@SuppressWarnings("removal")   // AllowanceRepository, deprecated: these tests keep it working until 1.0
class StewardTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");


    /** 500 credits a month, none spare. */
    static final Allowance CREDITS = new Allowance() {
        public String resource() { return "credit-api"; }
        public String label() { return "Example Credits API"; }
        public String unit() { return "credits"; }
        public long limit() { return 500; }
        public Period period() { return Period.MONTH; }
    };

    @TempDir
    Path tmp;
    AllowanceRepository saved;

    /** A plain SQLite database with Steward's table, made from its own schema: nothing of Quartermaster's. */
    @BeforeEach
    void open() throws Exception {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        JdbcClient db = JdbcClient.create(ds);
        saved = new AllowanceRepository(db);
        saved.createTable();
        saved.createTable();                                                         // safe to run again
    }

    Steward at(Instant when) {
        return new Steward(List.of(Fixtures.QUIET_SCORES, CREDITS), saved, Clock.fixed(when, ZoneOffset.UTC));
    }

    @Test
    void aDailyAllowanceShowsWhatsLeftToSpend() {
        Steward.Balance n = at(TEN_AM).balance("scores-api");
        assertThat(n.limit()).isEqualTo(1000);
        assertThat(n.available()).isEqualTo(950);                                    // 50 kept spare
        assertThat(n.resetsAt()).isEqualTo(Instant.parse("2026-12-05T00:00:00Z"));   // midnight UTC
        assertThat(at(TEN_AM).balance("credit-api").resetsAt()).isEqualTo(Instant.parse("2027-01-01T00:00:00Z"));
    }

    @Test
    void aCallThatWouldOverspendIsRefusedBeforeItsMade() {
        Steward s = at(TEN_AM);
        s.said("credit-api", 3L, null, null);
        AtomicInteger calls = new AtomicInteger();
        assertThatThrownBy(() -> s.spend("credit-api", 5, calls::incrementAndGet)).isInstanceOf(IllegalStateException.class)
                .hasMessage("5 credits needed, 3 remaining until it resets");
        assertThat(calls).hasValue(0);                                               // never asked
        assertThat(s.spend("credit-api", 3, calls::incrementAndGet)).isEqualTo(1);
        assertThat(s.balance("credit-api").remaining()).isZero();
    }

    @Test
    void theReserveIsKeptSpare() {
        Steward s = at(TEN_AM);
        s.said("scores-api", 60L, null, null);
        assertThatThrownBy(() -> s.check("scores-api", 11)).hasMessageContaining("10 remaining (50 kept spare)");
        s.check("scores-api", 10);
    }

    @Test
    void theApisOwnCountWins() {
        Steward s = at(TEN_AM);
        s.spent("credit-api", 20);
        assertThat(s.balance("credit-api").remaining()).isEqualTo(480);                       // ours: 500 less 20
        s.said("credit-api", 470L, null, null);                                     // the API says less
        assertThat(s.balance("credit-api").remaining()).isEqualTo(470);
        s.spent("credit-api", 5);
        assertThat(s.balance("credit-api").remaining()).isEqualTo(465);
        assertThat(s.balance("credit-api").checkedAt()).isEqualTo(TEN_AM);
    }

    @Test
    void anAnswerThatSaysNothingWipesNothing() {
        Steward s = at(TEN_AM);
        s.said("scores-api", 700L, 1000L, null);
        s.said("scores-api", null, null, null);
        assertThat(s.balance("scores-api").remaining()).isEqualTo(700);
    }

    @Test
    void itSurvivesARestartAndStartsAgainEachPeriod() {
        at(TEN_AM).spent("scores-api", 900);
        assertThat(at(TEN_AM.plusSeconds(60)).balance("scores-api").spent()).isEqualTo(900);   // a new Steward: kept
        Steward tomorrow = at(Instant.parse("2026-12-05T00:00:01Z"));
        assertThat(tomorrow.balance("scores-api").spent()).isZero();
        assertThat(tomorrow.balance("scores-api").remaining()).isEqualTo(1000);
    }

    @Test
    void costLinesAndUsageForAnswers() {
        Steward s = at(TEN_AM);
        s.said("scores-api", 538L, null, null);
        assertThat(s.estimate("scores-api", 12).text()).isEqualTo("12 calls · 488 remaining");
        assertThat(s.estimate("scores-api", 600).fits()).isFalse();
        s.spent("scores-api", 2);
        assertThat(s.usage("scores-api", 2)).isEqualTo(new Steward.Usage(2, 536, Instant.parse("2026-12-05T00:00:00Z")));
    }

    @Test
    void anApiWithNoAllowanceIsAnError() {
        assertThatThrownBy(() -> at(TEN_AM).balance("unknown")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void mistakesInTheAllowancesAreCaughtAtTheStart() {
        assertThatThrownBy(() -> new Steward(List.of(Fixtures.QUIET_SCORES, Fixtures.QUIET_SCORES), saved))
                .hasMessage("Two allowances are named scores-api");
        Allowance tooHigh = new Allowance() {
            public String resource() { return "floor-api"; }
            public String label() { return "Floor"; }
            public long limit() { return 10; }
            public Period period() { return Period.DAY; }
            public double optionalFloor() { return 30; }
        };
        assertThatThrownBy(() -> new Steward(List.of(tooHigh), saved))
                .hasMessage("floor-api's optionalFloor is a share, from 0 to 1 (0.3 is 30%), not 30.0");
    }
}
