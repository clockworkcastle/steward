package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import io.github.clockworkcastle.steward.Priority;

/** The priority an endpoint's calls run at (default NORMAL): {@code @At(Priority.OPTIONAL)} for a backfill. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface At {

    Priority value();
}
