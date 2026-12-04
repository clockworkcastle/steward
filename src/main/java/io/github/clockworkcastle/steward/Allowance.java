package io.github.clockworkcastle.steward;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;

/**
 * An outside API's allowance (a bean of the app's, like ApiKey): how many calls or credits a period gives, and how many
 * to keep spare. Steward keeps the app within it.
 */
public interface Allowance {

    /** Its id, the same as its ApiKey's, e.g. "weather-api". */
    String api();

    /** Its name on the page, e.g. "Example Weather API". */
    String label();

    /** What it counts: "calls" or "credits". */
    default String unit() {
        return "calls";
    }

    /** How many a period gives, e.g. 1000. */
    long limit();

    /** How often it starts again. */
    Period period();

    /** Kept spare: never spent by ordinary calls (e.g. 50 for live use). */
    default long reserve() {
        return 0;
    }

    /** When an allowance starts again (UTC), unless the API says otherwise. */
    enum Period {
        DAY, MONTH;

        /** The next start after this time. */
        public Instant next(Instant now) {
            LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
            return this == DAY ? today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
                    : YearMonth.from(today).plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
    }
}
