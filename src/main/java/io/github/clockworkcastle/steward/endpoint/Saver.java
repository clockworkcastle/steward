package io.github.clockworkcastle.steward.endpoint;

/**
 * Saves a call's response ({@link SaveWith}). {@code A} is a record whose fields Steward fills from the call's
 * parameters of the same names (such as {@code record League(String league)}), or {@code Void}.
 */
public interface Saver<R, A> {

    void save(R response, A args);

    /** Whether what was saved is still there (false: due again). Default: trust the fetch log. */
    default boolean has(A args) {
        return true;
    }
}
