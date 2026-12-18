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
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.sqlite.SQLiteDataSource;

/** Named actions with costs, "up to" ranges, costs learnt from real runs, and plans. */
class ActionsTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");


    static final ActionInfo REFRESH = ActionInfo.of("scores-api", "fixtures", Cost.each(1));
    static final ActionInfo BACKFILL = ActionInfo.of("scores-api", "last season", Cost.each(1)).ranged();
    static final ActionInfo FEED = ActionInfo.of("scores-api", "live match", Cost.each(3)).stepByStep();

    @TempDir
    Path tmp;
    JdbcAllowanceStore saved;
    Steward steward;

    @BeforeEach
    void open() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        saved = new JdbcAllowanceStore(ds);
        saved.createTable();
        steward = new Steward(List.of(Fixtures.QUIET_SCORES), saved, Clock.fixed(TEN_AM, ZoneOffset.UTC));
    }

    @Test
    void anActionsCostIsItsUnitsAdded() {
        steward.spent("scores-api", 48);                                                   // 902 to spend
        assertThat(steward.plan().add(new Job(REFRESH, 6, null)).estimate().text()).startsWith("6 calls · 902 remaining");
        assertThat(steward.plan().add(new Job(BACKFILL, 75, null)).estimate().text()).startsWith("up to 75 calls · 902 remaining");
        assertThat(steward.plan().add(new Job(REFRESH, 6, null)).estimate().howMany()).isEqualTo(150);
        assertThat(steward.plan().add(new Job(BACKFILL, 75, null)).estimate().howMany()).isEqualTo(12);
        assertThat(Cost.each(1).plus(2).total(5)).isEqualTo(7);
        assertThat(Cost.fixed(3).total(40)).isEqualTo(3);
    }

    @Test
    void aBatchThatMightNotFitIsRefusedBeforeAnyCall() {
        steward.spent("scores-api", 890);                                                  // 60 to spend
        AtomicBoolean ran = new AtomicBoolean();

        assertThat(steward.plan().add(new Job(BACKFILL, 75, null)).estimate().text()).startsWith("up to 75 calls needed, 60 remaining until it resets");
        assertThatThrownBy(() -> steward.run(new Job(BACKFILL, 75, null), () -> ran.getAndSet(true)))
                .isInstanceOf(Steward.Refused.class)
                .hasMessage("75 calls needed, 60 remaining (50 kept spare) until it resets");
        assertThat(ran).isFalse();
    }

    @Test
    void aStepByStepActionStopsWhenTheAllowanceRunsLow() {
        steward.spent("scores-api", 947);                                                  // 3 to spend

        Steward.Ran<Object> ran = steward.run(new Job(FEED, 10, "every 2 min"), () -> {
            for (int call = 0; call < 10; call++) {
                steward.spend("scores-api").cost(1).run(() -> "ok");
            }
            return null;
        });

        assertThat(ran.finished()).isFalse();
        assertThat(ran.spent()).isEqualTo(3);
        assertThat(ran.stopped()).isEqualTo("Stopped: 1 call needed, 0 remaining (50 kept spare) until it resets");
        assertThat(steward.likely(FEED, 10, "every 2 min")).isEqualTo(30);                // a stopped run isn't learnt from
    }

    @Test
    void whatRunsReallyCostIsLearntPerSetting() {
        for (long cost : new long[] {78, 84, 81}) {
            Steward.Ran<String> ran = steward.run(new Job(FEED, 30, "every 2 min"), () -> {
                steward.spent("scores-api", cost);
                return "done";
            });
            assertThat(ran.finished()).isTrue();
            assertThat(ran.result()).isEqualTo("done");
            assertThat(ran.spent()).isEqualTo(cost);
        }

        assertThat(steward.likely(FEED, 30, "every 2 min")).isEqualTo(81);
        assertThat(steward.plan().add(new Job(FEED, 30, "every 2 min")).estimate().text()).startsWith("about 81 calls · 707 remaining");
        assertThat(steward.plan().add(new Job(FEED, 30, "every 2 min")).estimate().howMany()).isEqualTo(8);
        assertThat(steward.balance("scores-api").warnings()).isEmpty();                     // 81 isn't far from 90
        assertThat(steward.likely(FEED, 30, "every 5 min")).isEqualTo(90);               // not learnt yet: as declared
        assertThat(steward.plan().add(new Job(FEED, 30, "every 5 min")).estimate().text()).startsWith("90 calls · 707 remaining");
    }

    @Test
    void aLearntCostFarFromTheDeclaredOneWarns() {
        for (long cost : new long[] {84, 78, 81}) {                                     // declared: 45 x 3 = 135
            steward.run(new Job(FEED, 45, "every 2 min"), () -> {
                steward.spent("scores-api", cost);
                return null;
            });
        }
        assertThat(steward.balance("scores-api").warnings()).extracting(Steward.Warning::text)
                .containsExactly("Possibly \"live match\" costs about 81 calls under \"every 2 min\", not 135 as estimated.");
    }

    @Test
    void guardedCallsInsideARunCountTowardsIt() {
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1));
        MockRestServiceServer resource = MockRestServiceServer.bindTo(builder).build();
        RestClient scores = builder.build();
        resource.expect(ExpectedCount.times(2), requestTo("http://scores/fixtures")).andRespond(withSuccess());

        Steward.Ran<Object> ran = steward.run(new Job(REFRESH, 2, null), () -> {
            scores.get().uri("http://scores/fixtures").retrieve().toBodilessEntity();
            scores.get().uri("http://scores/fixtures").retrieve().toBodilessEntity();
            return null;
        });

        assertThat(ran.spent()).isEqualTo(2);
        assertThat(steward.balance("scores-api").spent()).isEqualTo(2);
        resource.verify();
    }

    @Test
    void aPlanAddsUpAgainstWhatsLeft() {
        steward.spent("scores-api", 48);                                                   // 902 to spend
        for (long cost : new long[] {78, 82, 80}) {                                        // feeds cost about 80 lately
            saved.recordRun("scores-api", "live match", "every 2 min", cost, TEN_AM);
        }

        Estimate day = steward.plan()
                .add(new Job(REFRESH, 6, null)).add(new Job(REFRESH, 3, null))
                .add(new Job(FEED, 30, "every 2 min")).add(new Job(FEED, 30, "every 2 min")).add(new Job(FEED, 30, "every 2 min"))
                .estimate();
        assertThat(day.text()).isEqualTo("249 calls · fits · 653 to spare");
        assertThat(day.affordable()).isTrue();

        Estimate tooMuch = steward.plan().add(new Job(BACKFILL, 950, null)).afterTheReset(new Job(BACKFILL, 120, null)).estimate();
        assertThat(tooMuch.text()).isEqualTo("950 calls · 48 short · 120 after the reset");
        assertThat(tooMuch.affordable()).isFalse();
        ActionInfo optional = ActionInfo.of("scores-api", "prefetch", Cost.each(1)).at(Priority.OPTIONAL);
        Estimate withOptional = steward.plan().add(new Job(REFRESH, 6, null)).add(new Job(optional, 700, null)).estimate();   // optional: 652 at most
        assertThat(withOptional.text()).isEqualTo("706 calls · fits · 196 to spare · 700 of it optional, 652 remaining for optional work");
        assertThat(withOptional.affordable()).isFalse();
        assertThatThrownBy(() -> steward.plan().add(new Job(ActionInfo.of("other-api", "x", Cost.fixed(1)), 1, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inMemoryRunsAreLearntToo() {
        Steward inMemory = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore(), Clock.fixed(TEN_AM, ZoneOffset.UTC));
        for (long cost : new long[] {10, 12, 14}) {
            inMemory.run(new Job(FEED, 5, null), () -> {
                inMemory.spent("scores-api", cost);
                return null;
            });
        }
        assertThat(inMemory.likely(FEED, 5, null)).isEqualTo(12);
    }

    @Test
    void theMostARunHasCostIsKeptBesideTheLikelyCost() {
        ActionInfo match = ActionInfo.of("scores-api", "live match", Cost.each(2)).stepByStep();   // 2 per refresh
        for (long cost : new long[] {129, 141, 126}) {
            steward.run(new Job(match, 60, "refresh 120 s"), () -> {
                steward.spent("scores-api", cost);
                return null;
            });
        }
        assertThat(steward.likely(match, 60, "refresh 120 s")).isEqualTo(132);
        assertThat(steward.most(match, 60, "refresh 120 s")).isEqualTo(141);
        assertThat(steward.most(match, 60, "refresh 60 s")).isEqualTo(120);           // not learnt: as declared
    }
}
