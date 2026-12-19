package io.github.clockworkcastle.steward;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The endpoint call running now, if any (StewardEndpoints): its declared cost, which AllowanceInterceptor counts until the
 * API's headers say otherwise, and its name, so calls through a group's client outside its interface can be noted.
 * No Spring types here: AllowanceInterceptor loads it in any app.
 */
final class Declared {

    static final ScopedValue<Long> COST = ScopedValue.newInstance();
    static final ScopedValue<String> CALL = ScopedValue.newInstance();
    /** An endpoint call or one-off call running now: a guard it goes through counts it (and sets this), and leaves pacing to it. */
    static final ScopedValue<AtomicBoolean> GUARDED = ScopedValue.newInstance();

    private Declared() {
    }

    /** Notes the call running now as counted, so the endpoint call or one-off call around it doesn't count it again. */
    static void counted() {
        if (GUARDED.isBound()) {
            GUARDED.get().set(true);
        }
    }

    /** The endpoint's declared cost, or the interceptor's own. */
    static long cost(long otherwise) {
        return COST.isBound() ? COST.get() : otherwise;
    }
}
