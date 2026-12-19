package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** price-calls-lists: an offer priced from an action's own calls list, each call at its own cost; the app says which calls, never how many. */
class CallsListOffersTest {

    static final ActionInfo SQUADS = ActionInfo.of("scores-api", "squads", Cost.each(1)).ranged();
    static final ActionInfo ODDS = ActionInfo.of("odds-api", "odds", Cost.each(1));
    static final ActionInfo POST_MATCH = ActionInfo.of("scores-api", "post-match", Cost.each(3));

    Steward steward;
    StewardActions actions;

    @BeforeEach
    void start() {
        steward = new Steward(List.of(ActionsByNameTest.SCORES, ActionsByNameTest.ODDS), new MemoryAllowanceStore());
        steward.said("scores-api", 900L, 1000L, null);
        steward.said("odds-api", 400L, 500L, null);
        // 44 teams, 30 of them due; 6 competitions at 2 credits each
        actions = StewardActions.ofDeclared(steward, List.of(SQUADS, ODDS, POST_MATCH), List.of(
                Calls.of(SQUADS, () -> IntStream.range(0, 44).mapToObj(i -> new Calls.Entry("team " + i, null, null, i < 30)).toList()),
                Calls.of(ODDS, () -> IntStream.range(0, 6).mapToObj(i -> new Calls.Entry("league " + i, null, null, true, null, 2L)).toList())));
    }

    private static Estimate.Choice all(Estimate c) {
        return c.choices().stream().filter(x -> x.kind() == Estimate.Kind.ALL).findFirst().orElseThrow();
    }

    @Test
    void noUnitsMeansItsDueCalls() {
        Estimate.Choice a = all(actions.estimate(List.of(new StewardActions.Ask("squads", null, null, null, null))));
        assertThat(a.cost()).isEqualTo(30);
        assertThat(a.text()).startsWith("up to 30 calls");
    }

    @Test
    void allMeansEveryCall() {
        Estimate.Choice a = all(actions.estimate(List.of(new StewardActions.Ask("squads", null, "all", null, null))));
        assertThat(a.cost()).isEqualTo(44);
        assertThat(a.text()).startsWith("up to 44 calls");
        assertThat(all(actions.estimate(StewardActions.Ask.of("squads").calls("all"))).cost()).as("the action's own offer").isEqualTo(44);
    }

    @Test
    void callsOfTheirOwnCostArePricedEach() {
        Estimate.Choice a = all(actions.estimate(StewardActions.Ask.of("odds").calls("due")));
        assertThat(a.cost()).as("6 at 2 credits, not 6 at the action's 1").isEqualTo(12);
        assertThat(a.text()).startsWith("12 calls");   // (this test allowance counts in calls)
    }

    @Test
    void unitsWorkAsBefore() {
        assertThat(all(actions.estimate(List.of(new StewardActions.Ask("squads", 5L, null, null, null)))).cost()).isEqualTo(5);
        assertThat(all(actions.estimate(List.of(StewardActions.Ask.of("post-match").units(2)))).cost()).isEqualTo(6);
    }

    @Test
    void nothingToCountIsRefused() {
        assertThatThrownBy(() -> actions.estimate(List.of(new StewardActions.Ask("post-match", null, null, null, null))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("post-match");
        assertThatThrownBy(() -> actions.estimate(List.of(new StewardActions.Ask("squads", 3L, "all", null, null))))
                .hasMessageContaining("not both");
        assertThatThrownBy(() -> actions.estimate(StewardActions.Ask.of("squads").calls("some"))).hasMessageContaining("\"due\" or \"all\"");
    }
}
