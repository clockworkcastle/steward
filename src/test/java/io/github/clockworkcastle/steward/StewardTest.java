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
class StewardTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");

    /** The Example Trains API: 1,000 calls a day, 50 kept spare. */
    static final Allowance TRAINS = new Allowance() {
        public String resource() { return "trains-api"; }
        public String label() { return "Example Trains API"; }
        public long limit() { return 1000; }
        public Period period() { return Period.DAY; }
        public long reserve() { return 50; }
    };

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
        return new Steward(List.of(TRAINS, CREDITS), saved, Clock.fixed(when, ZoneOffset.UTC));
    }

    @Test
    void aDailyAllowanceShowsWhatsLeftToSpend() {
        Steward.Now n = at(TEN_AM).now("trains-api");
        assertThat(n.limit()).isEqualTo(1000);
        assertThat(n.available()).isEqualTo(950);                                    // 50 kept spare
        assertThat(n.resetsAt()).isEqualTo(Instant.parse("2026-12-05T00:00:00Z"));   // midnight UTC
        assertThat(at(TEN_AM).now("credit-api").resetsAt()).isEqualTo(Instant.parse("2027-01-01T00:00:00Z"));
    }

    @Test
    void aCallThatWouldOverspendIsRefusedBeforeItsMade() {
        Steward s = at(TEN_AM);
        s.said("credit-api", 3L, null, null);
        AtomicInteger calls = new AtomicInteger();
        assertThatThrownBy(() -> s.spend("credit-api", 5, calls::incrementAndGet)).isInstanceOf(IllegalStateException.class)
                .hasMessage("5 credits needed, 3 left until it resets");
        assertThat(calls).hasValue(0);                                               // never asked
        assertThat(s.spend("credit-api", 3, calls::incrementAndGet)).isEqualTo(1);
        assertThat(s.now("credit-api").left()).isZero();
    }

    @Test
    void theReserveIsKeptSpare() {
        Steward s = at(TEN_AM);
        s.said("trains-api", 60L, null, null);
        assertThatThrownBy(() -> s.check("trains-api", 11)).hasMessageContaining("10 left (50 kept spare)");
        s.check("trains-api", 10);
    }

    @Test
    void theApisOwnCountWins() {
        Steward s = at(TEN_AM);
        s.spent("credit-api", 20);
        assertThat(s.now("credit-api").left()).isEqualTo(480);                       // ours: 500 less 20
        s.said("credit-api", 470L, null, null);                                     // the API says less
        assertThat(s.now("credit-api").left()).isEqualTo(470);
        s.spent("credit-api", 5);
        assertThat(s.now("credit-api").left()).isEqualTo(465);
        assertThat(s.now("credit-api").checkedAt()).isEqualTo(TEN_AM);
    }

    @Test
    void anAnswerThatSaysNothingWipesNothing() {
        Steward s = at(TEN_AM);
        s.said("trains-api", 700L, 1000L, null);
        s.said("trains-api", null, null, null);
        assertThat(s.now("trains-api").left()).isEqualTo(700);
    }

    @Test
    void itSurvivesARestartAndStartsAgainEachPeriod() {
        at(TEN_AM).spent("trains-api", 900);
        assertThat(at(TEN_AM.plusSeconds(60)).now("trains-api").spent()).isEqualTo(900);   // a new Steward: kept
        Steward tomorrow = at(Instant.parse("2026-12-05T00:00:01Z"));
        assertThat(tomorrow.now("trains-api").spent()).isZero();
        assertThat(tomorrow.now("trains-api").left()).isEqualTo(1000);
    }

    @Test
    void costLinesAndUsageForAnswers() {
        Steward s = at(TEN_AM);
        s.said("trains-api", 538L, null, null);
        assertThat(s.estimate("trains-api", 12).text()).isEqualTo("12 calls · 488 left");
        assertThat(s.estimate("trains-api", 600).fits()).isFalse();
        s.spent("trains-api", 2);
        assertThat(s.usage("trains-api", 2)).isEqualTo(new Steward.Usage(2, 536, Instant.parse("2026-12-05T00:00:00Z")));
    }

    @Test
    void anApiWithNoAllowanceIsAnError() {
        assertThatThrownBy(() -> at(TEN_AM).now("unknown")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void mistakesInTheAllowancesAreCaughtAtTheStart() {
        assertThatThrownBy(() -> new Steward(List.of(TRAINS, TRAINS), saved))
                .hasMessage("Two allowances are named trains-api");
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
