package io.github.clockworkcastle.steward.endpoint;

import java.util.OptionalLong;

/**
 * How many pages a call is expected to take, from what the app knows ({@link Pages}): a season's results already saved
 * need only the newest page. {@code A} is a record whose fields Steward fills from the call's parameters of the same
 * names (such as {@code record League(String league)}), or {@code Void}. Empty: not known, so Steward goes by what it
 * has learnt, else counts {@code atMost} ("up to").
 */
@FunctionalInterface
public interface ExpectedPages<A> {

    OptionalLong pages(A args);

    /** No expectation (the default): learnt, else atMost. */
    final class None implements ExpectedPages<Void> {
        @Override
        public OptionalLong pages(Void args) {
            return OptionalLong.empty();
        }
    }
}
