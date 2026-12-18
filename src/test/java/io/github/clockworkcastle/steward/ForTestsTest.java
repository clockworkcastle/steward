package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

/** clearer-endpoints: Steward.forTests has heard the API's count, so optional work runs as in a running app. */
class ForTestsTest {

    static final StewardAllowance SCORES = new StewardAllowance() {
        public String resource() { return "scores-api"; }
        public long limit() { return 1000; }
        public Period period() { return Period.DAY; }
    };

    @Test
    void optionalWorkRuns() {
        Steward steward = Steward.forTests(SCORES);
        steward.spend("scores-api").priority(Priority.OPTIONAL).run(() -> "GET /results/PL");
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(999);
    }

    @Test
    void aNewStewardInMemoryWaitsForTheCount() {
        Steward steward = new Steward(List.of(SCORES), new MemoryAllowanceStore());
        assertThatThrownBy(() -> steward.spend("scores-api").priority(Priority.OPTIONAL).run(() -> "GET /results/PL"))
                .isInstanceOf(Steward.Refused.class)
                .hasMessageContaining("it waits for the API's count after a restart");
    }
}
