package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * One call per value of a parameter: {@code @ForEach(param = "league", values = "@settings.leagues()")} makes
 * fixtures(PL), fixtures(ELC), fixtures(FAC). The values are a SpEL expression over the app's beans, read each time
 * they're needed, so a changed setting changes the calls.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ForEach {

    /** The parameter's name (its @PathVariable or @RequestParam name, else the Java name). */
    String param();

    /** SpEL giving a collection or array of values, such as {@code "@settings.leagues()"}. */
    String values();

    /**
     * SpEL giving the most calls there can be while the values aren't known yet (they're empty because another call
     * hasn't run): counted as "up to" that many. Empty: no calls while there are no values.
     */
    String atMost() default "";

    /** The method of the same interface whose call makes the values known: a plan runs it first. */
    String after() default "";
}
