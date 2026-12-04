package io.github.clockworkcastle.steward;

/**
 * Where an API says its numbers in its answers' headers (null: it doesn't say that). Ready-made for the common
 * conventions; an app names its own for anything else. The app declares them, beside its vendor code.
 */
public record Headers(String left, String limit, String reset, Reset resetIs, String cost) {

    /** How an API gives the time it starts again. */
    public enum Reset {
        /** Seconds since 1970 (e.g. GitHub's X-RateLimit-Reset). */
        EPOCH_SECONDS,
        /** Seconds from now (the IETF RateLimit-Reset). */
        SECONDS_FROM_NOW,
        /** An ISO-8601 time. */
        ISO_8601
    }

    /** Says nothing in its headers: Steward counts the declared cost per call. */
    public static final Headers NONE = new Headers(null, null, null, null, null);

    /** X-RateLimit-Remaining, -Limit and -Reset (seconds since 1970). */
    public static final Headers X_RATELIMIT = new Headers("X-RateLimit-Remaining", "X-RateLimit-Limit", "X-RateLimit-Reset",
            Reset.EPOCH_SECONDS, null);

    /** The IETF's RateLimit-Remaining, -Limit and -Reset (seconds from now). */
    public static final Headers IETF = new Headers("RateLimit-Remaining", "RateLimit-Limit", "RateLimit-Reset",
            Reset.SECONDS_FROM_NOW, null);

    /** Its own name for what's left; add the rest with the with... methods. */
    public static Headers left(String header) {
        return new Headers(header, null, null, null, null);
    }

    public Headers withLimit(String header) {
        return new Headers(left, header, reset, resetIs, cost);
    }

    public Headers withReset(String header, Reset as) {
        return new Headers(left, limit, header, as, cost);
    }

    /** The header giving what this one call cost (e.g. x-requests-last). */
    public Headers withCost(String header) {
        return new Headers(left, limit, reset, resetIs, header);
    }

    /** Says anything at all. */
    public boolean any() {
        return left != null || limit != null || reset != null || cost != null;
    }
}
