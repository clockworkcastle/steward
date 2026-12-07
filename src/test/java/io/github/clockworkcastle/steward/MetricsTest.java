package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** Steward's numbers as Micrometer meters, per API: for a dashboard to chart and alert on. */
class MetricsTest {

    @Test
    void itsNumbersAreMeters() {
        Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore(),
                Clock.fixed(ActionsTest.TEN_AM, ZoneOffset.UTC));
        MeterRegistry registry = new SimpleMeterRegistry();
        new StewardMetrics(steward).bindTo(registry);

        steward.spent("scores-api", 900);                                              // 100 left, 50 of them spare
        assertThatThrownBy(() -> steward.check("scores-api", 60, Priority.NORMAL)).isInstanceOf(Steward.Refused.class);

        assertThat(registry.get("steward.remaining").tag("resource", "scores-api").gauge().value()).isEqualTo(100);
        assertThat(registry.get("steward.left").tag("resource", "scores-api").gauge().value()).isEqualTo(100);   // until 1.0
        assertThat(registry.get("steward.spent").tag("resource", "scores-api").gauge().value()).isEqualTo(900);
        assertThat(registry.get("steward.limit").tag("resource", "scores-api").gauge().value()).isEqualTo(1000);
        assertThat(registry.get("steward.available").tags("resource", "scores-api", "priority", "normal").gauge().value()).isEqualTo(50);
        assertThat(registry.get("steward.available").tags("resource", "scores-api", "priority", "essential").gauge().value()).isEqualTo(100);
        assertThat(registry.get("steward.refused").tag("resource", "scores-api").functionCounter().count()).isEqualTo(1);
        assertThat(registry.get("steward.warnings").tag("resource", "scores-api").gauge().value()).isEqualTo(2);   // in memory, not checked yet; and 900 by 10:00 runs out early (0.6)
    }
}
