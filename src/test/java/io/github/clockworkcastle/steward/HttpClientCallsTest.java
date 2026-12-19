package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * StewardEndpoints, the Java HttpClient way, without Spring Boot, as the docs show it: a {@code @Spends} interface, the
 * app's own class sending through {@code AllowanceHttpClient}, given to {@code endpoints.register(api, client)}.
 */
class HttpClientCallsTest {

    HttpScoresCalls.Api api;
    Steward steward;
    ScoresApi.Store store;
    StewardEndpoints endpoints;
    ScoresCalls scores;

    @BeforeEach
    void open() {
        api = new HttpScoresCalls.Api("587");
        steward = new Steward(List.of(Fixtures.SCORES), new MemoryAllowanceStore(), Clock.fixed(Fixtures.TEN_AM, ZoneOffset.UTC));
        store = new ScoresApi.Store();
        endpoints = new StewardEndpoints(steward, ScoresApi.rules(new ScoresApi.Settings(store), store));
        HttpClient http = new AllowanceHttpClient(HttpClient.newHttpClient(), steward, "scores-api", 1);
        scores = endpoints.register(ScoresCalls.class, new HttpScoresCalls(http, api.url()));
    }

    @AfterEach
    void close() {
        api.close();
    }

    @Test
    void aCallIsSentCountedOnceSavedAndNoted() {
        assertThat(scores.fixtures("PL")).containsExactly("PL game");

        assertThat(api.requests.get()).as("sent once").isEqualTo(1);
        assertThat(steward.balance("scores-api").remaining()).as("the API's count, not counted again").isEqualTo(587);
        assertThat(steward.balance("scores-api").fromApi()).isTrue();
        assertThat(store.saved).as("saved").containsKey("PL");
        assertThat(steward.plan().add(endpoints.calls(ScoresCalls::fixtures)).due()).as("noted: PL isn't due")
                .extracting(c -> c.args().arg("league")).containsExactly("ELC", "FAC");
    }

    @Test
    void whileFreshItsReadNotSent() {
        endpoints.call(ScoresCalls::fixtures, "PL").read(() -> store.saved.get("PL"));
        endpoints.call(ScoresCalls::fixtures, "PL").read(() -> store.saved.get("PL"));

        assertThat(api.requests.get()).isEqualTo(1);
    }
}
