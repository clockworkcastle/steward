package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * How this endpoint's calls read in a list of calls (a breakdown, the web API's calls): its values' names and
 * {@code what} ("Premier League · results"), what it's for, and the parameter whose value's name it's grouped under.
 * Names come from the app's {@code CallNames}, else the values as they are. Plain words: no expressions.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Describe {

    /** What the call fetches: "results". */
    String what() default "";

    /** What it's for: "scores for form and the model". */
    String why() default "";

    /** The parameter it's grouped by: "league". */
    String group() default "";

    /** Why a call isn't due, in the app's words: "saved under 6 hours ago" (else Steward's: "fetched 2 h ago"). */
    String notDue() default "";
}
