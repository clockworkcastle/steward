package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.sqlite.SQLiteDataSource;

/** The interceptor on an HTTP client: checked before sending, the API's numbers read after, nothing slips past. */
class AllowanceInterceptorTest {

    @TempDir
    Path tmp;

    @Test
    void everyRequestIsCheckedAndEveryAnswerRead() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        AllowanceRepository saved = new AllowanceRepository(JdbcClient.create(ds));
        saved.createTable();
        Steward steward = new Steward(List.of(PrioritiesTest.TRAINS), saved, Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC));

        RestClient.Builder builder = RestClient.builder().requestInterceptor(new AllowanceInterceptor(steward, "trains-api", 1));
        MockRestServiceServer resource = MockRestServiceServer.bindTo(builder).build();
        RestClient trains = builder.build();
        HttpHeaders said = new HttpHeaders();
        said.add("X-RateLimit-Remaining", "320");
        resource.expect(ExpectedCount.once(), requestTo("http://trains/departures")).andRespond(
                withSuccess("{}", MediaType.APPLICATION_JSON).headers(said));
        HttpHeaders error = new HttpHeaders();
        error.add("X-RateLimit-Remaining", "319");
        resource.expect(ExpectedCount.once(), requestTo("http://trains/departures")).andRespond(withStatus(HttpStatus.BAD_GATEWAY).headers(error));

        assertThat(trains.get().uri("http://trains/departures").retrieve().body(String.class)).isEqualTo("{}");
        assertThat(steward.now("trains-api").left()).isEqualTo(320);                 // read from its answer
        assertThatThrownBy(() -> trains.get().uri("http://trains/departures").retrieve().body(String.class));
        assertThat(steward.now("trains-api").left()).isEqualTo(319);                 // an error answer counts too
        resource.verify();

        // running low (300 left: optional work stops below 30%): refused before anything's sent (no third request)
        steward.said("trains-api", 300L, null, null);
        assertThatThrownBy(() -> Steward.at(Priority.OPTIONAL,
                () -> trains.get().uri("http://trains/departures").retrieve().body(String.class)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("optional work");
    }

    @Test
    @SuppressWarnings("removal")
    void theOldNameStillWorks() {
        Steward steward = new Steward(List.of(PrioritiesTest.TRAINS), new MemoryAllowanceStore(),
                Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC));
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new StewardGuard(steward, "trains-api", 1));
        MockRestServiceServer api = MockRestServiceServer.bindTo(builder).build();
        HttpHeaders said = new HttpHeaders();
        said.add("X-RateLimit-Remaining", "320");
        api.expect(ExpectedCount.once(), requestTo("http://trains/departures")).andRespond(
                withSuccess("{}", MediaType.APPLICATION_JSON).headers(said));

        builder.build().get().uri("http://trains/departures").retrieve().body(String.class);

        assertThat(steward.now("trains-api").left()).isEqualTo(320);                 // checked and counted the same
        api.verify();
    }

    /** 500 credits a month; says what's left and what's used, not its limit (as The Odds API does). */
    static final Allowance LEFT_AND_USED = new Allowance() {
        public String resource() { return "odds-api"; }
        public String label() { return "Example Odds API"; }
        public String unit() { return "credits"; }
        public long limit() { return 500; }
        public Period period() { return Period.MONTH; }
        public Headers headers() {
            return Headers.left("x-requests-remaining").withUsed("x-requests-used").withCost("x-requests-last");
        }
    };

    @Test
    void theLimitIsWhatsLeftPlusWhatsUsed() {
        Steward steward = new Steward(List.of(LEFT_AND_USED), new MemoryAllowanceStore(),
                Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC));

        steward.answered("odds-api", PrioritiesTest.headers("x-requests-remaining", "19500", "x-requests-used", "500",
                "x-requests-last", "1")::get, 1);

        assertThat(steward.now("odds-api").limit()).isEqualTo(20_000);               // a bigger plan, known at once
        assertThat(steward.now("odds-api").left()).isEqualTo(19_500);
    }
}
