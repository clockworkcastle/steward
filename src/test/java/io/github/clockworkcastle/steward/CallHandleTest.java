package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import org.sqlite.SQLiteDataSource;

/** clearer-endpoints: one handle per call (fetch if due, why it's due, and the same verbs as 0.13's). */
class CallHandleTest {

    @TempDir
    Path tmp;
    EndpointsTest.Moving clock;
    Steward steward;
    StewardEndpoints endpoints;
    ScoresApi api;
    MockRestServiceServer server;
    ScoresApi.Store store;

    @BeforeEach
    void open() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        JdbcAllowanceStore saved = new JdbcAllowanceStore(ds);
        saved.createTable();
        clock = new EndpointsTest.Moving();
        steward = new Steward(List.of(EndpointsTest.SCORES), saved, clock);
        steward.spent("scores-api", 48);                                     // 902 to spend
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.test");
        server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        builder.requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1));
        RestClient client = builder.build();
        store = new ScoresApi.Store();
        endpoints = new StewardEndpoints(steward, ScoresApi.rules(new ScoresApi.Settings(store), store));
        api = endpoints.register(ScoresApi.class,
                HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client)).build().createClient(ScoresApi.class), "scores-api");
    }

    @Test
    void fetchIfDueFetchesOnlyWhatsDue() {
        server.expect(ExpectedCount.twice(), requestTo("https://api.test/teams/64/squad"))
                .andRespond(withSuccess("[\"Saka\"]", MediaType.APPLICATION_JSON));
        api.squad(64);                                                       // fetched at 10:00: 901 left
        clock.now = clock.now.plus(Duration.ofHours(25));                    // 11:00 the next day: @Stale(after = "1d")

        long before = steward.balance("scores-api").remaining();             // a new day: 950
        assertThat(endpoints.call(ScoresApi::squad, 64L).fetchIfDue()).isTrue();
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(before - 1);
        assertThat(endpoints.call(ScoresApi::squad, 64L).fetchIfDue()).as("just fetched: not due").isFalse();
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(before - 1);
        server.verify();
    }

    @Test
    void dueSaysWhy() {
        EndpointCall.Due due = endpoints.call(ScoresApi::squad, 65L).due();
        assertThat(due.due()).isTrue();
        assertThat(due.why()).isEqualTo("never fetched");
        assertThat(due.age()).isNull();
        assertThat(due).hasToString("due: never fetched");
    }

    @Test
    void readGoesThroughTheHandle() {
        server.expect(ExpectedCount.once(), requestTo("https://api.test/fixtures/PL"))
                .andRespond(withSuccess("[\"Arsenal v Leeds\"]", MediaType.APPLICATION_JSON));
        api.fixtures("PL");                                                  // PL saved and logged: not due
        long before = steward.balance("scores-api").remaining();
        assertThat(endpoints.call(ScoresApi::fixtures, "PL").read(() -> store.saved.get("PL"))).containsExactly("Arsenal v Leeds");
        assertThat(steward.balance("scores-api").remaining()).as("no call").isEqualTo(before);
        server.verify();
    }

    @Test
    void dueCallsAreHandles() {
        server.expect(ExpectedCount.once(), requestTo("https://api.test/fixtures/FAC"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(ExpectedCount.once(), requestTo("https://api.test/fixtures/PL"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(ExpectedCount.once(), requestTo("https://api.test/fixtures/ELC"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        api.fixtures("FAC");                                                 // fetched now; the rule says 6h
        List<EndpointCall> due = endpoints.calls(ScoresApi::fixtures).due();
        assertThat(due).extracting(c -> c.args().text("league")).containsExactly("PL", "ELC");
        long before = steward.balance("scores-api").remaining();
        due.forEach(EndpointCall::fetchIfDue);
        assertThat(before - steward.balance("scores-api").remaining()).isEqualTo(2);
        server.verify();
    }

    @Test
    void fetchFetchesWhateverItsAge() {
        server.expect(ExpectedCount.twice(), requestTo("https://api.test/fixtures/PL"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        api.fixtures("PL");
        endpoints.call(ScoresApi::fixtures, "PL").fetch();                   // not due, fetched anyway: a Refresh button
        server.verify();
    }
}
