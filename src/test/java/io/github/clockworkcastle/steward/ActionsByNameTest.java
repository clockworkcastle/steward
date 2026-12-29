package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** StewardActions by name (web-api): confirmations for one action or a plan, and an action's calls. 1,000 calls a day, 50 spare. */
class ActionsByNameTest {

    static final StewardAllowance SCORES = new StewardAllowance() {
        @Override public String resource() { return "scores-api"; }
        @Override public long limit() { return 1000; }
        @Override public Period period() { return Period.DAY; }
        @Override public long reserve() { return 50; }
    };
    static final StewardAllowance ODDS = new StewardAllowance() {
        @Override public String resource() { return "odds-api"; }
        @Override public long limit() { return 500; }
        @Override public Period period() { return Period.MONTH; }
    };
    static final ActionInfo FIXTURES = ActionInfo.of("scores-api", "fixtures", Cost.each(1));
    static final ActionInfo RESULTS = ActionInfo.of("scores-api", "results", Cost.each(1));
    static final ActionInfo SQUADS = ActionInfo.of("scores-api", "squads", Cost.each(1)).ranged();   // up to: as many as fit
    static final ActionInfo HIGHLIGHTS = ActionInfo.of("scores-api", "highlights", Cost.each(1));
    static final ActionInfo ODDS_ACTION = ActionInfo.of("odds-api", "odds", Cost.each(1));

    Steward steward;
    StewardActions actions;

    @BeforeEach
    void start() {
        steward = new Steward(List.of(SCORES, ODDS), new MemoryAllowanceStore());
        actions = StewardActions.ofDeclared(steward, List.of(FIXTURES, RESULTS, SQUADS, HIGHLIGHTS, ODDS_ACTION), List.of(Calls.of(SQUADS,
                () -> List.of(new Calls.Entry("Oxford United · squad", null, null, true),
                        new Calls.Entry("Brentford · squad", null, null, false, "saved after their last game")))));
    }

    @Test
    void oneActionThatFitsJustRuns() {
        steward.said("scores-api", 900L, 1000L, null);
        Estimate c = actions.estimate(StewardActions.Ask.of("squads").units(12));
        assertThat(c.ask()).isFalse();
        assertThat(c.choices()).singleElement().satisfies(choice -> {
            assertThat(choice.kind()).isEqualTo(Estimate.Kind.ALL);
            assertThat(choice.cost()).isEqualTo(12);
            assertThat(choice.affordable()).isTrue();
            assertThat(choice.text()).isEqualTo("up to 12 calls · 850 remaining");
        });
        assertThat(c.usage().remaining()).isEqualTo(900);
    }

    @Test
    void aPlanThatDoesntFitOffersWhatFitsButNotAll() {
        steward.said("scores-api", 110L, 1000L, null);   // 60 above the 50 spare
        Estimate c = actions.estimate(List.of(StewardActions.Ask.of("fixtures").units(6),
                StewardActions.Ask.of("results").units(6), StewardActions.Ask.of("squads").units(75)));
        assertThat(c.ask()).isTrue();
        assertThat(c.choices()).extracting(Estimate.Choice::kind).doesNotContain(Estimate.Kind.ALL).contains(Estimate.Kind.WHAT_FITS, Estimate.Kind.NOT_NOW);
        Estimate.Choice fits = c.choices().stream().filter(x -> x.kind() == Estimate.Kind.WHAT_FITS).findFirst().orElseThrow();
        assertThat(fits.cost()).isEqualTo(60);
        assertThat(fits.text()).isEqualTo("60 calls · squads 48 of the 75");
        assertThat(fits.parts()).contains(new Estimate.Part("squads", 48));
    }

    @Test
    void onePlanIsForOneApi() {
        assertThatThrownBy(() -> actions.estimate(List.of(StewardActions.Ask.of("squads").units(1), StewardActions.Ask.of("odds").units(1))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("One plan is for one API: odds is odds-api, not scores-api");
    }

    @Test
    void anUnknownActionOrNegativeUnitsAreRefused() {
        assertThatThrownBy(() -> actions.estimate(StewardActions.Ask.of("nothing").units(1))).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No action named \"nothing\" is declared");
        assertThatThrownBy(() -> actions.estimate(StewardActions.Ask.of("squads").units(-1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> actions.estimate(List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void askingSpendsNothing() {
        steward.said("scores-api", 900L, 1000L, null);
        actions.estimate(StewardActions.Ask.of("squads").units(75));
        actions.estimate(List.of(StewardActions.Ask.of("fixtures").units(6)));
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(900);
    }

    @Test
    void anActionsCallsOrA404WhenItHasNone() {
        Calls.Breakdown a = actions.calls("squads");
        assertThat(a.due()).isEqualTo(1);
        assertThat(a.total()).isEqualTo(2);
        assertThatThrownBy(() -> actions.calls("highlights")).isInstanceOf(NoSuchElementException.class)
                .hasMessage("\"highlights\" has no calls list");
        assertThatThrownBy(() -> actions.calls("nothing")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void twoWithOneNameFailAtStart() {
        assertThatThrownBy(() -> StewardActions.ofDeclared(steward, List.of(SQUADS, ActionInfo.of("scores-api", "squads", Cost.each(2))), List.of()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Two actions are named \"squads\"");
        assertThatThrownBy(() -> StewardActions.ofDeclared(steward, List.of(), List.of(Calls.of(SQUADS, List::of), Calls.of(SQUADS, List::of))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("squads");
    }

    @Test
    void aCallsListDeclaresItsAction() {
        StewardActions only = StewardActions.ofDeclared(steward, List.of(), List.of(Calls.of(FIXTURES, List::of)));
        assertThat(only.action("fixtures")).isSameAs(FIXTURES);
    }
}
