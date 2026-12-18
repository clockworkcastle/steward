package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** prices-from-steward: a calls answer prices each call, and its total is the due calls' costs added up. */
class CallsPricesTest {

    Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore());
    ActionInfo matchResult = ActionInfo.of("scores-api", "match result", Cost.each(1));

    @Test
    void callsOfTheirOwnCostAreAddedUp() {
        List<Calls.Call> twelve = java.util.stream.IntStream.range(0, 12)
                .mapToObj(i -> new Calls.Call("league " + i, null, null, true, null, 2L)).toList();
        Calls.Answer a = Calls.of(matchResult, () -> twelve).answer(steward);
        assertThat(a.calls()).allSatisfy(i -> assertThat(i.cost()).isEqualTo(2));
        assertThat(a.amount()).isEqualTo(24);
        assertThat(a.cost()).isEqualTo("24 calls");
    }

    @Test
    void plainCallsAreAtTheActionsCostAsBefore() {
        List<Calls.Call> three = List.of(new Calls.Call("a", null, null, true), new Calls.Call("b", null, null, true),
                new Calls.Call("c", null, null, false, "saved today"));
        Calls.Answer a = Calls.of(ActionInfo.of("scores-api", "squads", Cost.each(1)).ranged(), () -> three).answer(steward);
        assertThat(a.calls()).extracting(Calls.Item::cost).containsExactly(1L, 1L, 1L);
        assertThat(a.amount()).as("the due ones").isEqualTo(2);
        assertThat(a.cost()).isEqualTo("up to 2 calls");
    }
}
