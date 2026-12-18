package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** An API with a speed limit too: calls past the pace wait for a free slot, or are refused if that's too long. */
class PaceTest {

    static StewardAllowance paced(Pace pace) {
        return new StewardAllowance() {
            public String resource() { return "scores-api"; }
            public String label() { return "Football Scores API"; }
            public long limit() { return 1000; }
            public Period period() { return Period.DAY; }
            public Pace pace() { return pace; }
        };
    }

    @Test
    void aCallPastThePaceWaitsForTheNextSlot() {
        RateLimitsTest.Moving clock = new RateLimitsTest.Moving(Instant.parse("2026-12-04T10:00:00Z"));
        Steward steward = new Steward(List.of(paced(Pace.perMinute(2))), new MemoryAllowanceStore(), clock);
        List<Duration> waited = new ArrayList<>();
        steward.waitWith(d -> { waited.add(d); clock.now = clock.now.plus(d); });     // waiting moves the clock

        steward.spend("scores-api").cost(1).run(() -> "10:00");
        clock.now = clock.now.plusSeconds(20);
        steward.spend("scores-api").cost(1).run(() -> "10:20");
        steward.spend("scores-api").cost(1).run(() -> "the third");                              // 2 a minute: waits for 10:01

        assertThat(waited).containsExactly(Duration.ofSeconds(40));
        assertThat(clock.now).isEqualTo(Instant.parse("2026-12-04T10:01:00Z"));
        assertThat(steward.balance("scores-api").spent()).isEqualTo(3);
    }

    @Test
    void aCallThatWouldWaitTooLongIsRefused() {
        RateLimitsTest.Moving clock = new RateLimitsTest.Moving(Instant.parse("2026-12-04T10:00:00Z"));
        Steward steward = new Steward(List.of(paced(Pace.perMinute(1).waitingAtMost(Duration.ofSeconds(10)))),
                new MemoryAllowanceStore(), clock);
        steward.waitWith(d -> { throw new AssertionError("shouldn't wait"); });

        steward.spend("scores-api").cost(1).run(() -> "first");
        clock.now = clock.now.plusSeconds(15);
        assertThatThrownBy(() -> steward.spend("scores-api").cost(1).run(() -> "second"))
                .isInstanceOf(Steward.Refused.class)
                .hasMessage("Too fast: 1 call a minute, the next can go in 45 s");
        assertThat(steward.balance("scores-api").spent()).isEqualTo(1);                    // the refused one spent nothing
    }

    @Test
    void noPaceNoWaiting() {
        Steward steward = new Steward(List.of(paced(Pace.NONE)), new MemoryAllowanceStore());
        steward.waitWith(d -> { throw new AssertionError("shouldn't wait"); });
        for (int i = 0; i < 50; i++) {
            steward.spend("scores-api").cost(1).run(() -> "ok");
        }
        assertThat(steward.balance("scores-api").spent()).isEqualTo(50);
    }
}
