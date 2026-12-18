package io.github.clockworkcastle.steward;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

/**
 * One call made without an interface, such as a vendor SDK's method: checked before it runs, counted after.
 * {@code steward.call("scores-api").cost(2).run(() -> sdk.odds("ev-1"))}. A call that throws spends nothing. Made
 * through Steward's wrapped HttpClient or RestClient, it's counted there, from the API's headers, not twice.
 * To define calls once, with stale-after, saving and plans, describe them as an interface (StewardEndpoints).
 */
public final class CallBuilder {

    private final Steward steward;
    private final String resource;
    private final long cost;
    private final Long most;
    private final Priority importance;

    CallBuilder(Steward steward, String resource, long cost, Long most, Priority importance) {
        this.steward = steward;
        this.resource = resource;
        this.cost = cost;
        this.most = most;
        this.importance = importance;
    }

    /** What the call costs (default 1). */
    public CallBuilder cost(long cost) {
        return new CallBuilder(steward, resource, cost, most, importance);
    }

    /** The most it may cost, checked before it runs, when only its response says what it cost: see {@link #run(Supplier, ToLongFunction)}. */
    public CallBuilder costAtMost(long most) {
        return new CallBuilder(steward, resource, cost, most, importance);
    }

    /** How important it is: the priority it runs at (default: the caller's, else NORMAL). */
    public CallBuilder importance(Priority importance) {
        return new CallBuilder(steward, resource, cost, most, importance);
    }

    /** Runs the call, if the allowance can take it, then counts it. */
    public <T> T run(Supplier<T> call) {
        return run(call, null);
    }

    /** Runs the call, checked at {@link #costAtMost}, then counts what {@code costFrom} says its response cost (0 for an empty one, say). */
    public <T> T run(Supplier<T> call, ToLongFunction<? super T> costFrom) {
        if (costFrom != null && most == null) {
            throw new IllegalStateException("A cost from the response needs costAtMost(...) first: what it's checked against before it runs");
        }
        Priority p = importance != null ? importance : Steward.priority();
        steward.check(resource, costFrom != null ? most : cost, p);
        steward.pace(resource);
        AtomicBoolean guarded = new AtomicBoolean();
        T answer = ScopedValue.where(Declared.GUARDED, guarded).call(() -> importance != null ? Steward.at(importance, call) : call.get());
        if (!guarded.get()) {
            steward.spent(resource, costFrom != null ? costFrom.applyAsLong(answer) : cost);
        }
        return answer;
    }
}
