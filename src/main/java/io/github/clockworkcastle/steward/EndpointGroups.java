package io.github.clockworkcastle.steward;

import java.util.Set;

import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;

/**
 * Spring Boot's HTTP service groups for StewardEndpoints: a group named like an allowance has its calls counted, and its
 * interfaces' calls known. Kept apart from StewardEndpoints, so an app with no spring-web can use StewardEndpoints for interfaces it
 * implements itself.
 */
final class EndpointGroups {

    private EndpointGroups() {
    }

    /** An HTTP service group's client: counted for its allowance, if it has one, and its interfaces' calls known. */
    static void configure(StewardEndpoints endpoints, String group, Set<Class<?>> types, RestClient.Builder builder) {
        Steward steward = endpoints.steward;
        try {
            steward.allowance(group);
        } catch (IllegalArgumentException notAnAllowance) {
            return;                                             // a group with no allowance of its name: left alone
        }
        types.forEach(t -> endpoints.group(t, group));
        AllowanceInterceptor counting = new AllowanceInterceptor(steward, group, 1);
        builder.requestInterceptor((ClientHttpRequestInterceptor) (request, body, execution) -> {
            if (!Declared.CALL.isBound()) {
                endpoints.noteOutside(group, types);
            }
            return counting.intercept(request, body, execution);
        });
    }
}
