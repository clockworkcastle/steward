package io.github.clockworkcastle.steward;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;

/**
 * One call of an endpoint, with its values: {@code endpoints.call(ScoresApi::squad, 64)}. Ask it whether it's due,
 * fetch it if it is, or read your saved data after fetching it first when needed. It holds no state of its own, so
 * make one wherever you need it.
 * <pre>
 * endpoints.call(ScoresApi::squad, 64).fetchIfDue();                        // true: it was due, and is fetched and saved
 * endpoints.call(ScoresApi::fixtures, "PL").read(() -&gt; fixtures.findByLeague("PL"));
 * endpoints.call(ScoresApi::squad, 65).due();                               // due: never fetched
 * </pre>
 */
public final class EndpointCall {

    /** Whether the call is due, how old what was saved is (null: never fetched), and why, in words ("never fetched"). */
    public record Due(boolean due, Duration age, String why) {
        @Override
        public String toString() {
            return (due ? "due: " : "not due: ") + why;
        }
    }

    private final StewardEndpoints endpoints;
    private final Endpoint endpoint;
    private final Object[] args;       // all its arguments, as Steward makes the call

    /** The call these arguments make (all of them, as Steward lists them), as a handle. */
    static EndpointCall of(StewardEndpoints endpoints, Endpoint endpoint, Object[] args) {
        return new EndpointCall(endpoints, endpoint, args, true);
    }

    /** The call with these values given (the rest filled as Steward's own calls are). */
    EndpointCall(StewardEndpoints endpoints, Endpoint endpoint, Object[] given) {
        this(endpoints, endpoint, endpoints.full(endpoint, given), true);
    }

    private EndpointCall(StewardEndpoints endpoints, Endpoint endpoint, Object[] args, boolean all) {
        this.endpoints = endpoints;
        this.endpoint = endpoint;
        this.args = args;
    }

    /**
     * Fetches, saves and logs the call if it's due; true if it did. Not due, or inside {@link StewardEndpoints#savedOnly}:
     * false, with no call. Due but the allowance can't take it: {@link Steward.Refused}.
     */
    public boolean fetchIfDue() {
        if (Fetches.SAVED_ONLY.isBound() || !endpoints.state(endpoint, args, null).due()) {
            return false;
        }
        endpoints.fetch(endpoint, args);
        return true;
    }

    /** Fetches, saves and logs the call now, whatever its age: a Refresh button for one call. */
    public void fetch() {
        endpoints.fetch(endpoint, args);
    }

    /** Your data, after fetching the call first if it's due: {@code read(() -> fixtures.findByLeague("PL"))}. */
    public <T> T read(Supplier<T> reader) {
        return endpoints.readNow(endpoint, args, null, reader).value();
    }

    /** The same, stale after this long this time (a match day: 10 minutes). */
    public <T> T read(Duration staleAfter, Supplier<T> reader) {
        return endpoints.readNow(endpoint, args, staleAfter, reader).value();
    }

    /** The same, with how old it is and whether it fetched or is stale: "updated 2 hours ago". */
    public <T> StewardEndpoints.Read<T> readWithInfo(Supplier<T> reader) {
        return endpoints.readNow(endpoint, args, null, reader);
    }

    /** Whether it's due now, and why ("never fetched", "fetched 8 days ago", "GameFinished since it was fetched"). */
    public Due due() {
        StewardEndpoints.State s = endpoints.state(endpoint, args, null);
        return new Due(s.due(), s.age(), s.why());
    }

    /** Its values by parameter name: {@code args().text("league")}. */
    public StewardEndpoints.Args args() {
        return new StewardEndpoints.Args(endpoint.name, endpoint.argMap(args));
    }

    /** Due now: the next read or plan fetches it (you know the data changed). */
    public void evict() {
        endpoints.evict(endpoint, args);
    }

    /**
     * When it was fetched before Steward knew of it (your app's own markers): noted only if Steward has no fetch for it
     * yet, so moving an app onto endpoints doesn't fetch everything again. Makes no call.
     */
    public void fetchedBefore(Instant at) {
        endpoints.fetchedBefore(endpoint, args, at);
    }

    @Override
    public String toString() {
        return endpoint.name + endpoint.argMap(args);
    }
}
