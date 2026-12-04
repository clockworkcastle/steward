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

/** The guard on an HTTP client: checked before sending, the API's numbers read after, nothing slips past. */
class StewardGuardTest {

    @TempDir
    Path tmp;

    @Test
    void everyRequestIsCheckedAndEveryAnswerRead() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        AllowanceRepository saved = new AllowanceRepository(JdbcClient.create(ds));
        saved.createTable();
        Steward steward = new Steward(List.of(PrioritiesTest.TRAINS), saved, Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC));

        RestClient.Builder builder = RestClient.builder().requestInterceptor(new StewardGuard(steward, "trains-api", 1));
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
}
