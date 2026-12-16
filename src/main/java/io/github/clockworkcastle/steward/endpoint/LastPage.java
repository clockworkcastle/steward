package io.github.clockworkcastle.steward.endpoint;

/**
 * Whether a page was the last ({@link Pages}). {@code A} is a record whose fields Steward fills from the call's
 * parameters of the same names (such as {@code record League(String league, int page)}), or {@code Void}.
 */
@FunctionalInterface
public interface LastPage<R, A> {
    boolean last(R response, A args);
}
