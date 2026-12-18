package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;


/**
 * The priority an endpoint's calls (or an action class's runs) run at, such as {@code @Priority(OPTIONAL)} for a
 * backfill, the level by static import ({@code import static io.github.clockworkcastle.steward.Priority.OPTIONAL}: this
 * annotation and the enum share the name). Without it, a call runs at its caller's priority ({@code Steward.at}), else NORMAL.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Priority {

    io.github.clockworkcastle.steward.Priority value();
}
