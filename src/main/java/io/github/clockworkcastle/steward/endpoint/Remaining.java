package io.github.clockworkcastle.steward.endpoint;

/** The API's remaining count as a response shows it ({@link CountFrom}); null when it doesn't say. */
@FunctionalInterface
public interface Remaining<R> {
    Long remaining(R response);
}
