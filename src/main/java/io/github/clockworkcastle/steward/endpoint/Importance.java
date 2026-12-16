package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import io.github.clockworkcastle.steward.Priority;

/**
 * How important an endpoint's calls are: the {@link Priority} they run at, such as {@code @Importance(Priority.OPTIONAL)}
 * for a backfill. Without it, a call runs at its caller's priority ({@code Steward.at}), else NORMAL.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Importance {

    Priority value();
}
