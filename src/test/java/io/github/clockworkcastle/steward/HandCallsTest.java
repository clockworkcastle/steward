package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Calls made without an interface (a vendor SDK's), one-off or defined by hand: everything an endpoint has. */
class HandCallsTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");

    static Allowance scores(Map<String, Duration> rules) {
        return new Allowance() {
            public String resource() { return "scores-api"; }
            public long limit() { return 950; }
            public Period period() { return Period.DAY; }
            public long reserve() { return 50; }
            public Map<String, Duration> staleAfter() { return rules; }
            public Duration staleIfLow() { return Duration.ofHours(24); }
        };
    }

    /** The API's own Java library, made up: counts its calls. */
    static final class Sdk {
        final AtomicInteger calls = new AtomicInteger();
        long remaining = 587;
        Map<String, List<Long>> teams = new LinkedHashMap<>();

        List<String> fixtures(String league) { calls.incrementAndGet(); return List.of(league + " game"); }
        Page results(String league, int page) { calls.incrementAndGet(); return new Page(page, 2); }
        List<String> squad(long id) { calls.incrementAndGet(); return List.of("player of " + id); }
        Usage usage() { calls.incrementAndGet(); Usage u = new Usage(remaining); remaining -= 3; return u; }
    }

    record Page(int page, int totalPages) { }
    record Usage(long remaining) { }
    record Odds(int markets, int regions) { }

    EndpointsTest.Moving clock;
    Steward steward;
    Sdk sdk;
    Map<String, Object> saved;

    @BeforeEach
    void open() {
        open(Map.of());
    }

    void open(Map<String, Duration> rules) {
        clock = new EndpointsTest.Moving();
        steward = new Steward(List.of(scores(rules)), new MemoryAllowanceStore(), clock);
        steward.spent("scores-api", 48);                                   // 902 to spend
        sdk = new Sdk();
        saved = new LinkedHashMap<>();
    }

    HandCall<String, List<String>> fixtures() {
        return steward.call("scores-api", "fixtures")
                .fetch((String league) -> sdk.fixtures(league))
                .cost(1)
                .staleAfter(Duration.ofHours(6))
                .saveWith((league, list) -> saved.put(league, list));
    }

    long left() {
        return steward.balance("scores-api").remaining();
    }

    // ---- one-off calls

    @Test
    void aPlainCall() {
        steward.call("scores-api").run(() -> sdk.fixtures("PL"));
        assertThat(sdk.calls).hasValue(1);
        assertThat(left()).isEqualTo(901);
    }

    @Test
    void aCallThatThrowsSpendsNothing() {
        assertThatThrownBy(() -> steward.call("scores-api").run(() -> { throw new IllegalStateException("down"); }))
                .hasMessage("down");
        assertThat(left()).isEqualTo(902);
    }

    @Test
    void nothingForAnEmptyOne() {
        steward.call("scores-api").costAtMost(100).run(List::of, (List<String> r) -> r.isEmpty() ? 0 : 1);
        assertThat(left()).as("checked at 100, counted at 0").isEqualTo(902);
        steward.spent("scores-api", 802);                                  // 100 left, 50 of them the reserve
        assertThatThrownBy(() -> steward.call("scores-api").costAtMost(100).run(List::of, (List<String> r) -> 0))
                .isInstanceOf(Steward.Refused.class);
    }

    @Test
    void anOldSpendForm() {
        steward.spend("scores-api", 1, () -> sdk.fixtures("PL"));
        assertThat(left()).isEqualTo(901);
    }

    // ---- calls defined by hand

    @Test
    void calledDirectly() {
        fixtures().call("PL");
        assertThat(sdk.calls).hasValue(1);
        assertThat(saved).containsKey("PL");
        assertThat(left()).isEqualTo(901);
        assertThat(steward.saved.readFetch("scores-api", "fixtures(PL)")).isPresent();
    }

    @Test
    void itsOwnImportance() {
        steward.spent("scores-api", 702);                                  // 200 left: under the 30% floor
        var results = steward.call("scores-api", "results").fetch((String league) -> sdk.fixtures(league))
                .importance(Priority.OPTIONAL);
        assertThatThrownBy(() -> results.call("PL")).isInstanceOf(Steward.Refused.class);
        assertThat(sdk.calls).hasValue(0);
        assertThat(left()).isEqualTo(200);
    }

    @Test
    void aCostFromItsArgument() {
        steward.call("scores-api", "odds").fetch((Odds o) -> o).cost(o -> (long) o.markets() * o.regions()).call(new Odds(2, 3));
        assertThat(left()).isEqualTo(896);
    }

    // ---- reads

    @Test
    void readsFetchOnlyWhenStale() {
        clock.now = TEN_AM.minus(Duration.ofHours(2));                    // fetched at 08:00
        var fixtures = fixtures();
        fixtures.read("PL", () -> saved.get("PL"));
        clock.now = TEN_AM;
        fixtures.read("PL", () -> saved.get("PL"));
        assertThat(sdk.calls).as("10:00: not stale yet").hasValue(1);
        assertThat(left()).isEqualTo(901);
        clock.now = TEN_AM.plus(Duration.ofHours(5));
        var r = fixtures.readWithInfo("PL", () -> saved.get("PL"));
        assertThat(sdk.calls).as("15:00: stale").hasValue(2);
        assertThat(r.fetched()).isTrue();
    }

    @Test
    void dataGoneMakesItDue() {
        var fixtures = fixtures().has(league -> saved.containsKey(league));
        fixtures.read("PL", () -> saved.get("PL"));
        saved.clear();
        fixtures.read("PL", () -> saved.get("PL"));
        assertThat(sdk.calls).hasValue(2);
    }

    @Test
    void whenLowAReadUsesWhatsSaved() {
        var fixtures = fixtures();
        fixtures.read("PL", () -> saved.get("PL"));
        steward.spent("scores-api", left() - 50);                          // only the reserve left
        clock.now = TEN_AM.plus(Duration.ofHours(9));
        var r = fixtures.readWithInfo("PL", () -> saved.get("PL"));
        assertThat(r.value()).isEqualTo(List.of("PL game"));
        assertThat(r.stale()).isTrue();
        assertThat(sdk.calls).hasValue(1);
    }

    @Test
    void aFailedSaveNotesNothing() {
        var fixtures = fixtures().saveWith((league, list) -> { throw new IllegalStateException("the table is locked"); });
        assertThatThrownBy(() -> fixtures.read("PL", () -> null)).hasMessage("the table is locked");
        assertThat(left()).as("counted").isEqualTo(901);
        assertThat(fixtures.calls().forEach(List.of("PL")).dueArgs()).as("still due").containsExactly("PL");
    }

    // ---- pages and plans

    @Test
    void twoPages() {
        var results = steward.call("scores-api", "results").fetchPage((String league, Integer page) -> sdk.results(league, page))
                .cost(1).pages(5, p -> p.page() >= p.totalPages()).forEach(() -> List.of("PL"));
        assertThat(steward.plan().add(results.calls()).estimate().text()).isEqualTo("up to 5 calls · 852 remaining · fits 170 times");
        assertThat(steward.plan().add(results.calls()).run().spent()).isEqualTo(2);
    }

    @Test
    void plansCountTheDueOnes() {
        var fixtures = fixtures().forEach(() -> List.of("PL", "ELC", "FAC"));
        Fetches.noted(steward, "scores-api", "fixtures(PL)", 1);           // PL fetched just now
        assertThat(steward.plan().add(fixtures.calls()).estimate().text()).isEqualTo("2 calls · 852 remaining · fits 426 times");
        assertThat(steward.plan().add(fixtures.calls()).due()).extracting(c -> c.arg("arg")).containsExactly("ELC", "FAC");
    }

    @Test
    void valuesNotKnownYetComeAfter() {
        var fixtures = fixtures().forEach(() -> List.of("PL"))
                .saveWith((league, list) -> sdk.teams.put(league, List.of(1L, 2L)));
        var squad = steward.call("scores-api", "squad").fetch((Long id) -> sdk.squad(id)).cost(1)
                .forEach(() -> sdk.teams.values().stream().flatMap(List::stream).toList())
                .upTo(4).after(fixtures).staleAfter(Duration.ofDays(1));
        assertThat(steward.plan().add(squad.calls()).estimate().text()).startsWith("up to 4 calls");
        Steward.Ran<Integer> ran = steward.plan().add(squad.calls()).add(fixtures.calls()).run();
        assertThat(ran.result()).as("fixtures first, then the 2 squads it listed").isEqualTo(3);
    }

    @Test
    void stepByStepStopsWhereTheAllowanceDoes() {
        steward.spent("scores-api", 850);                                  // 52 left: 2 above the reserve
        var squad = steward.call("scores-api", "squad").fetch((Long id) -> sdk.squad(id)).cost(1)
                .forEach(() -> List.of(1L, 2L, 3L, 4L)).stepByStep();
        Steward.Ran<Integer> ran = steward.plan().add(squad.calls()).run();
        assertThat(ran.result()).isEqualTo(2);
        assertThat(ran.stopped()).startsWith("Stopped:");
    }

    // ---- the rest endpoints have

    @Test
    void aRuleByNameOverridesItsOwn() {
        open(Map.of("call:fixtures", Duration.ofHours(6)));
        var fixtures = fixtures().staleAfter(Duration.ofHours(1));
        fixtures.read("PL", () -> saved.get("PL"));
        clock.now = TEN_AM.plus(Duration.ofHours(2));
        fixtures.read("PL", () -> saved.get("PL"));
        assertThat(sdk.calls).as("the rule's 6h, not its own 1h").hasValue(1);
    }

    @Test
    void itsOwnRuleFromItsArgumentFirst() {
        var fixtures = fixtures().staleAfter(league -> league.equals("OLD") ? StalenessPolicy.FOREVER : null);
        fixtures.read("OLD", () -> null);
        clock.now = TEN_AM.plus(Duration.ofDays(30));
        fixtures.read("OLD", () -> null);
        assertThat(sdk.calls).hasValue(1);
    }

    @Test
    void refreshAndOffline() {
        var fixtures = fixtures();
        fixtures.read("PL", () -> null);
        Endpoints.refetch(() -> fixtures.read("PL", () -> null));
        assertThat(sdk.calls).as("a Refresh button").hasValue(2);
        fixtures.evict("PL");
        Endpoints.savedOnly(() -> fixtures.read("PL", () -> null));
        assertThat(sdk.calls).as("offline").hasValue(2);
    }

    @Test
    void calledAgainAndAgainIsWarned() {
        var fixtures = fixtures();
        for (int i = 0; i < 11; i++) {
            fixtures.call("PL");
        }
        assertThat(steward.balance("scores-api").warnings()).extracting(Steward.Warning::text)
                .contains("fixtures(PL) called 10 times today while fresh: read it from where it's saved");
    }

    @Test
    void theApisNumbersFromAnSdk() {
        steward.said("scores-api", 590L, null, null);
        var usage = steward.call("scores-api", "usage").fetch((String x) -> sdk.usage()).cost(1).countFrom(Usage::remaining);
        for (int i = 0; i < 3; i++) {
            usage.call("x");
        }
        assertThat(left()).as("the API's count").isEqualTo(581);
        assertThat(steward.balance("scores-api").warnings()).extracting(Steward.Warning::text)
                .anyMatch(t -> t.contains("\"usage\" costs about 3"));
    }

    @Test
    void throughAWrappedClientItsCountedOnce() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1)).build();
        server.expect(requestTo("https://api.test/fixtures/PL")).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        steward.call("scores-api", "fixtures").fetch((String league) -> client.get().uri("/fixtures/{l}", league)
                .retrieve().body(String.class)).cost(1).call("PL");
        assertThat(left()).isEqualTo(901);
        server.verify();
    }
}
