package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * On an action class: a run holds its likely cost while it runs ({@code steward.run}), so other work can't spend what
 * it's counting on; it spends from its hold, and what's left is released when it ends. For work that mustn't stop half
 * way, such as following a match.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Reserved {
}
