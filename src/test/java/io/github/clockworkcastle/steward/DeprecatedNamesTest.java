package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.endpoint.Stale;

/** clearer-endpoints: 0.13's names still work in 0.14 (removed in 0.15), and old and new marks can't be mixed. */
@SuppressWarnings("removal")
class DeprecatedNamesTest {

    @Spends("scores-api")
    interface OldMarks {
        @io.github.clockworkcastle.steward.endpoint.StaleAfter("6h")
        List<String> fixtures(String league);

        @io.github.clockworkcastle.steward.endpoint.StaleOn(OnActionsApi.GameFinished.class)
        List<String> squad(long team);
    }

    @Spends("scores-api")
    interface Mixed {
        @Stale(after = "6h")
        @io.github.clockworkcastle.steward.endpoint.StaleAfter("1h")
        List<String> fixtures(String league);
    }

    @Test
    void callIsSpend() {
        Steward steward = Steward.forTests(ForTestsTest.SCORES);
        steward.call("scores-api").run(() -> "GET /fixtures/PL");
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(999);
    }

    @Test
    void staleAfterAndStaleOnStillWork() {
        EndpointsTest.Moving clock = new EndpointsTest.Moving();
        Steward steward = Steward.forTests(clock, ForTestsTest.SCORES);
        StewardEndpoints endpoints = new StewardEndpoints(steward);
        int[] calls = {0};
        endpoints.register(OldMarks.class, new OldMarks() {
            public List<String> fixtures(String league) { calls[0]++; return List.of(); }
            public List<String> squad(long team) { calls[0]++; return List.of(); }
        });
        endpoints.call(OldMarks::fixtures, "PL").read(() -> null);
        endpoints.call(OldMarks::fixtures, "PL").read(() -> null);
        assertThat(calls[0]).as("@StaleAfter(\"6h\"): fetched once").isEqualTo(1);

        endpoints.call(OldMarks::squad, 64L).read(() -> null);
        assertThat(endpoints.call(OldMarks::squad, 64L).due().due()).isFalse();
        clock.now = clock.now.plusSeconds(60);
        steward.publish(new OnActionsApi.GameFinished("PL", 5512, List.of(64L, 65L)));
        assertThat(endpoints.call(OldMarks::squad, 64L).due().due()).as("@StaleOn(GameFinished)").isTrue();
    }

    @Test
    void oldAndNewTogetherStopTheStart() {
        StewardEndpoints endpoints = new StewardEndpoints(Steward.forTests(ForTestsTest.SCORES));
        assertThatThrownBy(() -> endpoints.register(Mixed.class, league -> List.of()))
                .hasMessage("Mixed.fixtures: has @Stale and @StaleAfter: keep @Stale only (@Stale(after = ..., on = ...))");
    }
}
