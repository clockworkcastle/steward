package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * What one call or action costs, when it's known before: {@code @Cost(1)}, on a method, on an interface (every method
 * without its own) or on an action class. Times the items of each {@link CostEach} parameter or field. Without it, an
 * endpoint's cost is learnt from the API's headers (1 until then). Either way, the API's headers are read after each
 * call, and Steward warns when they disagree with it.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Cost {
    /** The cost of one call, before any {@link CostEach}. */
    long value();
}
