package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.OnActionsApi.GameFinished;
import io.github.clockworkcastle.steward.OnActionsApi.LiveRefresh;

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
}
