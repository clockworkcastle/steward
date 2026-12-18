package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Where a call's response goes, for an interface with no class of the app's (an HTTP interface): after a successful
 * call Steward passes it to the saver, then notes the call as fetched, together; a save that fails notes nothing and
 * leaves the call due. An app's own class saves with {@code StewardEndpoints.save(...)} instead. Steward never maps or keeps
 * the data itself: table rows, a cache, a file, it's the app's choice.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SaveWith {
    /** The saver. */
    @SuppressWarnings("rawtypes")
    Class<? extends Saver> value();
}
