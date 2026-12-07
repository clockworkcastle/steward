package io.github.clockworkcastle.steward;

import java.util.Locale;

import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.binder.MeterBinder;

/**
 * Steward's numbers as Micrometer meters, tagged with the API, for a dashboard (Grafana...) to chart and alert on:
 * steward.left, steward.spent, steward.limit, steward.available (per priority), steward.warnings and the counter
 * steward.refused. A Spring Boot app with Micrometer gets them from StewardAutoConfiguration.
 */
public class StewardMetrics implements MeterBinder {

    private final Steward steward;

    public StewardMetrics(Steward steward) {
        this.steward = steward;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        for (Steward.Balance n : steward.balances()) {
            String resource = n.resource();
            Tags tags = Tags.of("resource", resource);
            Gauge.builder("steward.remaining", steward, s -> s.balance(resource).remaining()).tags(tags).baseUnit(n.unit())
                    .description("What's remaining this period").register(registry);
            Gauge.builder("steward.left", steward, s -> s.balance(resource).remaining()).tags(tags).baseUnit(n.unit())
                    .description("Deprecated until 1.0: steward.remaining").register(registry);
            Gauge.builder("steward.spent", steward, s -> s.balance(resource).spent()).tags(tags).baseUnit(n.unit())
                    .description("What's been spent this period").register(registry);
            Gauge.builder("steward.limit", steward, s -> s.balance(resource).limit()).tags(tags).baseUnit(n.unit())
                    .description("What a period gives").register(registry);
            for (Priority p : Priority.values()) {
                Gauge.builder("steward.available", steward, s -> s.available(resource, p))
                        .tags(tags.and("priority", p.name().toLowerCase(Locale.ROOT))).baseUnit(n.unit())
                        .description("What work at this priority may still spend").register(registry);
            }
            Gauge.builder("steward.warnings", steward, s -> s.balance(resource).warnings().size()).tags(tags)
                    .description("Warnings: Steward's numbers and the API's disagree").register(registry);
            FunctionCounter.builder("steward.refused", steward, s -> s.refusals(resource)).tags(tags)
                    .description("Calls refused: the allowance couldn't take them, or too fast").register(registry);
        }
    }
}
