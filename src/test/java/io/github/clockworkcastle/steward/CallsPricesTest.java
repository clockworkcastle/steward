package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** prices-from-steward: a calls list's breakdown prices each call, and its total is the due calls' costs added up. */
class CallsPricesTest {

    Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore());
    ActionInfo matchResult = ActionInfo.of("scores-api", "match result", Cost.each(1));

    @Test
    void callsOfTheirOwnCostAreAddedUp() {
        List<Calls.Entry> twelve = java.util.stream.IntStream.range(0, 12)
                .mapToObj(i -> new Calls.Entry("league " + i, null, null, true, null, 2L)).toList();
        Calls.Breakdown a = Calls.of(matchResult, () -> twelve).breakdown(steward);
        assertThat(a.calls()).allSatisfy(i -> assertThat(i.cost()).isEqualTo(2));
        assertThat(a.amount()).isEqualTo(24);
        assertThat(a.cost()).isEqualTo("24 calls");
    }

    @Test
    void plainCallsAreAtTheActionsCostAsBefore() {
        List<Calls.Entry> three = List.of(new Calls.Entry("a", null, null, true), new Calls.Entry("b", null, null, true),
                new Calls.Entry("c", null, null, false, "saved today"));
        Calls.Breakdown a = Calls.of(ActionInfo.of("scores-api", "squads", Cost.each(1)).ranged(), () -> three).breakdown(steward);
        assertThat(a.calls()).extracting(Calls.Line::cost).containsExactly(1L, 1L, 1L);
        assertThat(a.amount()).as("the due ones").isEqualTo(2);
        assertThat(a.cost()).isEqualTo("up to 2 calls");
    }
}
