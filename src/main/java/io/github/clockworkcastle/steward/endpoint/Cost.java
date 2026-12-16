package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * What one call costs, when it's known before the call: a number ({@code "3"}) or SpEL over the call's arguments
 * ({@code "#markets.size() * #regions.size()"}). Without it, the cost is learnt from the API's headers (1 until then).
 * Either way, the API's headers are read after each call, and Steward warns when they disagree with it.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Cost {

    /** A number, or SpEL over the call's arguments. */
    String value();
}
