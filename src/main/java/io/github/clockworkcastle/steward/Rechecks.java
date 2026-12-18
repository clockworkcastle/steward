package io.github.clockworkcastle.steward;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * Asks an allowance's usage check again when the API's own number is old (StewardAllowance.recheckAfter), just before Steward
 * decides something: at most once per re-check time, one at a time, and never under Steward's lock (the check may call
 * the API). Also asked at once at start-up (catchUp) and when the API refuses a call. A check that fails leaves
 * Steward's own count, is logged, and Steward warns.
 */
final class Rechecks {

    private static final class State {
        final AtomicBoolean asking = new AtomicBoolean();
        volatile Instant tried;
        volatile boolean failed;
    }

    private final Steward steward;
    private final Clock clock;
    private final Map<String, State> states = new ConcurrentHashMap<>();

    Rechecks(Steward steward, Clock clock) {
        this.steward = steward;
        this.clock = clock;
    }

    /** Asks if the API last said its number (heard; null: never) longer ago than the re-check time, and not tried since. */
    void ifOld(StewardAllowance a, Instant heard) {
        Duration after = a.recheckAfter();
        if (after == null || after.isZero() || after.isNegative()) {
            return;
        }
        Instant now = clock.instant();
        State s = state(a);
        if (heard != null && Duration.between(heard, now).compareTo(after) < 0
                || s.tried != null && Duration.between(s.tried, now).compareTo(after) < 0) {
            return;
        }
        ask(a, s);
    }

    /** Asks now (the API refused a call): whether the check said what's left. */
    boolean askNow(StewardAllowance a) {
        return ask(a, state(a));
    }

    boolean failed(String resource) {
        State s = states.get(resource);
        return s != null && s.failed;
    }

    private boolean ask(StewardAllowance a, State s) {
        if (!s.asking.compareAndSet(false, true)) {
            return false;                                  // another thread is asking: decide on what's known
        }
        try {
            s.tried = clock.instant();
            StewardAllowance.Count c = a.usage();
            s.failed = false;
            if (c == null) {
                return false;                              // no usage check
            }
            steward.checked(a, c);
            return c.remaining() != null;
        } catch (RuntimeException e) {
            s.failed = true;
            System.getLogger(Steward.class.getName()).log(System.Logger.Level.WARNING,
                    "Couldn't read " + a.resource() + "'s usage: " + e.getClass().getSimpleName());
            return false;
        } finally {
            s.asking.set(false);
        }
    }

    private State state(StewardAllowance a) {
        return states.computeIfAbsent(a.resource(), k -> new State());
    }

    /**
     * The API refused a call because the allowance is used up: nothing was spent, and the count is put right from its
     * headers if it has them, else from the usage check if there is one, else by sending nothing until the Retry-After
     * or the reset. Not under Steward's lock: the usage check may call the API.
     */
    void refusedByApi(StewardAllowance a, Function<String, String> header, Long retryAfterSeconds) {
        if (Headers.number(Headers.value(header, a.headers().remaining())) != null) {
            steward.rateLimited(a.resource(), header);       // its own count: taken as it is
            return;
        }
        if (askNow(a)) {
            return;                                          // the usage check said
        }
        steward.usedUpUntil(a, retryAfterSeconds != null ? clock.instant().plusSeconds(retryAfterSeconds) : null);
    }
}
