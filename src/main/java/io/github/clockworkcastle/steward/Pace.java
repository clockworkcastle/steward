package io.github.clockworkcastle.steward;

import java.time.Duration;

/**
 * How fast an API lets you call it, for an API with a speed limit too (e.g. 10 calls a minute as well as 1,000 a day).
 * Calls past the pace wait for the next free slot; one that would wait longer than {@code longestWait} is refused
 * instead. A simple sliding window: for anything fancier, use a rate limiter (e.g. Resilience4j) beside Steward.
 */
public record Pace(int calls, Duration per, Duration longestWait) {

    /** No speed limit (the default). */
    public static final Pace NONE = new Pace(0, Duration.ZERO, Duration.ZERO);

    /** So many calls a second, waiting up to 10 seconds for a slot. */
    public static Pace perSecond(int calls) {
        return new Pace(calls, Duration.ofSeconds(1), Duration.ofSeconds(10));
    }

    /** So many calls a minute, waiting up to a minute for a slot. */
    public static Pace perMinute(int calls) {
        return new Pace(calls, Duration.ofMinutes(1), Duration.ofMinutes(1));
    }

    /** Refuses instead of waiting longer than this. */
    public Pace waitingAtMost(Duration wait) {
        return new Pace(calls, per, wait);
    }

    /** Whether there's a pace to keep. */
    public boolean any() {
        return calls > 0;
    }

    /** e.g. "10 calls a minute". */
    public String text() {
        String window = per.equals(Duration.ofSeconds(1)) ? "a second" : per.equals(Duration.ofMinutes(1)) ? "a minute"
                : "every " + per.toSeconds() + " s";
        return Units.of(calls, "calls") + " " + window;
    }
}
