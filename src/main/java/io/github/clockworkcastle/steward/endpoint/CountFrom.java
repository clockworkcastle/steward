package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Where a response says the API's remaining count, when no headers do (a vendor's SDK that shows it):
 * {@code @CountFrom("#response.usage().remaining()")}. Steward's count follows it, and the call's real cost is learnt.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CountFrom {

    /** An expression over {@code #response} (and the call's arguments) giving the API's remaining count. */
    String value();
}
