package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

/** A number and its unit read as a person writes them: "1 call needed", not "1 calls needed". */
class UnitsTest {

    @Test
    void oneIsSingular() {
        assertThat(Units.of(1, "calls")).isEqualTo("1 call");
        assertThat(Units.of(1, "credits")).isEqualTo("1 credit");
        assertThat(Units.of(0, "calls")).isEqualTo("0 calls");
        assertThat(Units.of(2, "credits")).isEqualTo("2 credits");
    }

    @Test
    void aRefusalOfOneCallSaysCall() {
        Steward steward = new Steward(List.of(Fixtures.SCORES), new MemoryAllowanceStore(), Clock.fixed(Fixtures.TEN_AM, ZoneOffset.UTC));
        steward.said("scores-api", 0L, 1000L, null);

        assertThat(steward.estimate("scores-api", 1).text()).isEqualTo("1 call needed, 0 remaining until it resets");
    }
}
