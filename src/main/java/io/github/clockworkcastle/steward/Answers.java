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

    /**
     * An answer to a call that was declared to cost {@code declared}: reads the API's numbers from its headers (as the
     * allowance says where they are), records the call's real cost (the API's cost header, else what was left before
     * less after, else the declared cost) and what's left, and notes anything that doesn't add up. Under Steward's lock.
     */
    static void answered(Steward steward, StewardAllowance a, Function<String, String> header, long declared) {
        answered(steward, a, a.headers(), header, declared);
    }

    /** The same, reading the numbers where {@code h} says (a call defined by hand's countFrom: its own names). */
    static void answered(Steward steward, StewardAllowance a, Headers h, Function<String, String> header, long declared) {
        synchronized (steward) {
            String resource = a.resource();
            Watching watching = steward.watching;
            java.time.Instant now = steward.clock.instant();
            Long left = Headers.number(Headers.value(header, h.remaining())), limit = Headers.number(Headers.value(header, h.limit())), cost = Headers.number(Headers.value(header, h.cost()));
            Long used = Headers.number(Headers.value(header, h.used()));
            if (limit == null && left != null && used != null) {
                limit = left + used;                           // an API that says what's left and used, not its limit
            }
            java.time.Instant reset = Headers.resetOf(Headers.value(header, h.reset()), h.resetIs(), now);
            watching.noteReset(resource, reset, now);
            AllowanceStore.Row before = steward.current(a);
            Watching.Watch w = watching.of(resource);
            boolean heard = left != null || limit != null || cost != null || reset != null;
            w.answersWithoutHeaders = h.any() && !heard ? w.answersWithoutHeaders + 1 : 0;
            long expectedBefore = Steward.leftOf(a, before);
            long real = cost != null ? cost : left != null && before.remaining() != null ? Math.max(0, before.remaining() - left) : declared;
            if (left != null && before.remaining() != null && watching.jumped(a, w, before.remaining(), before.limit(), left, limit, cost != null ? cost : declared)) {
                real = cost != null ? cost : declared;         // the rest wasn't this call
            }
            if (left != null) {
                w.countedSince = 0;
                steward.unsure.remove(resource);
            }
            Watching.remember(w.costs, new long[] {declared, real});
            if (left != null && before.remaining() != null) {
                Watching.remember(w.drops, new long[] {expectedBefore - real, left});
            }
            if (limit != null) {
                w.saidLimit = limit;
            }
            steward.saved.write(resource, new AllowanceStore.Row(limit != null ? limit : before.limit(),
                    left != null ? left : before.remaining() == null ? null : Math.max(0, before.remaining() - real),
                    reset != null ? reset : before.resetsAt(), heard ? now : before.checkedAt(), before.spent() + real));
            steward.counted(resource, real);
        }
    }

    /** What the API itself said (null: it didn't say that): its count wins over ours. Under Steward's lock. */
    static void said(Steward steward, StewardAllowance a, Long remaining, Long limit, java.time.Instant resetsAt) {
        if (remaining == null && limit == null && resetsAt == null) {
            return;
        }
        String resource = a.resource();
        AllowanceStore.Row r = steward.current(a);
        if (limit != null) {
            steward.watching.of(resource).saidLimit = limit;
        }
        if (remaining != null) {
            steward.unsure.remove(resource);
            steward.watching.of(resource).countedSince = 0;
        }
        steward.saved.write(resource, new AllowanceStore.Row(limit != null ? limit : r.limit(), remaining != null ? remaining : r.remaining(),
                resetsAt != null ? resetsAt : r.resetsAt(), steward.clock.instant(), r.spent()));
    }

    /** A speed limit's 429: nothing spent, but what its headers say is still taken. Under Steward's lock. */
    static void rateLimited(Steward steward, StewardAllowance a, Function<String, String> header) {
        Headers h = a.headers();
        java.time.Instant reset = Headers.resetOf(Headers.value(header, h.reset()), h.resetIs(), steward.clock.instant());
        steward.watching.noteReset(a.resource(), reset, steward.clock.instant());
        steward.said(a.resource(), Headers.number(Headers.value(header, h.remaining())), Headers.number(Headers.value(header, h.limit())), reset);
    }
}
