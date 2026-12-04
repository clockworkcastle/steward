package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.sqlite.SQLiteDataSource;

/** Spending a small allowance on what matters: priorities, affordability, the API's own numbers, warnings. */
class PrioritiesTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");

    /** 1,000 calls a day, 50 kept spare, optional work stops below 30%; says its numbers in X-RateLimit headers. */
    static final Allowance TRAINS = new Allowance() {
        public String resource() { return "trains-api"; }
        public String label() { return "Example Trains API"; }
        public long limit() { return 1000; }
        public Period period() { return Period.DAY; }
        public long reserve() { return 50; }
        public Headers headers() { return Headers.X_RATELIMIT; }
    };

    /** 500 credits a month; says what's left and what each call cost in its own headers. */
    static final Allowance CREDITS = new Allowance() {
        public String resource() { return "credits-api"; }
        public String label() { return "Example Credits API"; }
        public String unit() { return "credits"; }
        public long limit() { return 500; }
        public Period period() { return Period.MONTH; }
        public Headers headers() { return Headers.left("x-requests-remaining").withCost("x-requests-last"); }
    };

    @TempDir
    Path tmp;
    AllowanceRepository saved;

    @BeforeEach
    void open() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        saved = new AllowanceRepository(JdbcClient.create(ds));
        saved.createTable();
    }

    Steward at(Instant when) {
        return new Steward(List.of(TRAINS, CREDITS), saved, Clock.fixed(when, ZoneOffset.UTC));
    }

    static Map<String, String> headers(String... nameValue) {
        Map<String, String> h = new HashMap<>();
        for (int i = 0; i < nameValue.length; i += 2) {
            h.put(nameValue[i], nameValue[i + 1]);
        }
        return h;
    }

    @Test
    void runningLowOptionalWorkStopsFirstThenNormalAtTheReserve() {
        Steward s = at(TEN_AM);
        s.said("trains-api", 320L, null, null);
        assertThat(s.available("trains-api", Priority.OPTIONAL)).isEqualTo(20);   // stops below 300 (30%)
        assertThat(s.available("trains-api", Priority.NORMAL)).isEqualTo(270);      // stops at the 50 spare
        assertThat(s.available("trains-api", Priority.ESSENTIAL)).isEqualTo(320);   // may spend it all
        assertThatThrownBy(() -> s.check("trains-api", 21, Priority.OPTIONAL))
                .hasMessage("21 calls needed, 20 left for optional work (it stops below 30%) until it resets");
        s.said("trains-api", 30L, null, null);
        assertThatThrownBy(() -> s.check("trains-api", 1, Priority.NORMAL)).hasMessageContaining("(50 kept spare)");
        s.check("trains-api", 30, Priority.ESSENTIAL);
    }

    @Test
    void workRunsAtThePriorityItsGiven() {
        Steward s = at(TEN_AM);
        s.said("trains-api", 320L, null, null);
        assertThat(Steward.priority()).isEqualTo(Priority.NORMAL);
        assertThatThrownBy(() -> Steward.at(Priority.OPTIONAL, () -> s.spend("trains-api", 25, () -> "cached")))
                .isInstanceOf(IllegalStateException.class);
        assertThat(Steward.at(Priority.ESSENTIAL, () -> s.spend("trains-api", 25, () -> "now"))).isEqualTo("now");
    }

    @Test
    void aCacheRefreshIsAffordableWithPlentyAndAGoodIdeaJustBeforeTheReset() {
        Steward s = at(TEN_AM);
        s.said("trains-api", 900L, null, null);
        Steward.Affordable now = s.affordable("trains-api", 20, Priority.OPTIONAL);
        assertThat(now.yes()).isTrue();
        assertThat(now.useItOrLoseIt()).isFalse();                                   // 14 hours to go
        Steward late = at(Instant.parse("2026-12-04T22:30:00Z"));                    // 1.5 hours to the reset, 900 unused
        assertThat(late.affordable("trains-api", 20, Priority.OPTIONAL).useItOrLoseIt()).isTrue();
        s.said("trains-api", 310L, null, null);
        assertThat(s.affordable("trains-api", 20, Priority.OPTIONAL).yes()).isFalse();   // low: serve what's saved
    }

    @Test
    void theApisAnswerSaysWhatsLeftAndWhatTheCallReallyCost() {
        Steward s = at(TEN_AM);
        s.answered("credits-api", headers("x-requests-remaining", "480", "x-requests-last", "3")::get, 1);
        Steward.Now n = s.now("credits-api");
        assertThat(n.left()).isEqualTo(480);
        assertThat(n.spent()).isEqualTo(3);                                          // its real cost, not the declared 1
        assertThat(n.fromApi()).isTrue();
        s.answered("trains-api", headers("X-RateLimit-Remaining", "700", "X-RateLimit-Limit", "1000",
                "X-RateLimit-Reset", String.valueOf(Instant.parse("2026-12-05T00:00:00Z").getEpochSecond()))::get, 1);
        s.answered("trains-api", headers("X-RateLimit-Remaining", "697")::get, 1);   // no cost header: 700 less 697
        assertThat(s.now("trains-api").spent()).isEqualTo(4);                        // 1 (declared, first) + 3
        assertThat(s.now("trains-api").resetsAt()).isEqualTo(Instant.parse("2026-12-05T00:00:00Z"));
    }

    @Test
    void whatTheApiSaysIsCertainWhatsInferredIsOnlyPossible() {
        Steward s = at(TEN_AM);
        s.answered("trains-api", headers("X-RateLimit-Remaining", "500", "X-RateLimit-Limit", "500")::get, 1);
        assertThat(s.now("trains-api").warnings()).containsExactly(
                new Steward.Warning("The API says its limit is 500; declared 1000.", true));
        for (int i = 0; i < 4; i++) {                                                // each call costs 2, declared 1
            s.answered("trains-api", headers("X-RateLimit-Remaining", String.valueOf(498 - 2 * i))::get, 1);
        }
        assertThat(s.now("trains-api").warnings()).extracting(Steward.Warning::certain).containsExactly(true, false);
        assertThat(s.now("trains-api").warnings().get(1).text()).startsWith("Possibly calls cost about 2 calls");
    }

    @Test
    void anotherProgramOnTheKeyIsNoticed() {
        Steward s = at(TEN_AM);
        s.answered("credits-api", headers("x-requests-remaining", "400", "x-requests-last", "1")::get, 1);
        for (int i = 1; i <= 3; i++) {                                               // each call: 1, but the count falls 11
            s.answered("credits-api", headers("x-requests-remaining", String.valueOf(400 - 11 * i), "x-requests-last", "1")::get, 1);
        }
        assertThat(s.now("credits-api").warnings()).extracting(Steward.Warning::text)
                .containsExactly("Possibly something else is using this key: the API's count fell 30 more than our calls lately.");
    }

    @Test
    void wrongHeaderNamesAreNoticed() {
        Steward s = at(TEN_AM);
        for (int i = 0; i < 20; i++) {
            s.answered("trains-api", headers("X-Rate-Remaining", "900")::get, 1);   // not the names declared
        }
        assertThat(s.now("trains-api").warnings()).extracting(Steward.Warning::text)
                .containsExactly("No usage headers read in the last 20 answers: possibly the wrong header names.");
        assertThat(s.now("trains-api").spent()).isEqualTo(20);                       // the declared cost, counted
    }

    @Test
    void aSingleJumpAsksWhetherAnotherAppUsesTheKey() {
        Steward s = at(TEN_AM);
        s.said("trains-api", 600L, null, null);                                       // the API's last answer: 600
        s.answered("trains-api", headers("X-RateLimit-Remaining", "499")::get, 1);     // 1 call since, and it says 499

        assertThat(s.now("trains-api").warnings()).extracting(Steward.Warning::text).contains(
                "The API's count fell 100 more than our 1 call since its last answer: is another app using this key?");
        assertThat(s.now("trains-api").spent()).isEqualTo(1);                          // the call cost 1: the rest wasn't ours
        assertThat(s.now("trains-api").left()).isEqualTo(499);
    }
}
