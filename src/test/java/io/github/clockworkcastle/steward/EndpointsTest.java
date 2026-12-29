package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import org.sqlite.SQLiteDataSource;

import io.github.clockworkcastle.steward.endpoint.Stale;
import io.github.clockworkcastle.steward.endpoint.ForEach;

/** StewardEndpoints from an HTTP interface: values, costs, the fetch log, savers, reads and plans (built by hand, no Spring Boot). */
class EndpointsTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");

    static final StewardAllowance SCORES = new StewardAllowance() {
        public String resource() { return "scores-api"; }
        public long limit() { return 950; }
        public Period period() { return Period.DAY; }
        public Map<String, Duration> staleAfter() {
            Map<String, Duration> rules = new LinkedHashMap<>();
            rules.put("/fixtures/**", Duration.ofHours(6));       // squad and results: their @StaleAfter
            return rules;
        }
        public Duration staleIfLow() { return Duration.ofHours(24); }
    };

    /** A clock the tests move. */
    static final class Moving extends Clock {
        Instant now = TEN_AM;
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return now; }
    }

    interface BadStaleness {
        @GetExchange("/fixtures/{league}")
        @Stale(after = "often")
        List<String> fixtures(@PathVariable String league);
    }

    interface BadApi {
        @GetExchange("/fixtures/{league}")
        @ForEach(Unregistered.class)
        List<String> fixtures(@PathVariable String league);
    }

    /** Not registered, and Steward can't make it: no no-argument constructor. */
    static final class Unregistered implements io.github.clockworkcastle.steward.endpoint.Values {
        Unregistered(String why) { }
        public java.util.Collection<?> values() { return List.of(); }
    }

    @TempDir
    Path tmp;
    Moving clock;
    Steward steward;
    StewardEndpoints endpoints;
    ScoresApi api;
    MockRestServiceServer server;
    ScoresApi.Store store;
    ScoresApi.Settings settings;
    RestClient client;

    @BeforeEach
    void open() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        JdbcAllowanceStore saved = new JdbcAllowanceStore(ds);
        saved.createTable();
        clock = new Moving();
        steward = new Steward(List.of(SCORES), saved, clock);
        steward.spent("scores-api", 48);                                     // 902 to spend
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.test");
        server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        builder.requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1));
        client = builder.build();
        store = new ScoresApi.Store();
        settings = new ScoresApi.Settings(store);
        endpoints = new StewardEndpoints(steward, ScoresApi.rules(settings, store));
        api = endpoints.register(ScoresApi.class, proxy(ScoresApi.class), "scores-api");
    }

    <T> T proxy(Class<T> type) {
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client)).build().createClient(type);
    }

    void expect(String path, String json) {
        server.expect(requestTo("https://api.test" + path)).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    @Test
    void aCallIsCountedSavedAndLogged() {
        expect("/fixtures/PL", "[\"Arsenal v Leeds\"]");
        assertThat(api.fixtures("PL")).containsExactly("Arsenal v Leeds");
        assertThat(store.saved).containsEntry("PL", List.of("Arsenal v Leeds"));
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(901);
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::fixtures)).estimate().text())
                .as("PL fetched just now: ELC and FAC due").isEqualTo("2 calls · 901 remaining · fits 450 times");
    }

    @Test
    void aCallIsDueAgainAfterItsStaleAfter() {
        expect("/fixtures/PL", "[]");
        api.fixtures("PL");
        clock.now = TEN_AM.plus(Duration.ofHours(2));
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::fixtures)).due()).extracting(c -> c.args().arg("league"))
                .as("the allowance's rule (6h) overrides @StaleAfter (1h)").containsExactly("ELC", "FAC");
        clock.now = TEN_AM.plus(Duration.ofHours(7));
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::fixtures)).due()).hasSize(3);
    }

    @Test
    void anEndpointsOwnStaleAfter() {
        store.saved.put("PL", List.of());                                    // teams 1 and 2 known
        expect("/teams/1/squad", "[]");
        api.squad(1);
        clock.now = TEN_AM.plus(Duration.ofHours(23));
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::squad)).due()).extracting(c -> c.args().arg("id"))
                .as("@StaleAfter(\"1d\"): squad 1 fresh, squad 2 never fetched").containsExactly(2L);
        clock.now = TEN_AM.plus(Duration.ofHours(25));
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::squad)).due()).hasSize(2);
    }

    @Test
    void anEndpointWithoutImportanceRunsAtItsCallersPriority() {
        steward.spent("scores-api", 702);                                    // 200 of 950 left: under the 30% floor
        assertThatThrownBy(() -> Steward.at(Priority.OPTIONAL, () -> api.odds("e1", List.of("h2h", "totals"))))
                .as("odds has no @Priority: the caller's OPTIONAL, not NORMAL").isInstanceOf(Steward.Refused.class);
    }

    @Test
    void aBadStaleAfterStopsTheStart() {
        assertThatThrownBy(() -> endpoints.register(BadStaleness.class, proxy(BadStaleness.class), "scores-api"))
                .hasMessage("BadStaleness.fixtures: @Stale(after) is a duration (6h, 30m, 1d) or forever, not often");
    }

    @Test
    void aReadFetchesOnlyWhenDue() {
        expect("/fixtures/PL", "[\"Arsenal v Leeds\"]");                    // once: the second read is from the store
        StewardEndpoints.Read<List<String>> first = endpoints.call(ScoresApi::fixtures, "PL").readWithInfo(() -> store.saved.get("PL"));
        StewardEndpoints.Read<List<String>> second = endpoints.call(ScoresApi::fixtures, "PL").readWithInfo(() -> store.saved.get("PL"));
        assertThat(first.fetched()).isTrue();
        assertThat(second.fetched()).isFalse();
        assertThat(second.value()).containsExactly("Arsenal v Leeds");
        server.verify();
    }

    @Test
    void overridingDue() {
        server.expect(ExpectedCount.times(3), requestTo("https://api.test/fixtures/PL"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        endpoints.call(ScoresApi::fixtures, "PL").read(() -> null);
        clock.now = TEN_AM.plus(Duration.ofMinutes(10));
        assertThat(StewardEndpoints.refetch(() -> endpoints.call(ScoresApi::fixtures, "PL").readWithInfo(() -> null)).fetched()).isTrue();
        endpoints.call(ScoresApi::fixtures, "ELC").evict();                        // never fetched: nothing to forget
        assertThat(StewardEndpoints.savedOnly(() -> endpoints.call(ScoresApi::fixtures, "ELC").readWithInfo(() -> "saved")).fetched())
                .as("offline: never fetches").isFalse();
        clock.now = TEN_AM.plus(Duration.ofHours(2));
        assertThat(endpoints.call(ScoresApi::fixtures, "PL").read(Duration.ofMinutes(10), () -> "due")).isEqualTo("due");
        server.verify();                                                     // 3: the first, the refetch, the match day's
    }

    @Test
    void whenLowAReadUsesWhatsSaved() {
        expect("/fixtures/PL", "[\"Arsenal v Leeds\"]");
        api.fixtures("PL");
        steward.spent("scores-api", 901);                                    // nothing left
        clock.now = TEN_AM.plus(Duration.ofHours(8));
        StewardEndpoints.Read<List<String>> r = endpoints.call(ScoresApi::fixtures, "PL").readWithInfo(() -> store.saved.get("PL"));
        assertThat(r.stale()).isTrue();
        assertThat(r.fetched()).isFalse();
        assertThat(r.age()).isEqualTo(Duration.ofHours(8));
        assertThat(r.value()).containsExactly("Arsenal v Leeds");
    }

    @Test
    void aSaveThatFailsLogsNothing() {
        expect("/fixtures/PL", "[\"Arsenal v Leeds\"]");
        store.fail = true;
        assertThatThrownBy(() -> api.fixtures("PL")).hasMessage("the table is locked");
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::fixtures)).due()).extracting(c -> c.args().arg("league"))
                .as("PL stays due").contains("PL");
        assertThat(steward.balance("scores-api").remaining()).as("the call was made: counted").isEqualTo(901);
    }

    @Test
    void plansCountTheDueCallsOrAll() {
        expect("/fixtures/PL", "[]");
        api.fixtures("PL");
        Plan plan = steward.plan().add(endpoints.calls(ScoresApi::fixtures));
        assertThat(plan.all().estimate().text()).isEqualTo("3 calls · 901 remaining · fits 300 times");
        List<Calls.Breakdown> b = steward.plan().add(endpoints.calls(ScoresApi::fixtures)).breakdown();
        assertThat(b.get(0).calls()).extracting(Calls.Line::label)
                .containsExactly("ScoresApi.fixtures(PL)", "ScoresApi.fixtures(ELC)", "ScoresApi.fixtures(FAC)");
        assertThat(b.get(0).calls().get(0).notDueBecause()).isEqualTo("fetched just now");
    }

    @Test
    void valuesNotKnownYetCountAtTheMost() {
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::squad)).estimate().text())
                .isEqualTo("up to 4 calls · 902 remaining · fits 225 times");
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::squad)).breakdown().get(0).calls().get(0).label())
                .isEqualTo("ScoresApi.squad (up to 4, list known after fixtures)");
    }

    @Test
    void aRunMakesTheCallItWaitsOnFirst() {
        settings.leagues = List.of("PL");
        expect("/fixtures/PL", "[\"Arsenal v Leeds\"]");
        expect("/teams/1/squad", "[\"Saka\"]");
        expect("/teams/2/squad", "[\"Calvert-Lewin\"]");
        Steward.Ran<Integer> ran = steward.plan()
                .add(endpoints.calls(ScoresApi::squad))                      // added first, but waits on fixtures
                .add(endpoints.calls(ScoresApi::fixtures))
                .run();
        assertThat(ran.result()).isEqualTo(3);
        assertThat(ran.spent()).isEqualTo(3);
        assertThat(store.saved).containsKeys("PL", "squad 1", "squad 2");
        server.verify();
    }

    @Test
    void stepByStepStopsWhereTheAllowanceDoes() {
        store.saved.put("PL", List.of());                                    // teams known: 1 and 2
        steward.spent("scores-api", 901);                                    // 1 left
        expect("/teams/1/squad", "[\"Saka\"]");
        Steward.Ran<Integer> ran = steward.plan().add(endpoints.calls(ScoresApi::squad)).run();
        assertThat(ran.result()).isEqualTo(1);
        assertThat(ran.stopped()).startsWith("Stopped: 1 call needed, 0 remaining");
    }

    @Test
    void pagesUntilTheLast() {
        settings.leagues = List.of("PL");
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::results)).estimate().text())
                .as("not learnt: at the most").isEqualTo("up to 5 calls · 902 remaining · fits 180 times");
        expect("/results/PL?page=1", "[\"1-0\", \"2-2\"]");
        expect("/results/PL?page=2", "[\"0-3\"]");
        Steward.Ran<Integer> ran = steward.plan().add(endpoints.calls(ScoresApi::results)).run();
        assertThat(ran.spent()).isEqualTo(2);
        assertThat(store.saved).containsKeys("results PL 1", "results PL 2");
        server.verify();
    }

    @Test
    void aCostFromItsArgumentsAndRepeats() {
        assertThat(steward.plan().add(endpoints.calls(ScoresApi::odds).forEach("event", List.of("e1", "e2")).times(3))
                .estimate().text()).as("2 games × 3 windows × (2 markets × 2)").isEqualTo("24 calls · 902 remaining · fits 37 times");
    }

    @Test
    void aRuleClassThatCantBeHadStopsTheStart() {
        assertThatThrownBy(() -> endpoints.register(BadApi.class, proxy(BadApi.class), "scores-api"))
                .hasMessage("BadApi.fixtures: names Unregistered, which isn't registered with endpoints.use(...) and has no no-argument constructor");
    }

    @Test
    void callingAFreshEndpointAgainAndAgainIsWarned() {
        server.expect(ExpectedCount.times(11), requestTo("https://api.test/fixtures/PL"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        for (int i = 0; i < 11; i++) {
            api.fixtures("PL");
        }
        assertThat(steward.balance("scores-api").warnings()).extracting(Steward.Warning::text)
                .contains("ScoresApi.fixtures(PL) called 10 times today while fresh: read it from where it's saved");
    }

    @Test
    void aRunOfOtherWorkIsRefused() {
        assertThatThrownBy(() -> steward.plan().add(ActionInfo.of("scores-api", "fixtures", Cost.each(1)).times(5)).run())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("endpoint calls only");
    }
}
