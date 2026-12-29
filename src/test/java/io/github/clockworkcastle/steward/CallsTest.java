package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

/** An action's calls (0.4; Calls since 0.10): the app's list, Steward's answer, and in plans and runs. */
class CallsTest {

    static final StewardAllowance ODDS = new StewardAllowance() {
        public String resource() { return "odds-api"; }
        public long limit() { return 500; }
        public Period period() { return Period.MONTH; }
        public String unit() { return "credits"; }
    };

    final Steward steward = new Steward(List.of(Fixtures.SCORES, ODDS), new MemoryAllowanceStore());

    @Test
    void theDueCallsAreNumberedInOrderAndPricedAsTheActionIs() {
        ActionInfo squads = ActionInfo.of("scores-api", "squads", Cost.each(1)).ranged();
        Calls b = Calls.of(squads, () -> List.of(
                new Calls.Entry("Brentford · squad", "players and their season stats", "Tue 8 Dec", false, "saved after their last game"),
                new Calls.Entry("Peterborough United · squad", "players and their season stats", "Tue 8 Dec", true),
                new Calls.Entry("Oxford United · squad", "players and their season stats", "Wed 9 Dec", true)));
        Calls.Breakdown a = b.breakdown(steward);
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
        ActionInfo window = ActionInfo.of("odds-api", "bet window", Cost.each(1)).at(Priority.ESSENTIAL);
        Calls.Breakdown a = Calls.of(window, () -> List.of(
                new Calls.Entry("Match result", null, null, true), new Calls.Entry("Both teams to score", null, null, true),
                new Calls.Entry("Total goals", null, null, true), new Calls.Entry("Corners", null, null, true),
                new Calls.Entry("Cards", null, null, true))).breakdown(steward);
        assertThat(a.priority()).isEqualTo(Priority.ESSENTIAL);
        assertThat(a.unit()).isEqualTo("credits");
        assertThat(a.due()).isEqualTo(5);
        assertThat(a.cost()).isEqualTo("5 credits");
    }

    @Test
    void nothingDueIsNothingSpentAndNothingAsked() {
        ActionInfo fixtures = ActionInfo.of("scores-api", "fixtures", Cost.each(1));
        Calls.Breakdown a = Calls.of(fixtures, () -> List.of(new Calls.Entry("Premier League · fixtures", null, null, false))).breakdown(steward);
        assertThat(a.cost()).isEqualTo("0 calls");
        assertThat(steward.balance("scores-api").spent()).isZero();
    }

    @Test
    void theEndpointAnswersADeclaredBreakdownAndNothingForAnOtherAction() {
        ActionInfo squads = ActionInfo.of("scores-api", "squads", Cost.each(1));
        StewardActuatorEndpoint endpoint = new StewardActuatorEndpoint(steward,
                List.of(Calls.of(squads, () -> List.of(new Calls.Entry("Oxford United · squad", null, null, true)))));
        assertThat(endpoint.breakdown("scores-api", "squads").due()).isEqualTo(1);
        assertThat(endpoint.breakdown("scores-api", "highlights")).as("404").isNull();
        assertThatThrownBy(() -> new StewardActuatorEndpoint(steward, List.of(Calls.of(squads, List::of), Calls.of(squads, List::of))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("squads");
    }

    static final ActionInfo FIXTURES = ActionInfo.of("scores-api", "fixtures", Cost.each(1));

    static Calls fixtures(boolean... due) {
        return Calls.of(FIXTURES, () -> {
            List<Calls.Entry> calls = new java.util.ArrayList<>();
            for (int i = 0; i < due.length; i++) {
                calls.add(new Calls.Entry("Competition " + (i + 1) + " · fixtures", null, null, due[i]));
            }
            return calls;
        });
    }

    @Test
    void aPlanCountsTheDueCallsOrAllOfThem() {
        Steward s = scores902();
        assertThat(s.plan().add(fixtures(true, true, false)).estimate().text()).isEqualTo("2 calls · 902 remaining · fits 451 times");
        assertThat(s.plan().add(fixtures(true, true, false)).all().estimate().text()).isEqualTo("3 calls · 902 remaining · fits 300 times");
        assertThat(s.plan().add(FIXTURES.times(5)).all().estimate().text()).as("a job: the same").isEqualTo("5 calls · 902 remaining · fits 180 times");
        Estimate none = s.plan().add(fixtures(false, false)).estimate();
        assertThat(none.cost()).isZero();
        assertThat(none.affordable()).isTrue();
    }

    @Test
    void callsAreRunAndConfirmedAsTheirDueCount() {
        Steward s = scores902();
        Calls two = fixtures(true, false, true);
        assertThat(s.plan().add(two).estimate().choices().get(0).cost()).isEqualTo(2);
        assertThat(s.run(two, () -> "ran").result()).isEqualTo("ran");
        assertThat(two.job()).isEqualTo(FIXTURES.times(2));
    }

    private static Steward scores902() {
        Steward s = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore(),
                java.time.Clock.fixed(java.time.Instant.parse("2026-12-04T10:00:00Z"), java.time.ZoneOffset.UTC));
        s.spent("scores-api", 48);
        return s;
    }

    @Test
    void aPlansBreakdownIsEachPieceInOrder() {
        Steward s = scores902();
        ActionInfo live = ActionInfo.of("scores-api", "live match", Cost.each(2));
        Plan plan = s.plan().add(fixtures(true, false, true)).add(live.times(60));
        List<Calls.Breakdown> b = plan.breakdown();
        assertThat(b).extracting(Calls.Breakdown::action, Calls.Breakdown::due, Calls.Breakdown::total, Calls.Breakdown::cost)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("fixtures", 2, 3, "2 calls"),
                        org.assertj.core.groups.Tuple.tuple("live match", 60, 60, "120 calls"));
        assertThat(b.get(0).calls()).extracting(Calls.Line::order).containsExactly(1, null, 2);
        assertThat(b.get(1).calls()).isEmpty();

        List<Calls.Breakdown> all = plan.all().breakdown();
        assertThat(all.get(0).due()).isEqualTo(3);
        assertThat(all.get(0).cost()).isEqualTo("3 calls");
        assertThat(all.get(0).calls()).extracting(Calls.Line::order).containsExactly(1, 2, 3);

        assertThat(s.plan().afterTheReset(FIXTURES.times(40)).breakdown().get(0).cost()).isEqualTo("40 calls after the reset");
    }
}
