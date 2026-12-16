package io.github.clockworkcastle.steward;

/**
 * A call's values as people read them, for lists of calls: {@code ("league", "PL") -> "Premier League"}. Null: the
 * value as it is. In Spring Boot, a bean; elsewhere {@code endpoints.useNames(names)}.
 */
@FunctionalInterface
public interface CallNames {

    /** The name for this parameter's value, or null for the value as it is. */
    String name(String param, Object value);

    /** The group a call falls under, from its @Describe group parameter's value ("Playing Sat 20 Dec"): its name by default. */
    default String group(String param, Object value) {
        return name(param, value);
    }
}
