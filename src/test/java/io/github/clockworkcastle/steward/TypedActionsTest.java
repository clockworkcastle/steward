package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.OnActionsApi.GameFinished;
import io.github.clockworkcastle.steward.OnActionsApi.LiveRefresh;
import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.CostEach;
import io.github.clockworkcastle.steward.endpoint.StewardApi;
import io.github.clockworkcastle.steward.endpoint.UpTo;

/** typed-actions: an action class run, priced and confirmed like an Action; a free one published counts nothing. */
class TypedActionsTest {

    Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore());

    @Test
    void aCostedClassRunsLikeAnAction() {
        steward.said("scores-api", 900L, 1000L, null);
        Steward.Ran<String> ran = steward.run(new LiveRefresh(42, "PL"), () -> {
            steward.spent("scores-api", 2);                          // its work makes 2 calls
            return "done";
        });
        assertThat(ran.finished()).isTrue();
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(898);
        assertThat(TypedActions.name(LiveRefresh.class)).isEqualTo("live-refresh");
        assertThat(TypedActions.action(LiveRefresh.class).estimatedCost().total(1)).isEqualTo(2);
    }

    @Test
    void itsPlanIsPricedAtItsCost() {
        steward.said("scores-api", 900L, 1000L, null);
        assertThat(steward.plan().add(new LiveRefresh(42, "PL")).estimate().cost()).isEqualTo(2);
        Confirmation c = Actions.of(steward, List.of(), List.of(), List.of(LiveRefresh.class)).confirmation(new LiveRefresh(42, "PL"));
        assertThat(c.choices().get(0).text()).isEqualTo("2 calls · 850 remaining");
    }

    @Test
    void aFreeOneIsPublishedAndCountsNothing() {
        steward.publish(new GameFinished("PL", 5512, List.of(64L, 65L)));
        assertThat(steward.balance("scores-api").spent()).isZero();
        assertThatThrownBy(() -> steward.run(new GameFinished("PL", 5512, List.of()), () -> null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("GameFinished costs nothing");
    }

    @Test
    void builtFromText() {
        StewardAction a = TypedActions.build(GameFinished.class, java.util.Map.of("league", "PL", "game", "5512", "team", "64,65"));
        assertThat(a).isEqualTo(new GameFinished("PL", 5512, List.of(64L, 65L)));
        assertThatThrownBy(() -> TypedActions.build(GameFinished.class, java.util.Map.of("league", "PL")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("game-finished needs game");
    }

    // ---- classes in place of Action.of

    @StewardApi("scores-api") @Cost(1) @UpTo
    record Squads() implements StewardAction {
    }

    @StewardApi("scores-api")
    record Refresh(int games, boolean commentary) implements StewardAction {
        public long cost() { return games * (commentary ? 3L : 2L); }
    }

    @StewardApi("scores-api") @Cost(1)
    record Window(@CostEach List<String> markets) implements StewardAction {
    }

    @Test
    void aClassRunsAndIsConfirmedUnitsTimes() {
        steward.said("scores-api", 900L, 1000L, null);
        Actions actions = Actions.of(steward, List.of(), List.of(), List.of(Squads.class));
        assertThat(actions.confirmation("squads", 40, null).choices().get(0).text()).isEqualTo("up to 40 calls · 850 remaining");
        assertThat(steward.run(new Squads().times(3), () -> "ok").finished()).isTrue();
    }

    @Test
    void aClassHasACallsList() {
        Calls list = Calls.of(Squads.class, () -> List.of(new Calls.Call("Brentford · squad", null, null, true)));
        Actions actions = Actions.of(steward, List.of(), List.of(list), List.of(Squads.class));
        assertThat(actions.calls("squads").calls()).hasSize(1);
    }

    @Test
    void aCostWorkedOutOrPerItem() {
        assertThat(new Refresh(2, true).cost()).isEqualTo(6);
        assertThat(steward.plan().add(new Refresh(2, true)).estimate().cost()).isEqualTo(6);
        assertThat(new Window(List.of("h2h", "totals", "btts")).cost()).isEqualTo(3);
    }
}
