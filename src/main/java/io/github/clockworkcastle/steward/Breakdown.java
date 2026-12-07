package io.github.clockworkcastle.steward;

import java.util.List;
import java.util.function.Supplier;

/**
 * @deprecated renamed {@link Calls} (until 1.0). Its nested types are Calls' ({@code Breakdown.Call} is
 * {@code Calls.Call}).
 */
@Deprecated
public interface Breakdown extends Calls {

    /** @deprecated use Calls.of(action, calls) (until 1.0) */
    @Deprecated
    static Breakdown of(Action action, Supplier<List<Call>> calls) {
        return new Breakdown() {
            @Override public Action action() { return action; }
            @Override public List<Call> calls() { return calls.get(); }
        };
    }
}
