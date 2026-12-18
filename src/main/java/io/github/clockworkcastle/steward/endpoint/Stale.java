package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import io.github.clockworkcastle.steward.StewardAction;

/**
 * When this endpoint's saved data goes stale, so its calls are due again: once it's {@code after} old, when one of the
 * {@code on} actions happens (published, or run to the end) for the call's values, or both (due when either says so).
 * With neither, and no stale-after rule in the configuration, every call is due.
 * <pre>
 * &#64;Stale(after = "6h")                                   // a duration (30m, 6h, 1d, PT6H) or "forever"
 * &#64;Stale(on = GameFinished.class)                        // the calls whose values match the action's fields, by name
 * &#64;Stale(after = "7d", on = NewSeason.class)             // whichever comes first
 * &#64;Stale(on = GameFinished.class, now = true)            // fetched straight away, within the allowance
 * </pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Stale {

    /** How old the data may get: "6h", "30m", "1d", "PT6H" or "forever" ("": no age limit). */
    String after() default "";

    /** The actions that make it stale; a field holding several values matches each, one with no fields every call. */
    Class<? extends StewardAction>[] on() default {};

    /** Fetch the matching calls as soon as an {@code on} action happens, instead of when they're next needed. */
    boolean now() default false;
}
