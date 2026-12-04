package io.github.clockworkcastle.steward;

/**
 * Which answers an API charges for, when it doesn't say in its headers (when it does, its numbers win). Some APIs
 * charge every call; some don't charge errors, or answers with nothing in them.
 */
public enum Charges {
    /** Every answer counts (the default). */
    ALWAYS,
    /** Error answers (4xx, 5xx) are free. */
    NOT_FOR_ERRORS,
    /** Empty answers (204 No Content, or no body) are free. */
    NOT_FOR_EMPTY,
    /** Only a successful answer with something in it counts. */
    ONLY_WITH_DATA;

    /** Whether an answer with this status, empty or not, is free. */
    public boolean free(int status, boolean empty) {
        boolean error = status >= 400;
        return switch (this) {
            case ALWAYS -> false;
            case NOT_FOR_ERRORS -> error;
            case NOT_FOR_EMPTY -> empty;
            case ONLY_WITH_DATA -> error || empty;
        };
    }
}
