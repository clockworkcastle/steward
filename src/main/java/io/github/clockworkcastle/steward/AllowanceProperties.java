package io.github.clockworkcastle.steward;

import java.time.Duration;

/**
 * An allowance in the app's configuration, under {@code steward.allowances.<name>}: no class needed. Only
 * {@code limit} and {@code period} are required. A usage check needs code, so an allowance with one is a bean.
 * <pre>
 * steward:
 *   allowances:
 *     scores-api:
 *       label: Football Scores API
 *       limit: 1000              # the fallback until the API says its own
 *       period: day              # or month
 *       reserve: 50
 *       headers: x-ratelimit     # or ietf, ietf-structured, none; or left-header, limit-header, used-header, cost-header
 *       pace: 10/minute          # or 2/second
 *       ask-above: 0.1           # ask the person before work costing more than 10% of what's left (0: always)
 *       mode: pooled             # one allowance for everyone (default: individual)
 *       per-user-limit: 50       # pooled: each person's ceiling ...
 *       per-user-period: day     # ... a day (default: the allowance's period)
 * </pre>
 */
public record AllowanceProperties(String label, String unit, Long limit, Allowance.Period period, Long reserve,
                                  Double optionalFloor, String headers, String leftHeader, String limitHeader,
                                  String usedHeader, String costHeader, Charges charges, String pace, Duration recheckAfter,
                                  Double askAbove, Allowance.Mode mode, Long perUserLimit, Allowance.Period perUserPeriod) {
}
