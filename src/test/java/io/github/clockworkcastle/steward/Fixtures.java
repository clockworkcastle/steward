package io.github.clockworkcastle.steward;

import java.time.Instant;

/** The allowances the tests share: the Football Scores API, as in the README. */
final class Fixtures {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");

    /** 1,000 calls a day, 50 kept spare, optional work stops below 30%; says its numbers in X-RateLimit headers. */
    static final StewardAllowance SCORES = new StewardAllowance() {
        public String resource() { return "scores-api"; }
        public String label() { return "Football Scores API"; }
        public long limit() { return 1000; }
        public Period period() { return Period.DAY; }
        public long reserve() { return 50; }
        public Headers headers() { return Headers.X_RATELIMIT; }
    };

    /** The same allowance from an API that says nothing in its answers: Steward counts each call. */
    static final StewardAllowance QUIET_SCORES = new StewardAllowance() {
        public String resource() { return "scores-api"; }
        public String label() { return "Football Scores API"; }
        public long limit() { return 1000; }
        public Period period() { return Period.DAY; }
        public long reserve() { return 50; }
    };

    private Fixtures() {
    }
}
