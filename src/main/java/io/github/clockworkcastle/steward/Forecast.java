package io.github.clockworkcastle.steward;

import java.time.Instant;

/**
 * At the rate spent so far this period: when the allowance would run out (null: it lasts, or it's too early to tell:
 * under a tenth of the period gone), what the period would spend in all, and its limit. From Steward.forecast.
 */
public record Forecast(Instant runsOutAt, long projected, long limit) {
}
