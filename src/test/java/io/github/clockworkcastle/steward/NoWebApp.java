package io.github.clockworkcastle.steward;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.StaleAfter;
import io.github.clockworkcastle.steward.endpoint.StewardApi;

/**
 * An app without Spring Boot or Spring's web library, using endpoints the Vendor SDK way, as the docs show it: run by
 * NoWebTest in a class loader that holds Steward, this class, and only spring-expression, spring-tx and what they need.
 */
public final class NoWebApp {

    private NoWebApp() {
    }

    @StewardApi("scores-api")
    public interface Calls {
        @ForEach(Leagues.class)
        @StaleAfter("6h")
        String fixtures(String league);
    }

    /** The app's own class, calling a made-up SDK and saving what it answers, with the fetch. */
    public static final class Sdk implements Calls {
        public int calls;
        private final Store store;
        Sdk(Store store) { this.store = store; }
        public String fixtures(String league) {
            calls++;
            String answer = league + " game";
            Endpoints.save(() -> store.put(league, answer));
            return answer;
        }
    }

    /** The leagues: made by Steward with its no-argument constructor, as nothing registers one. */
    public static final class Leagues implements io.github.clockworkcastle.steward.endpoint.Values {
        public java.util.Collection<?> values() { return List.of("PL", "ELC"); }
    }

    public static final class Store {
        public final Map<String, String> saved = new LinkedHashMap<>();
        public void put(String league, String fixtures) { saved.put(league, fixtures); }
    }

    /** Registers the SDK's class, calls it once, and plans the rest: what's remaining, calls, saved, still due. */
    public static long[] run() {
        Allowance scores = new Allowance() {
            public String resource() { return "scores-api"; }
            public long limit() { return 1000; }
            public Period period() { return Period.DAY; }
        };
        Clock tenAm = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);
        Steward steward = new Steward(List.of(scores), new MemoryAllowanceStore(), tenAm);
        Store store = new Store();
        Endpoints endpoints = new Endpoints(steward);

        Sdk sdk = new Sdk(store);
        Calls calls = endpoints.register(Calls.class, sdk);           // the allowance from @StewardApi
        calls.fixtures("PL");
        long due = steward.plan().add(endpoints.calls(Calls::fixtures)).due().size();

        new AllowanceHttpClient(HttpClient.newHttpClient(), steward, "scores-api", 1);   // the Java HttpClient way loads too
        return new long[] { steward.balance("scores-api").remaining(), sdk.calls, store.saved.size(), due };
    }
}
