package io.github.clockworkcastle.steward;

/**
 * Where an API says its numbers in its answers' headers (null: it doesn't say that). Ready-made for the common
 * conventions; an app names its own for anything else. The app declares them, beside its vendor code.
 * <p>A name may pick a parameter of a structured header's first item: {@code "RateLimit;r"} reads 15 from
 * {@code RateLimit: "default";r=15;t=23}.
 * <p>Name the headers that give the <b>allowance</b> (a day's or a month's), not a per-minute rate limit's: Steward
 * warns when they look like a rate limit's (their reset keeps coming round within the hour).
 */
public record Headers(String remaining, String limit, String reset, Reset resetIs, String cost, String used) {

    /** Without a "used" header (0.1's form). */
    public Headers(String remaining, String limit, String reset, Reset resetIs, String cost) {
        this(remaining, limit, reset, resetIs, cost, null);
    }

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

    /** RateLimit-Remaining, -Limit and -Reset (seconds from now), as in the IETF's earlier drafts. */
    public static final Headers IETF = new Headers("RateLimit-Remaining", "RateLimit-Limit", "RateLimit-Reset",
            Reset.SECONDS_FROM_NOW, null);

    /**
     * The IETF's current draft: {@code RateLimit: "default";r=15;t=23} (r remaining, t seconds to the reset) and
     * {@code RateLimit-Policy: "default";q=100;w=86400} (q the limit); the first policy when there are several.
     */
    public static final Headers IETF_STRUCTURED = new Headers("RateLimit;r", "RateLimit-Policy;q", "RateLimit;t",
            Reset.SECONDS_FROM_NOW, null);

    /** Its own name for what's remaining; add the rest with the with... methods. */
    public static Headers remaining(String header) {
        return new Headers(header, null, null, null, null);
    }

    /** @deprecated use remaining(header) (until 1.0) */
    @Deprecated
    public static Headers left(String header) {
        return remaining(header);
    }

    /** @deprecated use remaining() (until 1.0) */
    @Deprecated
    public String left() {
        return remaining;
    }

    public Headers withLimit(String header) {
        return new Headers(remaining, header, reset, resetIs, cost, used);
    }

    public Headers withReset(String header, Reset as) {
        return new Headers(remaining, limit, header, as, cost, used);
    }

    /** The header giving what this one call cost (e.g. x-requests-last). */
    public Headers withCost(String header) {
        return new Headers(remaining, limit, reset, resetIs, header, used);
    }

    /**
     * The header giving what's been used this period (e.g. x-requests-used), for an API that says what's remaining
     * and used but not its limit: the limit is then remaining + used.
     */
    public Headers withUsed(String header) {
        return new Headers(remaining, limit, reset, resetIs, cost, header);
    }

    /** A header's value; "Name;key" is the key parameter of a structured header's first item. */
    static String value(java.util.function.Function<String, String> header, String name) {
        if (name == null) {
            return null;
        }
        int semi = name.indexOf(';');
        if (semi < 0) {
            return header.apply(name);
        }
        String value = header.apply(name.substring(0, semi));
        return value == null ? null : parameter(value, name.substring(semi + 1));
    }

    /** A parameter of a structured header's first item: r is 15 in {@code "default";r=15;t=23}. */
    static String parameter(String value, String key) {
        for (String part : value.split(",", 2)[0].split(";")) {
            String p = part.trim();
            if (p.startsWith(key + "=")) {
                return p.substring(key.length() + 1).replace("\"", "").trim();
            }
        }
        return null;
    }

    /** When it starts again, from a reset header as the API gives it (null for none or nonsense). */
    static java.time.Instant resetOf(String v, Reset as, java.time.Instant now) {
        if (v == null || v.isBlank() || as == null) {
            return null;
        }
        try {
            return switch (as) {
                case EPOCH_SECONDS -> java.time.Instant.ofEpochSecond(Long.parseLong(v.trim()));
                case SECONDS_FROM_NOW -> now.plusSeconds(Long.parseLong(v.trim()));
                case ISO_8601 -> java.time.Instant.parse(v.trim());
            };
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A Retry-After in seconds from now: a number of seconds, or an HTTP date (null for none or nonsense). */
    static Long retryAfterSeconds(String v, java.time.Instant now) {
        Long seconds = number(v);
        if (seconds != null || v == null || v.isBlank()) {
            return seconds;
        }
        try {
            java.time.Instant at = java.time.ZonedDateTime.parse(v.trim(), java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            return Math.max(0, java.time.Duration.between(now, at).toSeconds());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A whole number, or null for none or nonsense. */
    static Long number(String v) {
        try {
            return v == null || v.isBlank() ? null : Long.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Says anything at all. */
    public boolean any() {
        return remaining != null || limit != null || reset != null || cost != null || used != null;
    }
}
