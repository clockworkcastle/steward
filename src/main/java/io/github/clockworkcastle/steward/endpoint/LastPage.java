package io.github.clockworkcastle.steward.endpoint;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.Collection;
import java.util.Map;

/**
 * Whether a page was the last ({@link Pages}). {@code A} is the call ({@code StewardEndpoints.Args}, its values by
 * parameter name: {@code args.arg("league")}), a record whose fields Steward fills from the parameters of the same
 * names (such as {@code record League(String league)}), or {@code Void}. Most paged APIs need none of their own:
 * {@link WhenEmpty} or {@link WhenShort}.
 */
@FunctionalInterface
public interface LastPage<R, A> {

    boolean last(R response, A args);

    /** The last page has no items. */
    final class WhenEmpty implements LastPage<Object, Void> {
        @Override
        public boolean last(Object response, Void args) {
            return items(response) == 0;
        }
    }

    /**
     * The last page has fewer items than a full one: {@code @Pages(size = 100, until = LastPage.WhenShort.class)}.
     * Steward compares the items with {@code size}; it saves a call for the empty page that {@link WhenEmpty} needs.
     */
    final class WhenShort implements LastPage<Object, Void> {
        @Override
        public boolean last(Object response, Void args) {
            throw new IllegalStateException("LastPage.WhenShort is read through @Pages(size): Steward compares the page's items with it");
        }
    }

    /**
     * How many items a page holds: a list's or an array's size; in a map (JSON read as a map), its first list value's
     * ({@code {"data": [...], "pagination": {...}}}); in a record, its first list component's. Nothing: 0.
     */
    static long items(Object response) {
        if (response == null) {
            return 0;
        }
        Long n = size(response);
        if (n != null) {
            return n;
        }
        if (response instanceof Map<?, ?> m) {
            for (Object v : m.values()) {
                Long inner = size(v);
                if (inner != null) {
                    return inner;
                }
            }
            return 0;
        }
        if (response.getClass().isRecord()) {
            for (RecordComponent rc : response.getClass().getRecordComponents()) {
                try {
                    Method read = rc.getAccessor();
                    read.trySetAccessible();                     // a record of the app's own, not public
                    Long inner = size(read.invoke(response));
                    if (inner != null) {
                        return inner;
                    }
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Couldn't read " + rc.getName() + " of " + response.getClass().getSimpleName(), e);
                }
            }
            return 0;
        }
        throw new IllegalStateException("No list found in a " + response.getClass().getSimpleName()
                + " page: write a LastPage of your own for it");
    }

    private static Long size(Object v) {
        if (v instanceof Collection<?> c) {
            return (long) c.size();
        }
        if (v != null && v.getClass().isArray()) {
            return (long) Array.getLength(v);
        }
        return null;
    }
}
