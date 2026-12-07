package io.github.clockworkcastle.steward;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Map;

/**
 * Freshness that needs logic, asked before the allowance's fresh-for rules: a past season never changes, so
 * {@code (endpoint, args) -> pastSeason(args.get("season")) ? FOREVER : null}. Null: use the rules. In Spring Boot,
 * declare it as a bean; elsewhere, {@code endpoints.use(policy)}.
 */
@FunctionalInterface
public interface FreshnessPolicy {

    /** Never due again once fetched. */
    Duration FOREVER = Duration.ofSeconds(Long.MAX_VALUE, 999_999_999);

    /** How long a call stays fresh (null: as the rules say). */
    Duration freshFor(Method endpoint, Map<String, Object> args);
}
