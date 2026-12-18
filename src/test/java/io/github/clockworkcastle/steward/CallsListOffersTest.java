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
                Calls.of(SQUADS, () -> IntStream.range(0, 44).mapToObj(i -> new Calls.Call("team " + i, null, null, i < 30)).toList()),
                Calls.of(ODDS, () -> IntStream.range(0, 6).mapToObj(i -> new Calls.Call("league " + i, null, null, true, null, 2L)).toList())));
    }

    private static Confirmation.Choice all(Confirmation c) {
        return c.choices().stream().filter(x -> x.kind().equals("ALL")).findFirst().orElseThrow();
    }

    @Test
    void noUnitsMeansItsDueCalls() {
        Confirmation.Choice a = all(actions.confirmationFor(List.of(new Confirmation.Ask("squads", null, null))));
        assertThat(a.cost()).isEqualTo(30);
        assertThat(a.text()).startsWith("up to 30 calls");
    }

    @Test
    void allMeansEveryCall() {
        Confirmation.Choice a = all(actions.confirmationFor(List.of(new Confirmation.Ask("squads", null, "all"))));
        assertThat(a.cost()).isEqualTo(44);
        assertThat(a.text()).startsWith("up to 44 calls");
        assertThat(all(actions.confirmation("squads", "all")).cost()).as("the action's own offer").isEqualTo(44);
    }

    @Test
    void callsOfTheirOwnCostArePricedEach() {
        Confirmation.Choice a = all(actions.confirmation("odds", "due"));
        assertThat(a.cost()).as("6 at 2 credits, not 6 at the action's 1").isEqualTo(12);
        assertThat(a.text()).startsWith("12 calls");   // (this test allowance counts in calls)
    }

    @Test
    void unitsWorkAsBefore() {
        assertThat(all(actions.confirmationFor(List.of(new Confirmation.Ask("squads", 5L, null)))).cost()).isEqualTo(5);
        assertThat(all(actions.confirmation(List.of(new Confirmation.Part("post-match", 2)))).cost()).isEqualTo(6);
    }

    @Test
    void nothingToCountIsRefused() {
        assertThatThrownBy(() -> actions.confirmationFor(List.of(new Confirmation.Ask("post-match", null, null))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("post-match");
        assertThatThrownBy(() -> actions.confirmationFor(List.of(new Confirmation.Ask("squads", 3L, "all"))))
                .hasMessageContaining("not both");
        assertThatThrownBy(() -> actions.confirmation("squads", "some")).hasMessageContaining("\"due\" or \"all\"");
    }
}
