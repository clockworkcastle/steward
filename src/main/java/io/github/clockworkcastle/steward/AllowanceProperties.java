package io.github.clockworkcastle.steward;

import java.time.Duration;
import java.util.List;

/**
 * An allowance in the app's configuration, under {@code steward.allowances.<name>}: no class needed. Only
 * {@code limit} and {@code period} are required. Every option a bean has can be set here; only a usage check that
 * needs something from outside configuration (a key kept in the app's database, say) needs a bean.
 * <pre>
 * steward:
 *   allowances:
 *     scores-api:
 *       label: Football Scores API
 *       limit: 1000              # the fallback until the API says its own
 *       period: day              # or month
 *       reserve: 50
 *       headers: x-ratelimit     # or ietf, ietf-structured, none; or remaining-header, limit-header, used-header, cost-header
 *       reset-header: x-calls-reset    # its own header saying when it starts again ...
 *       reset-format: epoch-seconds    # ... as epoch-seconds, seconds-from-now or iso-8601
 *       pace: 10/minute          # or 2/second
 *       pace-wait: 5s            # refused rather than waiting longer for a slot
 *       used-up-status: 401      # a response that means used up (default 429) ...
 *       used-up-retry-after: 0s  # ... when its Retry-After is further away than this (default 60s; 0s: any)
 *       usage-url: https://api.football-scores.example/usage   # its usage endpoint, read with its headers
 *       usage-cost: 0            # what a usage check costs
 *       ask-above: 0.1           # ask the person before work costing more than 10% of what's left (0: always)
 *       mode: pooled             # one allowance for everyone (default: individual)
 *       per-user-limit: 50       # pooled: each person's ceiling ...
 *       per-user-period: day     # ... a day (default: the allowance's period)
 *       fetch:                   # when a call is due again (overriding its own), first match wins
 *         - path: /fixtures/**   # an endpoint's, by path
 *           stale-after: 6h        # a duration, or forever
 *         - call: ScoresCalls.squad   # an interface the app implements, by method
 *       stale-if-low: 24h        # only the reserve left: a due read uses what's saved up to this old
 * </pre>
 */
public record AllowanceProperties(String label, String unit, Long limit, Allowance.Period period, Long reserve,
                                  Double optionalFloor, String headers, String leftHeader, String limitHeader,
                                  String usedHeader, String costHeader, Charges charges, String pace, Duration recheckAfter,
                                  Double askAbove, Allowance.Mode mode, Long perUserLimit, Allowance.Period perUserPeriod,
                                  String resetHeader, String resetFormat, Duration paceWait, Integer usedUpStatus,
                                  Duration usedUpRetryAfter, String usageUrl, Long usageCost, String remainingHeader,
                                  List<FetchRule> fetch, Duration staleIfLow) {

    /**
     * When calls are due again, overriding their own: an endpoint's by path pattern, or a call defined by hand's by
     * name ({@code call}: an interface the app implements, {@code ScoresCalls.squad}); stale after a duration ("6h") or "forever".
     */
    public record FetchRule(String path, String staleAfter, String call) {
    }
}
