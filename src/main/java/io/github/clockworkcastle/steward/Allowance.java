package io.github.clockworkcastle.steward;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;

/**
 * A limited API's allowance, as a bean of the app's: its calls or credits. How many a period gives, how many to keep
 * spare, and how its provider counts. Steward keeps the app within it.
 */
public interface Allowance {

    /** Its name, used everywhere else to point at it, e.g. "scores-api" or "football-db". */
    String resource();

    /** Its name on the page, e.g. "Football Scores API". */
    default String label() {
        return resource();
    }

    /** What it counts: "calls" or "credits". */
    default String unit() {
        return "calls";
    }

    /** How many a period gives, e.g. 1000: the fallback until the API says its own limit (its headers or usage check). */
    long limit();

    /** How often it starts again. */
    Period period();

    /** Kept spare: only essential calls may spend it (e.g. 50 for what a decision depends on). */
    default long reserve() {
        return 0;
    }

    /** A {@link #staleAfter()} key naming an endpoint with no path (an interface the app implements): {@code "call:ScoresCalls.squad"}. */
    String CALL_RULE = "call:";

    /**
     * When calls are due again, overriding their own, first match wins: an endpoint's by path pattern ("/fixtures/**"
     * stale after 6 hours), one with no path by its name ("call:ScoresCalls.squad"). Default: none.
     */
    default Map<String, Duration> staleAfter() {
        return Map.of();
    }

    /** When only the reserve is left, a due read uses what's saved up to this old rather than refusing (default: never). */
    default Duration staleIfLow() {
        return null;
    }

    /** Optional calls stop once less than this share of the limit is left (default 0.3: 30%). */
    default double optionalFloor() {
        return 0.3;
    }

    /** Where the API says its numbers in its answers (default: it doesn't; the declared cost is counted). */
    default Headers headers() {
        return Headers.NONE;
    }

    /** How fast the API lets you call it, if it has a speed limit too (default: none). */
    default Pace pace() {
        return Pace.NONE;
    }

    /** Which answers it charges for, when its headers don't say (default: every answer). */
    default Charges charges() {
        return Charges.ALWAYS;
    }

    /**
     * The API's own count from its usage endpoint, for an API that has one (default: none). Steward asks at start-up
     * when it doesn't know (kept in memory), when the API refuses a call, when its number is older than recheckAfter(),
     * and on steward.catchUp(resource). Make the call without the guard: a
     * usage check is usually free, and the guard would count it.
     */
    default Count usage() {
        return null;
    }

    /**
     * How long the API's own number is trusted before the usage check is asked again (default 15 minutes;
     * Duration.ZERO: never). Asked only just before a decision (a call, an estimate, how many more fit), at most once
     * per this time, and never while answers keep bringing the API's number: so only after a quiet spell, or for an
     * API whose answers don't say.
     */
    default Duration recheckAfter() {
        return Duration.ofMinutes(15);
    }

    /**
     * Before work, ask the person first when it costs more than this share of what's left at its priority (default
     * 0.1: 10%; 0 asks every time). It's also asked when the work doesn't fit, or would cross a priority's line (Offer).
     */
    default double askAbove() {
        return 0.1;
    }

    /** What one usage check costs, counted each time it's asked (default 0: most usage endpoints are free). */
    default long usageCost() {
        return 0;
    }

    /**
     * Whether an answer means the API refused the call because the allowance is used up (then it isn't counted, and
     * Steward puts its count right). Default: a 429 whose Retry-After is more than a minute away; a shorter or missing
     * one is a speed limit's. An API that answers differently names it, e.g. {@code status == 401}.
     */
    default boolean usedUp(int status, Long retryAfterSeconds) {
        return status == 429 && retryAfterSeconds != null && retryAfterSeconds > 60;
    }

    /**
     * Whose allowance it is: INDIVIDUAL (the default: one person's or one app's, as before 0.5) or POOLED (one
     * allowance everyone draws from: a hosted app's one key). Who each call is for: Steward.as.
     */
    default Mode mode() {
        return Mode.INDIVIDUAL;
    }

    /** A pooled allowance's ceiling per person and its own period, e.g. 50 a day (null: none). Not a ration: the pool wins. */
    default PerUser perUser() {
        return null;
    }

    /** Whose allowance it is. */
    enum Mode {
        /** One person's or one app's own key. */
        INDIVIDUAL,
        /** One allowance shared by everyone, with an optional ceiling per person. */
        POOLED
    }

    /** At most {@code limit} per person each {@code period} (a ceiling, never more than the pool can give). */
    record PerUser(long limit, Period period) {
    }

    /** What an API says about its allowance (null: it doesn't say that). */
    record Count(Long remaining, Long limit, Instant resetsAt) {

        /** @deprecated use remaining() (until 1.0) */
        @Deprecated
        public Long left() {
            return remaining;
        }
    }

    /** When an allowance starts again (UTC), unless the API says otherwise. */
    enum Period {
        DAY, MONTH;

        /** Roughly how long a period is (for "use it or lose it"). */
        public Duration length() {
            return this == DAY ? Duration.ofDays(1) : Duration.ofDays(30);
        }

        /** The next start after this time. */
        public Instant next(Instant now) {
            LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
            return this == DAY ? today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
                    : YearMonth.from(today).plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
    }
}
