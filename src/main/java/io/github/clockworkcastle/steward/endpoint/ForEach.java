package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * One call per value: {@code @ForEach(Leagues.class)} makes fixtures(PL), fixtures(ELC), fixtures(FAC) when
 * {@code Leagues} lists them. The values are read each time they're needed, so a changed setting changes the calls.
 * A record value fills the parameters named like its fields; a plain value fills {@link #param()}, or, without it, the
 * one parameter nothing else fills.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ForEach {
    /** The class that lists the values: a bean in Spring Boot, else registered with {@code endpoints.use(...)}. */
    Class<? extends Values> value();
    /** The parameter a plain value fills. Empty: records fill by name, a plain value the one parameter left. */
    String param() default "";
    /** The method of the same interface whose call makes the values known: a plan runs it first. */
    String after() default "";
}
