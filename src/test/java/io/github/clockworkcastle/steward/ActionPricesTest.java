package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.CostEach;
import io.github.clockworkcastle.steward.endpoint.StewardApi;

/** prices-from-steward: what an action costs from its fields, worded; no calls, nothing held. */
class ActionPricesTest {

    @StewardApi("scores-api") @Cost(1)
    record ExtraMarkets(@CostEach String markets) implements StewardAction {
    }

    @StewardApi("scores-api")
    record LiveRefresh(boolean commentary) implements StewardAction {
        public long cost() { return commentary ? 3 : 2; }
    }

    Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore());
    Actions actions = Actions.of(steward, List.of(Action.of("scores-api", "squads", io.github.clockworkcastle.steward.Cost.each(1)).ranged()), List.of(),
            List.of(ExtraMarkets.class, LiveRefresh.class));

    @Test
    void fromAField() {
        assertThat(actions.price("extra-markets", 1, Map.of("markets", "btts,totals")))
                .isEqualTo(new Actions.Price(2, "calls", "2 calls"));
    }

    @Test
    void workedOutTimesUnits() {
        assertThat(actions.price("live-refresh", 4, Map.of("commentary", "true")).text()).isEqualTo("12 calls");
        assertThat(actions.price("live-refresh", 1, Map.of("commentary", "false")).cost()).isEqualTo(2);
    }

    @Test
    void aDeclaredAction() {
        assertThat(actions.price("squads", 40, Map.of()).text()).isEqualTo("up to 40 calls");
    }

    @Test
    void aMissingField() {
        assertThatThrownBy(() -> actions.price("extra-markets", 1, Map.of())).hasMessageContaining("extra-markets needs markets");
        assertThat(steward.balance("scores-api").spent()).as("nothing spent").isZero();
    }
}
