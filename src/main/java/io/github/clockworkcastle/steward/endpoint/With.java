package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import java.lang.annotation.Repeatable;

/**
 * A parameter filled the same for every call Steward makes: {@code @With(param = "markets", value = "@settings.markets()")}.
 * SpEL over the app's beans, read each time.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Repeatable(With.All.class)
public @interface With {

    /** The parameter's name. */
    String param();

    /** SpEL giving its value, such as {@code "@settings.markets()"} or {@code "'h2h'"}. */
    String value();

    /** More than one @With on a method. */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @Documented
    @interface All {
        With[] value();
    }
}
