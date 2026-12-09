package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import io.github.clockworkcastle.steward.endpoint.StewardApi;

/** An interface the app implements itself (a vendor SDK's calls): everything an HTTP interface has, no records. */
class AnnotatedCallsTest {

    static Allowance scores(Map<String, Duration> rules) {
        return new Allowance() {
            public String resource() { return "scores-api"; }
            public long limit() { return 950; }
            public Period period() { return Period.DAY; }
            public Map<String, Duration> staleAfter() { return rules; }
        };
    }

    EndpointsTest.Moving clock;
    Steward steward;
    Endpoints endpoints;
    ScoresCalls.Sdk sdk;
    ScoresCalls scores;
    ScoresApi.Store store;

    @BeforeEach
    void open() {
        open(Map.of());
    }

    void open(Map<String, Duration> rules) {
        clock = new EndpointsTest.Moving();
        steward = new Steward(List.of(scores(rules)), new MemoryAllowanceStore(), clock);
        steward.spent("scores-api", 48);                                     // 902 to spend
        store = new ScoresApi.Store();
        endpoints = new Endpoints(steward, Map.of("settings", new ScoresApi.Settings(store), "store", store));
        sdk = new ScoresCalls.Sdk();
        scores = endpoints.register(ScoresCalls.class, sdk);                 // the allowance from @StewardApi
    }

    long left() {
        return steward.balance("scores-api").remaining();
    }

    @Test
    void calledThroughTheAppsClass() {
        scores.odds("ev-1", List.of("h2h", "totals"), List.of("uk"));
        assertThat(sdk.calls).isEqualTo(1);
        assertThat(left()).as("2 markets × 1 region").isEqualTo(900);
        assertThat(steward.saved.readFetch("scores-api", "ScoresCalls.odds(ev-1, h2h+totals, uk)")).isPresent();
    }

    @Test
    void anotherMarketIsAnotherCall() {
        scores.odds("ev-1", List.of("h2h", "totals"), List.of("uk"));
        endpoints.read(ScoresCalls::odds, "ev-1", List.of("h2h", "totals"), List.of("uk"), () -> null);
        assertThat(sdk.calls).as("the same: not stale yet").isEqualTo(1);
        endpoints.read(ScoresCalls::odds, "ev-1", List.of("h2h"), List.of("uk"), () -> null);
        assertThat(sdk.calls).as("another market: due").isEqualTo(2);
    }

    @Test
    void plansOfItsCalls() {
        scores.fixtures("PL");
        assertThat(store.saved).containsKey("PL");
        assertThat(steward.plan().add(endpoints.calls(ScoresCalls::fixtures)).estimate().text())
                .isEqualTo("2 calls · 901 remaining · fits 450 times");
        assertThat(steward.plan().add(endpoints.calls(ScoresCalls::fixtures)).run().result()).isEqualTo(2);
    }

    @Test
    void pages() {
        var settings = new ScoresApi.Settings(store);
        settings.leagues = List.of("PL");
        endpoints = new Endpoints(steward, Map.of("settings", settings, "store", store));
        scores = endpoints.register(ScoresCalls.class, sdk, "scores-api");
        assertThat(steward.plan().add(endpoints.calls(ScoresCalls::results)).estimate().text())
                .isEqualTo("up to 5 calls · 902 remaining · fits 180 times");
        assertThat(steward.plan().add(endpoints.calls(ScoresCalls::results)).run().spent()).isEqualTo(2);
    }

    @Test
    void aRuleByNameOverridesItsOwn() {
        open(Map.of("call:ScoresCalls.fixtures", Duration.ofHours(6)));
        endpoints.read(ScoresCalls::fixtures, "PL", () -> null);
        clock.now = EndpointsTest.TEN_AM.plus(Duration.ofHours(2));
        endpoints.read(ScoresCalls::fixtures, "PL", () -> null);
        assertThat(sdk.calls).as("the rule's 6h, not its own 1h").isEqualTo(1);
    }

    @Test
    void whatAnSdkShowsOfTheApisCount() {
        steward.said("scores-api", 590L, null, null);
        for (int i = 0; i < 3; i++) {
            scores.usage();
        }
        assertThat(left()).as("the API's count").isEqualTo(581);
        assertThat(steward.balance("scores-api").warnings()).extracting(Steward.Warning::text)
                .anyMatch(t -> t.contains("\"ScoresCalls.usage\" costs about 3"));
    }

    /** An interface whose class sends its requests through Steward's wrapped client. */
    @StewardApi("scores-api")
    public interface HttpCalls {
        String fixtures(String league);
    }

    @Test
    void throughAWrappedClientItsCountedOnce() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1)).build();
        server.expect(requestTo("https://api.test/fixtures/PL")).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        HttpCalls calls = endpoints.register(HttpCalls.class,
                league -> client.get().uri("/fixtures/{l}", league).retrieve().body(String.class), "scores-api");
        calls.fixtures("PL");
        assertThat(left()).isEqualTo(901);
        server.verify();
    }

    interface Unmarked {
        String fixtures(String league);
    }

    @Test
    void anUnmarkedInterfaceNeedsItsAllowanceNamed() {
        assertThatThrownBy(() -> endpoints.register(Unmarked.class, league -> "[]"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unmarked isn't marked @StewardApi: mark it, or name its allowance: "
                        + "register(api, client, \"scores-api\")");
    }
}
