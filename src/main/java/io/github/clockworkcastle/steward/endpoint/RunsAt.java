package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import io.github.clockworkcastle.steward.Priority;

/**
 * The priority an endpoint's calls (or an action class's runs) run at: {@code @RunsAt(Priority.OPTIONAL)} for a
 * backfill, or {@code @RunsAt(OPTIONAL)} with {@code import static io.github.clockworkcastle.steward.Priority.OPTIONAL}.
 * Without it, a call runs at its caller's priority ({@code Steward.at}), else NORMAL.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RunsAt {
    Priority value();
}
