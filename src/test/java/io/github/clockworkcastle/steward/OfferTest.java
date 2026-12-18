package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Asking the person before work that costs: when, why, and the choices. The Football Scores API: 1,000 calls a day, 50
 * kept spare, optional work stops at 300 left; 10 am, so it starts again at midnight UTC.
 */
class OfferTest {

    static final String SETTINGS = "refresh 120 s";
    static final ActionInfo FIXTURES = ActionInfo.of("scores-api", "fixtures", Cost.each(1));
    static final ActionInfo LAST_SEASON = ActionInfo.of("scores-api", "last season", Cost.each(1)).ranged().at(Priority.OPTIONAL);
    static final ActionInfo LIVE_MATCH = ActionInfo.of("scores-api", "live match", Cost.each(2)).stepByStep();
    static final ActionInfo WHOLE_MATCH = ActionInfo.of("scores-api", "whole match", Cost.each(2));   // all or nothing

    MemoryAllowanceStore store;
    Steward steward;

    @BeforeEach
    void start() {
        store = new MemoryAllowanceStore();
        for (long calls : new long[] { 129, 141, 126 }) {          // three matches followed: about 132 a match
            store.recordRun("scores-api", "live match", SETTINGS, calls, Fixtures.TEN_AM);
        }
        steward = stewardOf(Fixtures.SCORES);
    }

    Steward stewardOf(StewardAllowance allowance) {
        Steward s = new Steward(List.of(allowance), store, Clock.fixed(Fixtures.TEN_AM, ZoneOffset.UTC));
        s.said("scores-api", 952L, 1000L, null);                    // 902 for normal work
        return s;
    }

    static List<String> texts(Estimate offer) {
        return offer.choices().stream().map(Estimate.Choice::text).toList();
    }

    @Test
    void smallWorkJustRuns() {
        Estimate offer = steward.plan().add(new Job(FIXTURES, 5, null)).estimate();

        assertThat(offer.ask()).isFalse();
        assertThat(offer.why()).isNull();
        assertThat(texts(offer)).containsExactly("5 calls · 902 remaining");
    }

    @Test
    void bigWorkAsks() {
        Estimate offer = steward.plan().add(new Job(LIVE_MATCH, 60, SETTINGS)).estimate();

        assertThat(offer.ask()).isTrue();
        assertThat(offer.why()).isEqualTo("about 132 calls is 15% of the 902 remaining");
        assertThat(texts(offer)).containsExactly("about 132 calls · 902 remaining", "Not now: starts again at 00:00 UTC");
        assertThat(offer.choice(Estimate.Kind.ALL).units()).isEqualTo(60);
    }

    @Test
    void alwaysAskWhenAskAboveIsZero() {
        Steward asking = stewardOf(new StewardAllowance() {
            public String resource() { return "scores-api"; }
            public long limit() { return 1000; }
            public Period period() { return Period.DAY; }
            public long reserve() { return 50; }
            public double askAbove() { return 0; }
        });

        Estimate offer = asking.plan().add(new Job(FIXTURES, 5, null)).estimate();

        assertThat(offer.ask()).isTrue();
        assertThat(offer.why()).isEqualTo("5 calls is 1% of the 902 remaining");
        assertThat(texts(offer)).containsExactly("5 calls · 902 remaining", "Not now: starts again at 00:00 UTC");
    }

    @Test
    void whatFits() {
        steward.said("scores-api", 320L, 1000L, null);              // 20 left for optional work

        Estimate offer = steward.plan().add(new Job(LAST_SEASON, 40, null)).estimate();

        assertThat(offer.ask()).isTrue();
        assertThat(offer.why()).isEqualTo("up to 40 calls needed, 20 remaining for optional work");
        assertThat(texts(offer)).containsExactly("20 of the 40 · 20 calls", "Not now: starts again at 00:00 UTC");
        assertThat(offer.choice(Estimate.Kind.ALL)).isNull();
        assertThat(offer.choice(Estimate.Kind.WHAT_FITS).units()).isEqualTo(20);
    }

    @Test
    void onlyTheImportantPartsOfAPlan() {
        steward.said("scores-api", 320L, 1000L, null);

        Estimate offer = steward.plan()
                .add(new Job(FIXTURES, 5, null)).add(new Job(LIVE_MATCH, 60, SETTINGS)).add(new Job(LAST_SEASON, 40, null))
                .estimate();

        assertThat(offer.ask()).isTrue();
        assertThat(texts(offer)).containsExactly("Only the important parts: 137 calls", "Not now: starts again at 00:00 UTC");
        assertThat(offer.choice(Estimate.Kind.IMPORTANT_ONLY).parts()).extracting(Estimate.Part::action)
                .containsExactly("fixtures", "live match");
    }

    @Test
    void asMuchOfAPlanAsFitsCuttingDownThePartThatCanBe() {
        // 902 left for normal work: 600 for the fixtures, then as many of the 500 squads as the 302 left allow
        ActionInfo squads = ActionInfo.of("scores-api", "squads", Cost.each(1)).ranged();
        Estimate offer = steward.plan().add(new Job(ActionInfo.of("scores-api", "fixtures", Cost.each(1)), 600, null)).add(new Job(squads, 500, null)).estimate();

        assertThat(offer.ask()).isTrue();
        assertThat(texts(offer)).containsExactly("902 calls · squads 302 of the 500", "Not now: starts again at 00:00 UTC");
        assertThat(offer.choice(Estimate.Kind.WHAT_FITS).parts()).extracting(i -> i.action() + " " + i.units())
                .containsExactly("fixtures 600", "squads 302");
        assertThat(offer.choice(Estimate.Kind.ALL)).isNull();
    }

    @Test
    void whatFitsLeavesOutAnAllOrNothingPartAndKeepsOptionalWorkAboveItsLine() {
        // 902 for normal work, 652 down to where optional work stops (300 left): 600 fixtures; the whole match (all or
        // nothing, 400) doesn't fit, so it's left out; last season (optional) gets the 52 above the optional line
        Estimate offer = steward.plan().add(new Job(ActionInfo.of("scores-api", "fixtures", Cost.each(1)), 600, null))
                .add(new Job(WHOLE_MATCH, 200, null)).add(new Job(LAST_SEASON, 100, null)).estimate();

        Estimate.Choice fits = offer.choice(Estimate.Kind.WHAT_FITS);
        assertThat(fits.parts()).extracting(i -> i.action() + " " + i.units()).containsExactly("fixtures 600", "last season 52");
        assertThat(fits.cost()).isEqualTo(652);
        assertThat(fits.text()).isEqualTo("652 calls · last season 52 of the 100");
    }

    @Test
    void nothingFitsMeansNoWhatFits() {
        steward.said("scores-api", 50L, 1000L, null);   // only the 50 kept spare
        Estimate offer = steward.plan().add(new Job(FIXTURES, 5, null)).estimate();
        assertThat(offer.choice(Estimate.Kind.WHAT_FITS)).isNull();
        assertThat(texts(offer)).containsExactly("Not now: starts again at 00:00 UTC");
    }

    @Test
    void anOfferHoldsNothing() {
        Estimate offer = steward.plan().add(new Job(WHOLE_MATCH, 66, null)).estimate();           // 132 calls: fits
        assertThat(offer.choice(Estimate.Kind.ALL).affordable()).isTrue();

        steward.said("scores-api", 150L, 1000L, null);               // other work spent: 100 left for normal work

        assertThatThrownBy(() -> steward.run(new Job(WHOLE_MATCH, offer.choice(Estimate.Kind.ALL).units(), null), () -> "followed"))
                .isInstanceOf(Steward.Refused.class)
                .hasMessageStartingWith("132 calls needed, 100 remaining");
    }
}
