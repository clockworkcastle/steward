package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.endpoint.AtMost;
import io.github.clockworkcastle.steward.endpoint.Cost;

/** simpler-api: one Estimate answers "can I afford this?" for any work, from Steward or a plan. */
class EstimateTest {

    static final StewardAllowance SCORES = new StewardAllowance() {
        public String resource() { return "scores-api"; }
        public long limit() { return 1000; }
        public Period period() { return Period.DAY; }
        public long reserve() { return 50; }
    };

    @Spends("scores-api") @Cost(1)
    record Squads() implements StewardAction {}

    @Spends("scores-api") @Cost(1) @AtMost
    record Backfill() implements StewardAction {}

    @Spends("scores-api") @Cost(2)
    record LiveRefresh() implements StewardAction {}

    final Steward steward = new Steward(List.of(SCORES), new MemoryAllowanceStore());

    @Test
    void oneActionIsAffordableWithItsLineAndHowManyMoreFit() {
        steward.said("scores-api", 900L, null, null);
        Estimate e = steward.estimate(new Squads().times(12));
        assertThat(e.affordable()).isTrue();
        assertThat(e.cost()).isEqualTo(12);
        assertThat(e.remaining()).isEqualTo(850);
        assertThat(e.ask()).isFalse();
        assertThat(e.text()).isEqualTo("12 calls · 850 remaining · fits 70 times");
        assertThat(e.choice(Estimate.Kind.ALL).affordable()).isTrue();
        assertThat(e.usage().remaining()).isEqualTo(900);
        assertThat(steward.plan().add(new Squads().times(12)).estimate()).as("a plan of one reads the same").isEqualTo(e);
    }

    @Test
    void itsLikelyAndMostAreWhatRunsHaveTaught() {
        for (long cost : new long[] {2, 3, 3}) {
            steward.run(new LiveRefresh().times(1, "every 2 min"), () -> steward.spend("scores-api").cost(cost).run(() -> "ok"));
        }
        Estimate e = steward.estimate(new LiveRefresh().times(1, "every 2 min"));
        ActionInfo a = new LiveRefresh().job().action();
        assertThat(e.likely()).isEqualTo(steward.likely(a, 1, "every 2 min")).isBetween(2L, 3L);
        assertThat(e.most()).isEqualTo(steward.most(a, 1, "every 2 min")).isEqualTo(3);
    }

    @Test
    void workThatDoesntFitOffersWhatFitsOrNotNow() {
        Estimate e = steward.estimate(new Backfill().times(1000));
        assertThat(e.affordable()).isFalse();
        assertThat(e.howMany()).isZero();
        assertThat(e.upTo()).isTrue();
        assertThat(e.choices()).extracting(Estimate.Choice::kind).containsExactly(Estimate.Kind.WHAT_FITS, Estimate.Kind.NOT_NOW);
    }

    @Test
    void aCostWithNoActionAndItsLevel() {
        Estimate e = steward.estimate("scores-api", 600);
        assertThat(e.affordable()).isTrue();
        assertThat(e.level(Level.Bands.of(10, 2)).kind()).as("1 run of 600 a day of 1,000").isEqualTo(Level.Kind.HIGH);
        assertThat(steward.estimate("scores-api", 0).level(Level.Bands.of(10, 2)).kind()).isEqualTo(Level.Kind.NONE);
    }
}
