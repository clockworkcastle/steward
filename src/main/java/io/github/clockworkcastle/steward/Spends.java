package io.github.clockworkcastle.steward;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * This spends that allowance. On an action class, its runs spend it ({@code @Spends("goal-api") @Cost(1) record
 * Squads() implements StewardAction}); on an interface of an API's calls, each call does ({@code @Spends("goal-api") interface
 * GoalEndpoints}); on a Spring bean's method, each call is checked before it runs (refused when the allowance can't take
 * it at the current priority, and paced) and counted after, a call that throws spending nothing.
 * <pre>
 * &#64;Spends(value = "trains-api", cost = 2)
 * List&lt;Departure&gt; departures(String station) { ... }
 * </pre>
 * {@code cost} and {@code priority} are a method's: a class or interface says its cost with {@code @Cost} (and its
 * priority with {@code @Importance}), and giving them on one stops the start.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Spends {

    /** The allowance it spends: "goal-api". */
    String value();

    /** What a call of this method costs (default 1). A method's only: types take {@code @Cost}. */
    long cost() default 1;

    /** A method's priority, if it has its own (default: none, so the caller's: Steward.at, else NORMAL). Types take {@code @Importance}. */
    Priority[] priority() default {};
}
