package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The cost multiplies by this parameter's (or action field's) items: a collection's size, an array's length, a
 * comma-separated text's parts, a number's value. {@code odds(String sport, @CostEach String markets)} with @Cost(1)
 * costs 2 for "h2h,totals". Several multiply together.
 */
@Target({ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.FIELD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CostEach {
}
