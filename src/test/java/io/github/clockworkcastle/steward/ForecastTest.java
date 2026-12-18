package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Runs out early (0.6): at the rate spent so far, when the allowance would run out, as a warning. */
class ForecastTest {

    final RateLimitsTest.Moving clock = new RateLimitsTest.Moving(Instant.parse("2026-11-11T00:00:00Z"));   // 10 days of 30 gone

    Steward steward(StewardAllowance.Period period) {
        return new Steward(List.of(LevelsTest.allowance("scores-api", 1000, period, "calls")), new MemoryAllowanceStore(), clock);
    }

    static List<String> warnings(Steward s) {
        return s.balance("scores-api").warnings().stream().map(Steward.Warning::text).toList();
    }

    @Test
    void headingForEmpty() {
        Steward s = steward(StewardAllowance.Period.MONTH);
        s.spend("scores-api").cost(600).run(() -> "ok");
        Forecast f = s.forecast("scores-api");
        assertThat(f.runsOutAt()).isEqualTo(Instant.parse("2026-11-17T16:00:00Z"));
        assertThat(f.projected()).isEqualTo(1800);
        assertThat(warnings(s)).contains("At this rate it runs out around 17 Nov, 13 days before it resets.");
        assertThat(s.balance("scores-api").warnings()).filteredOn(w -> w.text().startsWith("At this rate"))
                .allMatch(w -> !w.certain());
    }

    @Test
    void lasting() {
        Steward s = steward(StewardAllowance.Period.MONTH);
        s.spend("scores-api").cost(200).run(() -> "ok");
        assertThat(s.forecast("scores-api").runsOutAt()).isNull();
        assertThat(s.forecast("scores-api").projected()).isEqualTo(600);
        assertThat(warnings(s)).noneMatch(w -> w.startsWith("At this rate"));
    }

    @Test
    void tooEarlyToTell() {
        clock.now = Instant.parse("2026-11-02T00:00:00Z");            // a day of 30
        Steward s = steward(StewardAllowance.Period.MONTH);
        s.spend("scores-api").cost(600).run(() -> "ok");
        assertThat(s.forecast("scores-api").runsOutAt()).isNull();
    }

    @Test
    void aDailyAllowanceSaysTheTime() {
        clock.now = Instant.parse("2026-11-11T10:00:00Z");
        Steward s = steward(StewardAllowance.Period.DAY);
        s.spend("scores-api").cost(600).run(() -> "ok");
        assertThat(warnings(s)).contains("At this rate it runs out around 16:40, 7 hours before it resets.");
    }
}
