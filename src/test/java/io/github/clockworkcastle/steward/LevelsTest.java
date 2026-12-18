package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

/** The usage level (0.6): how many runs a period's allowance covers, against the app's bands. */
class LevelsTest {

    static StewardAllowance allowance(String name, long limit, StewardAllowance.Period period, String unit) {
        return new StewardAllowance() {
            public String resource() { return name; }
            public long limit() { return limit; }
            public Period period() { return period; }
            public String unit() { return unit; }
        };
    }

    final Steward steward = new Steward(List.of(allowance("odds-api", 500, StewardAllowance.Period.MONTH, "credits"),
            allowance("goal-api", 1000, StewardAllowance.Period.DAY, "calls")), new MemoryAllowanceStore());

    @Test
    void aFollowedMatchAt23CreditsOn500AMonthIsHigh() {
        Level l = steward.level("odds-api", 23, Level.Bands.of(60, 25));
        assertThat(l.kind()).isEqualTo(Level.Kind.HIGH);
        assertThat(l.howMany()).isEqualTo(21);
        assertThat(l.text()).isEqualTo("about 21 a month at 23 credits each");
    }

    @Test
    void aFollowedMatchAt96CallsOn1000ADayIsLow() {
        Level l = steward.level("goal-api", 96, Level.Bands.of(10, 5));
        assertThat(l.kind()).isEqualTo(Level.Kind.LOW);
        assertThat(l.howMany()).isEqualTo(10);
        assertThat(steward.level("goal-api", 150, Level.Bands.of(10, 5)).kind()).isEqualTo(Level.Kind.MEDIUM);
    }

    @Test
    void itSaysHowManyMoreFitInWhatsLeftNow() {
        steward.said("goal-api", 950L, 1000L, null);   // 50 spent today
        Level l = steward.level("goal-api", 180, Level.Bands.of(10, 5));
        assertThat(l.howMany()).as("a whole day's 1,000").isEqualTo(5);
        assertThat(l.left()).as("950 left: 5 more").isEqualTo(5);
        steward.said("goal-api", 300L, 1000L, null);
        assertThat(steward.level("goal-api", 180, Level.Bands.of(10, 5)).left()).as("300 left").isEqualTo(1);
        assertThat(steward.level("goal-api", 0, Level.Bands.of(10, 5)).left()).as("costs nothing").isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void aRunThatCostsNothingIsLowAndBandsAreChecked() {
        assertThat(steward.level("goal-api", 0, Level.Bands.of(10, 5)).kind()).isEqualTo(Level.Kind.NONE);
        assertThatThrownBy(() -> Level.Bands.of(5, 10)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anActionAtItsLikelyCost() {
        ActionInfo match = ActionInfo.of("goal-api", "followed match", Cost.each(4)).stepByStep();
        assertThat(steward.estimate(new Job(match, 24, null)).level(Level.Bands.of(10, 5)).each()).isEqualTo(96);
    }

    @Test
    void insideAsOnAPooledAllowanceItsThePersonsLimit() {
        Steward pooled = new Steward(List.of(PooledTest.pool(100_000)), new MemoryAllowanceStore());
        Level l = Steward.as("anna", () -> pooled.level("scores-api", 10, Level.Bands.of(10, 3)));
        assertThat(l.howMany()).isEqualTo(5);
        assertThat(l.kind()).isEqualTo(Level.Kind.MEDIUM);
        assertThat(l.text()).isEqualTo("about 5 a day at 10 calls each");
        assertThat(pooled.level("scores-api", 10, Level.Bands.of(10, 3)).howMany()).as("the pool's").isEqualTo(10_000);
    }
}
