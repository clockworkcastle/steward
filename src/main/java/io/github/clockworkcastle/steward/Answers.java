package io.github.clockworkcastle.steward;

import java.util.function.Function;

/**
 * Reads an API's answer for Steward, whichever HTTP client got it (AllowanceInterceptor for Spring's, AllowanceHttpClient
 * for the JDK's): the API's refusals, a speed limit's 429, and otherwise the call's cost and the API's own numbers.
 */
final class Answers {

    private Answers() {
    }

    /**
     * status: the answer's HTTP status; header: a header's value by name, or null; empty: no body (a 204, or
     * Content-Length 0); cost: what the request was declared to cost.
     */
    static void read(Steward steward, String resource, long cost, int status, Function<String, String> header, boolean empty) {
        Long retryAfter = steward.retryAfterSeconds(header.apply("Retry-After"));
        if (steward.usedUp(resource, status, retryAfter)) {
            steward.refusedByApi(resource, header, retryAfter);           // not counted; puts the count right
        } else if (status == 429) {
            steward.rateLimited(resource, header);                       // a speed limit's: nothing spent
        } else {
            boolean free = steward.charges(resource).free(status, empty);
            steward.answered(resource, header, free ? 0 : cost);         // the API's headers still win
        }
    }
}
