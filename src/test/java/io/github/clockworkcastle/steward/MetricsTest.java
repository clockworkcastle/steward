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
        Steward steward = new Steward(List.of(ActionsTest.TRAINS), new MemoryAllowanceStore(),
                Clock.fixed(ActionsTest.TEN_AM, ZoneOffset.UTC));
        MeterRegistry registry = new SimpleMeterRegistry();
        new StewardMetrics(steward).bindTo(registry);

        steward.spent("trains-api", 900);                                              // 100 left, 50 of them spare
        assertThatThrownBy(() -> steward.check("trains-api", 60, Priority.NORMAL)).isInstanceOf(Steward.Refused.class);

        assertThat(registry.get("steward.left").tag("resource", "trains-api").gauge().value()).isEqualTo(100);
        assertThat(registry.get("steward.spent").tag("resource", "trains-api").gauge().value()).isEqualTo(900);
        assertThat(registry.get("steward.limit").tag("resource", "trains-api").gauge().value()).isEqualTo(1000);
        assertThat(registry.get("steward.available").tags("resource", "trains-api", "priority", "normal").gauge().value()).isEqualTo(50);
        assertThat(registry.get("steward.available").tags("resource", "trains-api", "priority", "essential").gauge().value()).isEqualTo(100);
        assertThat(registry.get("steward.refused").tag("resource", "trains-api").functionCounter().count()).isEqualTo(1);
        assertThat(registry.get("steward.warnings").tag("resource", "trains-api").gauge().value()).isEqualTo(1);   // in memory, not checked yet
    }
}
