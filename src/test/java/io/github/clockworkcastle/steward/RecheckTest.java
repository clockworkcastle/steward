package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

/** The API's own number re-checked when it's old, just before a decision: never while answers keep it fresh. */
class RecheckTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");

    /** 1,000 calls a day, 50 kept spare, X-RateLimit headers, and a usage check that counts how often it's asked. */
    static final class Scores implements StewardAllowance {
        final AtomicInteger asked = new AtomicInteger();
        final long checkCosts;
        volatile long says = 450;
        volatile boolean fails;

        Scores(long checkCosts) {
            this.checkCosts = checkCosts;
        }

        public String resource() { return "scores-api"; }
        public String label() { return "Football Scores API"; }
        public long limit() { return 1000; }
        public Period period() { return Period.DAY; }
        public long reserve() { return 50; }
        public Headers headers() { return Headers.X_RATELIMIT; }
        public long usageCost() { return checkCosts; }
        public Count usage() {
            asked.incrementAndGet();
            if (fails) {
                throw new IllegalStateException("usage endpoint down");
            }
            return new Count(says, 1000L, null);
        }
    }

    final RateLimitsTest.Moving clock = new RateLimitsTest.Moving(TEN_AM);

    Steward steward(Scores scores) {
        Steward steward = new Steward(List.of(scores), new MemoryAllowanceStore(), clock);
        steward.said("scores-api", 600L, null, null);                                   // the API last said at 10:00
        return steward;
    }

    private void minutesOn(long minutes) {
        clock.now = clock.now.plus(Duration.ofMinutes(minutes));
    }

    @Test
    void anotherAppUsedSomeAndTheNextDecisionSeesIt() {
        Scores scores = new Scores(0);
        Steward steward = steward(scores);

        minutesOn(20);                                                                   // quiet: nothing asked
        assertThat(scores.asked).hasValue(0);
        steward.check("scores-api", 1);
        assertThat(scores.asked).hasValue(1);
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(450);                     // decided on the API's 450

        minutesOn(1);
        steward.check("scores-api", 1);
        assertThat(scores.asked).hasValue(1);                                            // fresh: not asked again
    }

    @Test
    void answersWithHeadersKeepItFresh() {
        Scores scores = new Scores(0);
        Steward steward = steward(scores);
        for (int i = 1; i <= 15; i++) {                                                  // a call every 2 minutes
            minutesOn(2);
            steward.check("scores-api", 1);
            steward.answered("scores-api", Map.of("X-RateLimit-Remaining", String.valueOf(600 - i))::get, 1);
        }
        assertThat(scores.asked).hasValue(0);
    }

    @Test
    void aCheckThatFailsLeavesStewardsOwnCountAndWarns() {
        Scores scores = new Scores(0);
        scores.fails = true;
        Steward steward = steward(scores);

        minutesOn(20);
        steward.check("scores-api", 1);                                                  // decided all the same
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(600);
        assertThat(steward.balance("scores-api").warnings()).extracting(Steward.Warning::text).contains(
                "Couldn't read the API's count: its usage check failed, so this is Steward's own count.");

        minutesOn(5);
        steward.check("scores-api", 1);
        assertThat(scores.asked).hasValue(1);                                            // at most once per 15 minutes
    }

    @Test
    void aCheckThatCostsIsCountedEachTime() {
        Scores scores = new Scores(1);
        Steward steward = steward(scores);
        for (int i = 0; i < 3; i++) {
            minutesOn(16);
            steward.check("scores-api", 1);
        }
        assertThat(scores.asked).hasValue(3);
        assertThat(steward.balance("scores-api").spent()).isEqualTo(3);
    }

    @Test
    void everyDecisionReChecksButPlainReadsNeverCallTheApi() {
        Scores scores = new Scores(0);
        Steward steward = steward(scores);
        minutesOn(20);

        steward.balance("scores-api");                                                      // reads: no call
        steward.all();
        steward.available("scores-api", Priority.NORMAL);
        assertThat(scores.asked).hasValue(0);

        steward.affordable("scores-api", 10, Priority.OPTIONAL);                         // a decision: asked
        assertThat(scores.asked).hasValue(1);
        minutesOn(20);
        steward.plan().add(ActionInfo.of("scores-api", "fixtures", Cost.each(1)));         // planning work on it: asked
        assertThat(scores.asked).hasValue(2);
    }

    @Test
    void aStartUpCheckThatFailsWarnsLikeAnyOther() {
        Scores scores = new Scores(0);
        scores.fails = true;
        Steward steward = new Steward(List.of(scores), new MemoryAllowanceStore(), clock);

        steward.catchUp();                                                               // at start-up: not thrown

        assertThat(steward.balance("scores-api").warnings()).extracting(Steward.Warning::text).contains(
                "Couldn't read the API's count: its usage check failed, so this is Steward's own count.");
    }
}
