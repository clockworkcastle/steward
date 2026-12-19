package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.Held;

/** A run inside another (an endpoint call inside an action): what it spends counts towards both. */
class NestedRunsTest {

    @Spends("scores-api") @Cost(2)
    record Refresh() implements StewardAction {}

    @Spends("scores-api") @Cost(3) @Held
    record HeldRefresh() implements StewardAction {}

    @Spends("scores-api")
    interface ScoresSdk {                                             // stands in for a vendor's SDK
        List<String> fixtures(String league);
    }

    @Test
    void anEndpointCallInsideARunCountsTowardsThatRunToo() {
        MemoryAllowanceStore saved = new MemoryAllowanceStore();
        Steward steward = new Steward(List.of(ForTestsTest.SCORES), saved);
        ScoresSdk sdk = new StewardEndpoints(steward).register(ScoresSdk.class, league -> List.of("Arsenal v Leeds"));

        steward.run(new Refresh(), () -> { sdk.fixtures("PL"); sdk.fixtures("BL1"); return null; });

        assertThat(saved.recentRuns("scores-api", "refresh", "", 10)).as("both calls, in the refresh around them").containsExactly(2L);
        assertThat(saved.recentRuns("scores-api", "ScoresSdk.fixtures", "", 10)).as("and each in its own run").containsExactly(1L, 1L);
        assertThat(steward.balance("scores-api").remaining()).as("each call counted once").isEqualTo(998);
    }

    @Test
    void aHeldRunsHoldDoesntStopTheCallsInsideIt() {
        Steward steward = new Steward(List.of(ForTestsTest.SCORES), new MemoryAllowanceStore());
        steward.hooks().said("scores-api", 3L, 1000L, null);           // 3 remaining: the held refresh holds all 3
        ScoresSdk sdk = new StewardEndpoints(steward).register(ScoresSdk.class, league -> List.of("Arsenal v Leeds"));

        List<String> got = steward.run(new HeldRefresh(), () -> sdk.fixtures("PL")).result();

        assertThat(got).containsExactly("Arsenal v Leeds");
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(2);
    }
}
