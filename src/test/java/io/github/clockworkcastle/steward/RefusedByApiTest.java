package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The API refuses a call as its allowance is used up: not counted, and Steward's count put right. */
class RefusedByApiTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");

    /** 1,000 calls a day, 50 kept spare; says nothing in its answers, and answers 429 once the day's used up. */
    static final StewardAllowance SCORES = new StewardAllowance() {
        public String resource() { return "scores-api"; }
        public String label() { return "Football Scores API"; }
        public long limit() { return 1000; }
        public Period period() { return Period.DAY; }
        public long reserve() { return 50; }
        public boolean usedUp(int status, Long retryAfterSeconds) { return status == 429; }
    };

    /** 500 credits a month; answers 401 when they're used up, and has a usage check (here: none left). */
    static final class Odds implements StewardAllowance {
        final AtomicInteger asked = new AtomicInteger();
        public String resource() { return "odds-api"; }
        public String label() { return "Example Odds API"; }
        public String unit() { return "credits"; }
        public long limit() { return 500; }
        public Period period() { return Period.MONTH; }
        public boolean usedUp(int status, Long retryAfterSeconds) { return status == 401; }
        public Count usage() {
            asked.incrementAndGet();
            return new Count(0L, 500L, null);
        }
    }

    private static RestClient client(Steward steward, String resource, MockRestServiceServer[] api) {
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new AllowanceInterceptor(steward, resource, 1));
        api[0] = MockRestServiceServer.bindTo(builder).build();
        return builder.build();
    }

    private static void call(RestClient client) {
        try {
            client.get().uri("http://api/fixtures").retrieve().body(String.class);
        } catch (Steward.Refused refused) {
            throw refused;
        } catch (RuntimeException fromApi) {
            // the API's refusal, as RestClient throws it
        }
    }

    @Test
    void withNoHeadersAndNoUsageCheckNothingMoreIsSentUntilTheReset() {
        Steward steward = new Steward(List.of(SCORES), new MemoryAllowanceStore(), Clock.fixed(TEN_AM, ZoneOffset.UTC));
        steward.said("scores-api", 100L, null, null);                                 // Steward thinks 100 are left
        MockRestServiceServer[] api = new MockRestServiceServer[1];
        RestClient scores = client(steward, "scores-api", api);
        api[0].expect(ExpectedCount.once(), requestTo("http://api/fixtures")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        call(scores);                                                                  // another app used the rest

        assertThat(steward.balance("scores-api").spent()).isZero();                        // a refusal isn't counted
        assertThatThrownBy(() -> call(scores)).isInstanceOf(Steward.Refused.class);   // refused by Steward: not sent
        api[0].verify();
        assertThat(steward.balance("scores-api").warnings()).extracting(Steward.Warning::text).contains(
                "The API refused a call as its allowance is used up: nothing is sent until 2026-12-05T00:00:00Z.");
    }

    @Test
    void withAUsageCheckItAsksAtOnce() {
        Odds odds = new Odds();
        Steward steward = new Steward(List.of(odds), new MemoryAllowanceStore(), Clock.fixed(TEN_AM, ZoneOffset.UTC));
        steward.said("odds-api", 300L, null, null);
        MockRestServiceServer[] api = new MockRestServiceServer[1];
        RestClient client = client(steward, "odds-api", api);
        api[0].expect(ExpectedCount.once(), requestTo("http://api/fixtures")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        call(client);

        assertThat(odds.asked).hasValue(1);
        assertThat(steward.balance("odds-api").remaining()).isZero();                           // the usage check's count
        assertThat(steward.balance("odds-api").spent()).isZero();
        assertThatThrownBy(() -> call(client)).isInstanceOf(Steward.Refused.class);
        api[0].verify();
    }

    @Test
    void byDefaultA429WithALongRetryAfterIsUsedUpAndAShortOneASpeedLimit() {
        RateLimitsTest.Moving clock = new RateLimitsTest.Moving(TEN_AM);
        Steward steward = new Steward(List.of(Fixtures.SCORES), new MemoryAllowanceStore(), clock);
        steward.said("scores-api", 500L, null, null);
        MockRestServiceServer[] api = new MockRestServiceServer[1];
        RestClient scores = client(steward, "scores-api", api);
        HttpHeaders soon = new HttpHeaders();
        soon.add(HttpHeaders.RETRY_AFTER, "30");
        HttpHeaders anHour = new HttpHeaders();
        anHour.add(HttpHeaders.RETRY_AFTER, "3600");
        api[0].expect(ExpectedCount.once(), requestTo("http://api/fixtures")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(soon));
        api[0].expect(ExpectedCount.once(), requestTo("http://api/fixtures")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(anHour));

        call(scores);                                                                  // too fast: still 450 to spend
        assertThat(steward.available("scores-api", Priority.NORMAL)).isEqualTo(450);
        call(scores);                                                                  // used up: none until 11:00
        clock.now = Instant.parse("2026-12-04T10:30:00Z");
        assertThat(steward.available("scores-api", Priority.NORMAL)).isZero();
        clock.now = Instant.parse("2026-12-04T11:01:00Z");
        assertThat(steward.available("scores-api", Priority.NORMAL)).isEqualTo(450);
        api[0].verify();
    }

    @Test
    void aRetryAfterMayBeAnHttpDate() {
        Steward steward = new Steward(List.of(SCORES), new MemoryAllowanceStore(), Clock.fixed(TEN_AM, ZoneOffset.UTC));
        assertThat(steward.retryAfterSeconds("Fri, 04 Dec 2026 11:00:00 GMT")).isEqualTo(3600);
        assertThat(steward.retryAfterSeconds("120")).isEqualTo(120);
        assertThat(steward.retryAfterSeconds("soon")).isNull();
    }
}
