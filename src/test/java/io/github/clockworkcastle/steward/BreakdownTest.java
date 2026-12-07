package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

/** What a piece of work calls (0.4): the app's list, Steward's answer. */
class BreakdownTest {

    static final Allowance ODDS = new Allowance() {
        public String resource() { return "odds-api"; }
        public long limit() { return 500; }
        public Period period() { return Period.MONTH; }
        public String unit() { return "credits"; }
    };

    final Steward steward = new Steward(List.of(Fixtures.SCORES, ODDS), new MemoryAllowanceStore());

    @Test
    void theDueCallsAreNumberedInOrderAndPricedAsTheActionIs() {
        Action squads = Action.of("scores-api", "squads", Cost.each(1)).ranged();
        Breakdown b = Breakdown.of(squads, () -> List.of(
                new Breakdown.Call("Brentford · squad", "players and their season stats", "Tue 8 Dec", false, "saved after their last game"),
                new Breakdown.Call("Peterborough United · squad", "players and their season stats", "Tue 8 Dec", true),
                new Breakdown.Call("Oxford United · squad", "players and their season stats", "Wed 9 Dec", true)));
        Breakdown.Answer a = b.answer(steward);
        assertThat(a.api()).isEqualTo("scores-api");
        assertThat(a.action()).isEqualTo("squads");
        assertThat(a.priority()).isEqualTo(Priority.NORMAL);
        assertThat(a.unit()).isEqualTo("calls");
        assertThat(a.due()).isEqualTo(2);
        assertThat(a.total()).isEqualTo(3);
        assertThat(a.cost()).isEqualTo("up to 2 calls");
        assertThat(a.calls()).extracting(i -> i.order() + " " + i.label() + " " + i.notDueBecause())
                .containsExactly("null Brentford · squad saved after their last game",
                        "1 Peterborough United · squad null", "2 Oxford United · squad null");
    }

    @Test
    void creditsAndAnEssentialAction() {
        Action window = Action.of("odds-api", "bet window", Cost.each(1)).at(Priority.ESSENTIAL);
        Breakdown.Answer a = Breakdown.of(window, () -> List.of(
                new Breakdown.Call("Match result", null, null, true), new Breakdown.Call("Both teams to score", null, null, true),
                new Breakdown.Call("Total goals", null, null, true), new Breakdown.Call("Corners", null, null, true),
                new Breakdown.Call("Cards", null, null, true))).answer(steward);
        assertThat(a.priority()).isEqualTo(Priority.ESSENTIAL);
        assertThat(a.unit()).isEqualTo("credits");
        assertThat(a.due()).isEqualTo(5);
        assertThat(a.cost()).isEqualTo("5 credits");
    }

    @Test
    void nothingDueIsNothingSpentAndNothingAsked() {
        Action fixtures = Action.of("scores-api", "fixtures", Cost.each(1));
        Breakdown.Answer a = Breakdown.of(fixtures, () -> List.of(new Breakdown.Call("Premier League · fixtures", null, null, false))).answer(steward);
        assertThat(a.cost()).isEqualTo("0 calls");
        assertThat(steward.balance("scores-api").spent()).isZero();
    }

    @Test
    void theEndpointAnswersADeclaredBreakdownAndNothingForAnOtherAction() {
        Action squads = Action.of("scores-api", "squads", Cost.each(1));
        StewardEndpoint endpoint = new StewardEndpoint(steward,
                List.of(Breakdown.of(squads, () -> List.of(new Breakdown.Call("Oxford United · squad", null, null, true)))));
        assertThat(endpoint.breakdown("scores-api", "squads").due()).isEqualTo(1);
        assertThat(endpoint.breakdown("scores-api", "highlights")).as("404").isNull();
        assertThatThrownBy(() -> new StewardEndpoint(steward, List.of(Breakdown.of(squads, List::of), Breakdown.of(squads, List::of))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("squads");
    }
}
