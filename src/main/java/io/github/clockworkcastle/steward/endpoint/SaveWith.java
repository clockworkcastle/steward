package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Where a call's response goes: after a successful call Steward runs this, then notes the call as fetched, together;
 * a save that fails notes nothing and leaves the call due. SpEL with the response ({@code #response}) and the call's
 * arguments by name, such as {@code "@fixtures.saveAll(#response)"} or {@code "@squadSaver.save(#id, #response)"}.
 * Steward never maps or keeps the data itself: table rows, a cache, a file, it's the app's choice.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SaveWith {

    /** SpEL that saves {@code #response}. */
    String value();

    /** SpEL over the call's arguments saying whether what was saved is still there (false: due again). Empty: trust the log. */
    String has() default "";
}
