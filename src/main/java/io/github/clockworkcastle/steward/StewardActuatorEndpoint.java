package io.github.clockworkcastle.steward;

import java.util.List;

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
class StewardActuatorEndpoint {

    private final Steward steward;
    private final StewardActions actions;

    public StewardActuatorEndpoint(Steward steward) {
        this(steward, List.of());
    }

    /** With the app's calls lists, for {@code /actuator/steward/{api}/{action}}; two for one action fail at start. */
    public StewardActuatorEndpoint(Steward steward, List<? extends Calls> breakdowns) {
        this(steward, StewardActions.of(steward, breakdowns));
    }

    /** With the app's actions and calls lists, as Steward's web API has them. */
    public StewardActuatorEndpoint(Steward steward, StewardActions actions) {
        this.steward = steward;
        this.actions = actions;
    }

    @ReadOperation
    public List<Steward.Balance> allowances() {
        return steward.all();
    }

    @ReadOperation
    public Steward.Balance allowance(@Selector String resource) {
        return steward.balance(resource);
    }

    /** The calls one action on this API would make (its Calls bean), or 404 when it has none. */
    @ReadOperation
    public AnswersJson.Breakdown breakdown(@Selector String resource, @Selector String action) {
        Calls b = actions.callsOn(resource, action);
        return b == null ? null : AnswersJson.Breakdown.of(b.breakdown(steward));
    }
}
