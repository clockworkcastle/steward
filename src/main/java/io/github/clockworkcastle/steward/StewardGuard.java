package io.github.clockworkcastle.steward;

/**
 * Steward 0.1's name for {@link AllowanceInterceptor}: works exactly the same.
 *
 * @deprecated since 0.2.0, for removal in 1.0: use {@link AllowanceInterceptor}.
 */
@Deprecated(since = "0.2.0", forRemoval = true)
public class StewardGuard extends AllowanceInterceptor {

    public StewardGuard(Steward steward, String resource, long cost) {
        super(steward, resource, cost);
    }
}
