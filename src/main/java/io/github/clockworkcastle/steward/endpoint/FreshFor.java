package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * How long this endpoint's data stays fresh once fetched: a call isn't due again until then. A duration such as
 * {@code "6h"}, {@code "30m"}, {@code "1d"} or {@code "PT6H"}, or {@code "forever"}. An allowance's {@code fetch} rule
 * for the endpoint's path, if it has one, overrides it (so it can be changed without a rebuild). Without either, every
 * call is due.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface FreshFor {

    /** "6h", "30m", "1d", "PT6H" or "forever". */
    String value();
}
