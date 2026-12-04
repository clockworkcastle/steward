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
public class StewardEndpoint {

    private final Steward steward;

    public StewardEndpoint(Steward steward) {
        this.steward = steward;
    }

    @ReadOperation
    public List<Steward.Now> allowances() {
        return steward.all();
    }

    @ReadOperation
    public Steward.Now allowance(@Selector String resource) {
        return steward.now(resource);
    }
}
