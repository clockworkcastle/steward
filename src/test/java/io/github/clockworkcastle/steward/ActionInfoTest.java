package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Modifier;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.endpoint.Cost;

/** actions-are-classes: an app declares work as a StewardAction class; ActionInfo is Steward's own description, read only. */
class ActionInfoTest {

    @Spends("scores-api") @Cost(2)
    record Squads() implements StewardAction {}

    @Spends("odds-api") @io.github.clockworkcastle.steward.endpoint.StepByStep
    @io.github.clockworkcastle.steward.endpoint.Held @io.github.clockworkcastle.steward.endpoint.AtMost
    record FollowedGame() implements StewardAction {}

    @Spends(value = "scores-api", cost = 2)
    record Priced() implements StewardAction {}

    @Test
    void anAppCanReadAnActionInfoButNotMakeOne() {
        assertThat(Modifier.isFinal(ActionInfo.class.getModifiers())).isTrue();
        assertThat(ActionInfo.class.getConstructors()).as("no public constructor").isEmpty();
        Set<String> made = Set.of("of", "stepByStep", "at", "ranged", "reserved", "times", "every");
        assertThat(Arrays.stream(ActionInfo.class.getDeclaredMethods())
                .filter(m -> made.contains(m.getName()) && Modifier.isPublic(m.getModifiers())))
                .as("its makers are Steward's own").isEmpty();
        assertThat(List.of("resource", "name", "estimatedCost", "mode", "priority", "upTo", "held", "job"))
                .allSatisfy(n -> assertThat(Modifier.isPublic(ActionInfo.class.getMethod(n).getModifiers())).isTrue());
    }

    @Test
    void anActionClassIsWorkOnItsOwnOrSoManyTimes() {
        ActionInfo info = new Squads().job().action();
        assertThat(info.resource()).isEqualTo("scores-api");
        assertThat(info.name()).isEqualTo("squads");
        assertThat(new Squads().cost()).isEqualTo(2);
        assertThat(new Squads().job().count()).isEqualTo(1);
        assertThat(new Squads().times(5).count()).isEqualTo(5);
        assertThat(new Squads().every(Duration.ofMinutes(2)).over(Duration.ofHours(2)).count()).isEqualTo(60);
    }

    @Test
    void aClassSaysHowItSpends() {
        ActionInfo game = new FollowedGame().job().action();
        assertThat(game.mode()).isEqualTo(ActionInfo.Mode.STEP_BY_STEP);
        assertThat(game.held()).as("@Held: holds its likely cost while it runs").isTrue();
        assertThat(game.upTo()).isTrue();
        assertThat(new Squads().job().action().held()).isFalse();
    }

    @Test
    void aCostOnATypesSpendsStopsTheStart() {
        assertThatThrownBy(() -> new Priced().job()).isInstanceOf(IllegalStateException.class)
                .hasMessage("Priced: @Spends cost is for methods; use @Cost (and @Priority for a priority)");
    }

    @Test
    void stewardSaysWhatAJobIsLikelyToCostAndAtMost() {
        StewardAllowance scores = new StewardAllowance() {
            public String resource() { return "scores-api"; }
            public long limit() { return 100; }
            public Period period() { return Period.DAY; }
        };
        Steward steward = new Steward(List.of(scores), new MemoryAllowanceStore());
        assertThat(steward.estimate(new Squads().times(3)).likely()).isEqualTo(6);
        assertThat(steward.estimate(new Squads().times(3)).most()).isEqualTo(6);
    }
}
