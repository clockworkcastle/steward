package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.sqlite.SQLiteDataSource;

/** Rate limits (speed) aren't the allowance (the total): a 429 spends nothing, and headers that look per-minute warn. */
class RateLimitsTest {

    /** 100 calls a day, said in the IETF's current structured headers. */
    static final Allowance STRUCTURED = new Allowance() {
        public String resource() { return "structured-api"; }
        public String label() { return "Example Structured API"; }
        public long limit() { return 100; }
        public Period period() { return Period.DAY; }
        public Headers headers() { return Headers.IETF_STRUCTURED; }
    };

    /** A clock the test moves on. */
    static final class Moving extends Clock {
        Instant now;
        Moving(Instant now) { this.now = now; }
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return now; }
    }

    @TempDir
    Path tmp;
    AllowanceRepository saved;

    @BeforeEach
    void open() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        saved = new AllowanceRepository(JdbcClient.create(ds));
        saved.createTable();
    }

    @Test
    void aTooManyRequestsAnswerSpendsNothing() {
        Steward steward = new Steward(List.of(PrioritiesTest.TRAINS), saved, Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC));
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new AllowanceInterceptor(steward, "trains-api", 1));
        MockRestServiceServer resource = MockRestServiceServer.bindTo(builder).build();
        RestClient trains = builder.build();
        resource.expect(ExpectedCount.once(), requestTo("http://trains/departures")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        HttpHeaders usedUp = new HttpHeaders();
        usedUp.add("X-RateLimit-Remaining", "0");
        resource.expect(ExpectedCount.once(), requestTo("http://trains/departures"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(usedUp));

        try { trains.get().uri("http://trains/departures").retrieve().body(String.class); } catch (RuntimeException expected) { }
        assertThat(steward.now("trains-api").spent()).isZero();                       // refused as too fast: nothing spent
        assertThat(steward.now("trains-api").left()).isEqualTo(1000);
        assertThat(steward.now("trains-api").warnings()).isEmpty();                    // and no "costs more" either

        try { trains.get().uri("http://trains/departures").retrieve().body(String.class); } catch (RuntimeException expected) { }
        assertThat(steward.now("trains-api").spent()).isZero();
        assertThat(steward.now("trains-api").left()).isZero();                         // but what it said is taken: used up
        resource.verify();
    }

    @Test
    void readsTheIetfsStructuredHeaders() {
        Steward steward = new Steward(List.of(STRUCTURED), saved, Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC));
        steward.answered("structured-api", Map.of(
                "RateLimit", "\"default\";r=15;t=50400",
                "RateLimit-Policy", "\"default\";q=100;w=86400, \"burst\";q=10;w=60")::get, 1);

        Steward.Now n = steward.now("structured-api");
        assertThat(n.left()).isEqualTo(15);
        assertThat(n.limit()).isEqualTo(100);                                           // the first policy's
        assertThat(n.resetsAt()).isEqualTo(Instant.parse("2026-12-05T00:00:00Z"));    // 50,400 s after 10:00
        assertThat(Headers.parameter("\"default\";r=15;t=23", "t")).isEqualTo("23");
        assertThat(Headers.parameter("\"default\";r=15", "q")).isNull();
    }

    @Test
    void headersWhoseResetKeepsComingRoundWithinTheHourLookLikeARateLimit() {
        Moving clock = new Moving(Instant.parse("2026-12-04T10:00:10Z"));
        Steward steward = new Steward(List.of(PrioritiesTest.TRAINS), saved, clock);
        for (int minute = 1; minute <= 4; minute++) {                                  // resets 10:01, 10:02, 10:03, 10:04
            long reset = Instant.parse("2026-12-04T10:00:00Z").plusSeconds(60L * minute).getEpochSecond();
            steward.answered("trains-api", Map.of("X-RateLimit-Remaining", "9", "X-RateLimit-Reset", "" + reset)::get, 1);
            clock.now = clock.now.plusSeconds(60);
        }
        assertThat(steward.now("trains-api").warnings()).extracting(Steward.Warning::text).contains(
                "Possibly these headers are a rate limit's, not the allowance: their reset keeps coming round within the hour.");
    }

    @Test
    void aDaysResetNearMidnightIsNotARateLimit() {
        Moving clock = new Moving(Instant.parse("2026-12-04T23:30:00Z"));
        Steward steward = new Steward(List.of(PrioritiesTest.TRAINS), saved, clock);
        long midnight = Instant.parse("2026-12-05T00:00:00Z").getEpochSecond();
        for (int i = 0; i < 4; i++) {                                                   // the same reset, seen again and again
            steward.answered("trains-api", Map.of("X-RateLimit-Remaining", "" + (500 - i), "X-RateLimit-Reset", "" + midnight)::get, 1);
            clock.now = clock.now.plusSeconds(300);
        }
        assertThat(steward.now("trains-api").warnings()).isEmpty();
    }
}
