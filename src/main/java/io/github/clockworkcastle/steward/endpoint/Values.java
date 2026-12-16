package io.github.clockworkcastle.steward.endpoint;

import java.util.Collection;
import java.util.OptionalLong;

/**
 * The values {@link ForEach} makes one call for, read each time they're needed: plain values ("PL") or records whose
 * fields fill the parameters of the same names.
 */
public interface Values {

    /** The values now (empty: none, or not known yet). */
    Collection<?> values();

    /** The most there can be while they aren't known yet (an estimate counts "up to" that many). Empty: none then. */
    default OptionalLong atMost() {
        return OptionalLong.empty();
    }
}
