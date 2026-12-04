package io.github.clockworkcastle.steward;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Guards a method of a Spring bean: each call is checked before it runs (refused when the allowance can't take it at
 * the current priority, and paced) and counted after; a call that throws spends nothing. For anything that isn't an
 * HTTP client: a repository's queries, an email sender, an AI client.
 * <pre>
 * &#64;Spends(resource = "trains-db", cost = 1)
 * List&lt;Departure&gt; departures(String station) { ... }
 * </pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Spends {

    /** The allowance it spends. */
    String resource();

    /** What a call costs (default 1). */
    long cost() default 1;

    /** Its priority, if it has its own (default: none, so the caller's: Steward.at, else NORMAL). */
    Priority[] priority() default {};
}
