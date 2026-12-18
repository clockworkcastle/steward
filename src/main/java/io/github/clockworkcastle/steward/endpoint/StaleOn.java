package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import io.github.clockworkcastle.steward.StewardAction;

/**
 * @deprecated {@code @Stale(on = GameFinished.class)}: removed in 0.15.
 * <p>
 * This endpoint's data goes stale when one of these actions happens (published, or run to the end): its calls whose
 * parameters match the action's fields, by name, are due again. A field holding several values matches each; an action
 * with no fields matches every call. With {@code now = true} they're fetched straight away, within the allowance and
 * at the endpoint's priority. Beside {@code @StaleAfter}: due when either says so.
 * <pre>
 * &#64;StaleOn(GameFinished.class)                      // due again next time it's needed
 * &#64;StaleOn(value = GameFinished.class, now = true)  // fetched straight away
 * </pre>
 */
@Deprecated(since = "0.14", forRemoval = true)
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface StaleOn {

    /** The actions that make it stale. */
    Class<? extends StewardAction>[] value();

    /** Fetch the matching calls straight away, instead of when they're next needed. */
    boolean now() default false;
}
