package io.github.clockworkcastle.steward;

import java.time.Instant;
import java.util.function.Function;

/**
 * What a client adapter or a test tells Steward: {@code steward.hooks()}. Steward's own {@code AllowanceInterceptor},
 * {@code AllowanceHttpClient} and endpoints use these; an app needs them only to write an adapter for another HTTP
 * client, or to set the count in a test ({@code hooks().said("scores-api", 52L, 1000L, null)}).
 */
public final class Hooks {

    private final Steward steward;

    Hooks(Steward steward) {
        this.steward = steward;
    }

    /** Refuses (Steward.Refused) a call the allowance can't take now, at the current priority. */
    public void check(String resource, long cost) {
        steward.check(resource, cost);
    }

    /** The same, at this priority. */
    public void check(String resource, long cost, Priority priority) {
        steward.check(resource, cost, priority);
    }

    /** Waits for a free slot, if the API has a speed limit. */
    public void pace(String resource) {
        steward.pace(resource);
    }

    /**
     * Records what a call spent (for calls whose cost is known only once they've answered). Inside an endpoint call or
     * {@code spend(...).run(...)}, that call counts as counted: it isn't counted again.
     */
    public void spent(String resource, long cost) {
        steward.spent(resource, cost);
        Declared.counted();
    }

    /** What the API itself said (null: it didn't say that): its count wins over Steward's. */
    public void said(String resource, Long remaining, Long limit, Instant resetsAt) {
        steward.said(resource, remaining, limit, resetsAt);
    }

    /**
     * A response to a call declared to cost {@code declared}: its headers read as the allowance says, its real cost and
     * what's left recorded, anything that doesn't add up noted. Call it for every response, errors included. Like
     * {@link #spent}, it marks the call around it as counted.
     */
    public void answered(String resource, Function<String, String> header, long declared) {
        steward.answered(resource, header, declared);
        Declared.counted();
    }

    /** The API refused a call (its allowance used up): what it says is left, and when to try again. */
    public void refusedByApi(String resource, Function<String, String> header, Long retryAfterSeconds) {
        steward.refusedByApi(resource, header, retryAfterSeconds);
    }

    /** The API said too fast (a 429 for speed, not the allowance). */
    public void rateLimited(String resource, Function<String, String> header) {
        steward.rateLimited(resource, header);
    }

    /** Asks the API's usage check now, if it has one. A failure is logged and warned, never thrown. */
    public void catchUp(String resource) {
        steward.catchUp(resource);
    }

    /** Catches up every API whose spending isn't known yet (Spring Boot does this at start-up). */
    public void catchUp() {
        steward.catchUp();
    }

    /** A response's usage: what it spent and the allowance now. */
    public Steward.Usage usage(String resource, long spent) {
        return steward.usage(resource, spent);
    }

    /** Calls refused on an API since the app started (the allowance couldn't take them, or too fast). */
    public long refusals(String resource) {
        return steward.refusals(resource);
    }
}
