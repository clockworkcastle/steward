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
        Steward steward = new Steward(List.of(PrioritiesTest.WEATHER), saved, Clock.fixed(PrioritiesTest.TEN_AM, ZoneOffset.UTC));

        RestClient.Builder builder = RestClient.builder().requestInterceptor(new StewardGuard(steward, "weather-api", 1));
        MockRestServiceServer api = MockRestServiceServer.bindTo(builder).build();
        RestClient weather = builder.build();
        HttpHeaders said = new HttpHeaders();
        said.add("X-RateLimit-Remaining", "320");
        api.expect(ExpectedCount.once(), requestTo("http://weather/forecast")).andRespond(
                withSuccess("{}", MediaType.APPLICATION_JSON).headers(said));
        HttpHeaders error = new HttpHeaders();
        error.add("X-RateLimit-Remaining", "319");
        api.expect(ExpectedCount.once(), requestTo("http://weather/forecast")).andRespond(withStatus(HttpStatus.BAD_GATEWAY).headers(error));

        assertThat(weather.get().uri("http://weather/forecast").retrieve().body(String.class)).isEqualTo("{}");
        assertThat(steward.now("weather-api").left()).isEqualTo(320);                 // read from its answer
        assertThatThrownBy(() -> weather.get().uri("http://weather/forecast").retrieve().body(String.class));
        assertThat(steward.now("weather-api").left()).isEqualTo(319);                 // an error answer counts too
        api.verify();

        // running low (300 left: background work stops below 30%): refused before anything's sent (no third request)
        steward.said("weather-api", 300L, null, null);
        assertThatThrownBy(() -> Steward.at(Priority.BACKGROUND,
                () -> weather.get().uri("http://weather/forecast").retrieve().body(String.class)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("background work");
    }
}
