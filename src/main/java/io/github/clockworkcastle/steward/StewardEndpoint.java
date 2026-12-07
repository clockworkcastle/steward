package io.github.clockworkcastle.steward;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.annotation.Selector;

/**
 * {@code /actuator/steward}: every allowance now (left, spent, the reset, warnings), and
 * {@code /actuator/steward/{resource}} for one. Read-only. A Spring Boot app with Actuator gets it from
 * StewardAutoConfiguration; like any endpoint, it's served over the web only once the app exposes it
 * ({@code management.endpoints.web.exposure.include: steward}).
 */
@Endpoint(id = "steward")
public class StewardEndpoint {

    private final Steward steward;
    private final Map<String, Breakdown> breakdowns = new LinkedHashMap<>();

    public StewardEndpoint(Steward steward) {
        this(steward, List.of());
    }

    /** With the app's breakdowns, for {@code /actuator/steward/{api}/{action}}; two for one action fail at start. */
    public StewardEndpoint(Steward steward, List<Breakdown> breakdowns) {
        this.steward = steward;
        for (Breakdown b : breakdowns) {
            String key = b.action().resource() + "/" + b.action().name();
            if (this.breakdowns.putIfAbsent(key, b) != null) {
                throw new IllegalStateException("Two breakdowns for \"" + b.action().name() + "\" on " + b.action().resource());
            }
        }
    }

    @ReadOperation
    public List<Steward.Balance> allowances() {
        return steward.balances();
    }

    @ReadOperation
    public Steward.Balance allowance(@Selector String resource) {
        return steward.balance(resource);
    }

    /** The calls one action on this API would make (its Breakdown bean), or 404 when it has none. */
    @ReadOperation
    public Breakdown.Answer breakdown(@Selector String resource, @Selector String action) {
        Breakdown b = breakdowns.get(resource + "/" + action);
        return b == null ? null : b.answer(steward);
    }
}
