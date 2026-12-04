package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.sqlite.SQLiteDataSource;

/** Named actions with costs, "up to" ranges, costs learnt from real runs, and plans. */
class ActionsTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");

    /** 1,000 calls a day, 50 kept spare; says nothing in its answers. */
    static final Allowance TRAINS = new Allowance() {
        public String resource() { return "trains-api"; }
        public String label() { return "Example Trains API"; }
        public long limit() { return 1000; }
        public Period period() { return Period.DAY; }
        public long reserve() { return 50; }
    };

    static final Action REFRESH = Action.of("trains-api", "route", Cost.each(1));
    static final Action BACKFILL = Action.of("trains-api", "timetables", Cost.each(1)).ranged();
    static final Action FEED = Action.of("trains-api", "live board", Cost.each(3)).stepByStep();

    @TempDir
    Path tmp;
    AllowanceRepository saved;
    Steward steward;

    @BeforeEach
    void open() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        saved = new AllowanceRepository(JdbcClient.create(ds));
        saved.createTable();
        steward = new Steward(List.of(TRAINS), saved, Clock.fixed(TEN_AM, ZoneOffset.UTC));
    }

    @Test
    void anActionsCostIsItsUnitsAdded() {
        steward.spent("trains-api", 48);                                                   // 902 to spend
        assertThat(steward.estimate(REFRESH, 6, null).text()).isEqualTo("6 calls · 902 left");
        assertThat(steward.estimate(BACKFILL, 75, null).text()).isEqualTo("up to 75 calls · 902 left");
        assertThat(steward.room(REFRESH, 6, null).text()).isEqualTo("150 more (6 calls each, 902 left)");
        assertThat(steward.room(BACKFILL, 75, null).text()).isEqualTo("at least 12 more (75 calls each, 902 left)");
        assertThat(Cost.each(1).plus(2).total(5)).isEqualTo(7);
        assertThat(Cost.fixed(3).total(40)).isEqualTo(3);
    }

    @Test
    void aBatchThatMightNotFitIsRefusedBeforeAnyCall() {
        steward.spent("trains-api", 890);                                                  // 60 to spend
        AtomicBoolean ran = new AtomicBoolean();

        assertThat(steward.estimate(BACKFILL, 75, null).text()).isEqualTo("up to 75 calls needed, 60 left until it resets");
        assertThatThrownBy(() -> steward.run(BACKFILL, 75, null, () -> ran.getAndSet(true)))
                .isInstanceOf(Steward.Refused.class)
                .hasMessage("75 calls needed, 60 left (50 kept spare) until it resets");
        assertThat(ran).isFalse();
    }

    @Test
    void aStepByStepActionStopsWhenTheAllowanceRunsLow() {
        steward.spent("trains-api", 947);                                                  // 3 to spend

        Steward.Ran<Object> ran = steward.run(FEED, 10, "every 2 min", () -> {
            for (int call = 0; call < 10; call++) {
                steward.spend("trains-api", 1, () -> "ok");
            }
            return null;
        });

        assertThat(ran.finished()).isFalse();
        assertThat(ran.spent()).isEqualTo(3);
        assertThat(ran.stopped()).isEqualTo("Stopped: 1 calls needed, 0 left (50 kept spare) until it resets");
        assertThat(steward.likely(FEED, 10, "every 2 min")).isEqualTo(30);                // a stopped run isn't learnt from
    }

    @Test
    void whatRunsReallyCostIsLearntPerSetting() {
        for (long cost : new long[] {78, 84, 81}) {
            Steward.Ran<String> ran = steward.run(FEED, 30, "every 2 min", () -> {
                steward.spent("trains-api", cost);
                return "done";
            });
            assertThat(ran.finished()).isTrue();
            assertThat(ran.result()).isEqualTo("done");
            assertThat(ran.spent()).isEqualTo(cost);
        }

        assertThat(steward.likely(FEED, 30, "every 2 min")).isEqualTo(81);
        assertThat(steward.estimate(FEED, 30, "every 2 min").text()).isEqualTo("about 81 calls · 707 left");
        assertThat(steward.room(FEED, 30, "every 2 min").text()).isEqualTo("about 8 more (81 calls each, 707 left)");
        assertThat(steward.room(FEED, 30, "every 2 min").times()).isEqualTo(8);
        assertThat(steward.now("trains-api").warnings()).isEmpty();                     // 81 isn't far from 90
        assertThat(steward.likely(FEED, 30, "every 5 min")).isEqualTo(90);               // not learnt yet: as declared
        assertThat(steward.estimate(FEED, 30, "every 5 min").text()).isEqualTo("90 calls · 707 left");
    }

    @Test
    void aLearntCostFarFromTheDeclaredOneWarns() {
        for (long cost : new long[] {84, 78, 81}) {                                     // declared: 45 x 3 = 135
            steward.run(FEED, 45, "every 2 min", () -> {
                steward.spent("trains-api", cost);
                return null;
            });
        }
        assertThat(steward.now("trains-api").warnings()).extracting(Steward.Warning::text)
                .containsExactly("Possibly \"live board\" costs about 81 calls under \"every 2 min\", not 135 as declared.");
    }

    @Test
    void guardedCallsInsideARunCountTowardsIt() {
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new AllowanceInterceptor(steward, "trains-api", 1));
        MockRestServiceServer resource = MockRestServiceServer.bindTo(builder).build();
        RestClient trains = builder.build();
        resource.expect(ExpectedCount.times(2), requestTo("http://trains/departures")).andRespond(withSuccess());

        Steward.Ran<Object> ran = steward.run(REFRESH, 2, null, () -> {
            trains.get().uri("http://trains/departures").retrieve().toBodilessEntity();
            trains.get().uri("http://trains/departures").retrieve().toBodilessEntity();
            return null;
        });

        assertThat(ran.spent()).isEqualTo(2);
        assertThat(steward.now("trains-api").spent()).isEqualTo(2);
        resource.verify();
    }

    @Test
    void aPlanAddsUpAgainstWhatsLeft() {
        steward.spent("trains-api", 48);                                                   // 902 to spend
        for (long cost : new long[] {78, 82, 80}) {                                        // feeds cost about 80 lately
            saved.recordRun("trains-api", "live board", "every 2 min", cost, TEN_AM);
        }

        Plan.Total day = steward.plan("trains-api")
                .add(REFRESH, 6).add(REFRESH, 3)
                .add(FEED, 30, "every 2 min").add(FEED, 30, "every 2 min").add(FEED, 30, "every 2 min")
                .total();
        assertThat(day.text()).isEqualTo("249 calls · fits · 653 to spare");
        assertThat(day.fits()).isTrue();

        Plan.Total tooMuch = steward.plan("trains-api").add(BACKFILL, 950).afterTheReset(BACKFILL, 120, null).total();
        assertThat(tooMuch.text()).isEqualTo("950 calls · 48 short · 120 after the reset");
        assertThat(tooMuch.fits()).isFalse();
        Action optional = Action.of("trains-api", "prefetch", Cost.each(1)).at(Priority.OPTIONAL);
        Plan.Total withOptional = steward.plan("trains-api").add(REFRESH, 6).add(optional, 700).total();   // optional: 652 at most
        assertThat(withOptional.text()).isEqualTo("706 calls · fits · 196 to spare · 700 of it optional, 652 left for optional work");
        assertThat(withOptional.fits()).isFalse();
        assertThatThrownBy(() -> steward.plan("trains-api").add(Action.of("other-api", "x", Cost.fixed(1)), 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inMemoryRunsAreLearntToo() {
        Steward inMemory = new Steward(List.of(TRAINS), new MemoryAllowanceStore(), Clock.fixed(TEN_AM, ZoneOffset.UTC));
        for (long cost : new long[] {10, 12, 14}) {
            inMemory.run(FEED, 5, null, () -> {
                inMemory.spent("trains-api", cost);
                return null;
            });
        }
        assertThat(inMemory.likely(FEED, 5, null)).isEqualTo(12);
    }

    @Test
    void theMostARunHasCostIsKeptBesideTheLikelyCost() {
        Action match = Action.of("trains-api", "live match", Cost.each(2)).stepByStep();   // 2 per refresh
        for (long cost : new long[] {129, 141, 126}) {
            steward.run(match, 60, "refresh 120 s", () -> {
                steward.spent("trains-api", cost);
                return null;
            });
        }
        assertThat(steward.likely(match, 60, "refresh 120 s")).isEqualTo(132);
        assertThat(steward.most(match, 60, "refresh 120 s")).isEqualTo(141);
        assertThat(steward.most(match, 60, "refresh 60 s")).isEqualTo(120);           // not learnt: as declared
    }
}
