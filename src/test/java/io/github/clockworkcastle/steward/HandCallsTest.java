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

/** One-off calls made without an interface (a vendor SDK's): checked before, counted after. */
class HandCallsTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");

    static StewardAllowance scores(Map<String, Duration> rules) {
        return new StewardAllowance() {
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

    long left() {
        return steward.balance("scores-api").remaining();
    }

    // ---- one-off calls

    @Test
    void aPlainCall() {
        steward.spend("scores-api").run(() -> sdk.fixtures("PL"));
        assertThat(sdk.calls).hasValue(1);
        assertThat(left()).isEqualTo(901);
    }

    @Test
    void aCallThatThrowsSpendsNothing() {
        assertThatThrownBy(() -> steward.spend("scores-api").run(() -> { throw new IllegalStateException("down"); }))
                .hasMessage("down");
        assertThat(left()).isEqualTo(902);
    }

    @Test
    void nothingForAnEmptyOne() {
        steward.spend("scores-api").costAtMost(100).run(List::of, (List<String> r) -> r.isEmpty() ? 0 : 1);
        assertThat(left()).as("checked at 100, counted at 0").isEqualTo(902);
        steward.spent("scores-api", 802);                                  // 100 left, 50 of them the reserve
        assertThatThrownBy(() -> steward.spend("scores-api").costAtMost(100).run(List::of, (List<String> r) -> 0))
                .isInstanceOf(Steward.Refused.class);
    }

    @Test
    void itsOwnImportance() {
        steward.spent("scores-api", 702);                                  // 200 left: under the 30% floor
        assertThatThrownBy(() -> steward.spend("scores-api").priority(Priority.OPTIONAL).run(() -> sdk.fixtures("PL")))
                .isInstanceOf(Steward.Refused.class);
        assertThat(sdk.calls).hasValue(0);
    }

    @Test
    void anOldSpendForm() {
        steward.spend("scores-api").cost(1).run(() -> sdk.fixtures("PL"));
        assertThat(left()).isEqualTo(901);
    }
}
