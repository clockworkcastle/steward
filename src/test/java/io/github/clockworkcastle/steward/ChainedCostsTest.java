package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.OnActionsApi.GameFinished;
import io.github.clockworkcastle.steward.OnActionsApi.LiveRefresh;

/** typed-actions: an estimate counts what an action sets off straight away (@StaleOn now), not what only goes stale. */
class ChainedCostsTest {

    Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore());
    StewardEndpoints endpoints = new StewardEndpoints(steward, OnActionsApi.rules());
    OnActionsApi api = endpoints.register(OnActionsApi.class, new OnActionsApi.Sdk());

    @Test
    void aFreeActionThatSetsOffAFetchIsntFree() {
        // scorers(league): now (1 call); results, squad, table: only stale (0 now)
        assertThat(steward.plan().add(new GameFinished("PL", 5512, List.of(64L, 65L))).estimate().cost()).isEqualTo(1);
    }

    @Test
    void aCostedOnePlusWhatItSetsOff() {
        assertThat(steward.plan().add(new LiveRefresh(42, "PL")).estimate().cost()).isEqualTo(3);   // 2 + stats(42)
    }

    @Test
    void theConfirmationShowsIt() {
        steward.said("scores-api", 900L, 1000L, null);
        Confirmation c = StewardActions.of(steward, List.of(), List.of(), List.of(LiveRefresh.class)).confirmation(new LiveRefresh(42, "PL"));
        assertThat(c.choices().get(0).text()).isEqualTo("3 calls · fits · 847 to spare");
    }
}
