package io.github.clockworkcastle.steward;

/**
 * The endpoint call (or call defined by hand) running now, if any (Endpoints): its declared cost, which AllowanceInterceptor counts until the
 * API's headers say otherwise, and its name, so calls through a group's client outside its interface can be noted.
 * No Spring types here: AllowanceInterceptor loads it in any app.
 */
final class Declared {

    static final ScopedValue<Long> COST = ScopedValue.newInstance();
    static final ScopedValue<String> CALL = ScopedValue.newInstance();
    /** A call defined by hand running now: a guard it goes through counts it (and sets this), and leaves pacing to it. */
    static final ScopedValue<java.util.concurrent.atomic.AtomicBoolean> GUARDED = ScopedValue.newInstance();

    private Declared() {
    }

    /** The endpoint's declared cost, or the interceptor's own. */
    static long cost(long otherwise) {
        return COST.isBound() ? COST.get() : otherwise;
    }
}
