package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/**
 * The JDK's own HTTP client, for apps without Spring: checked before each request, counted from each answer. The API
 * is the JDK's own HTTP server on 127.0.0.1, answering GET /fixtures/PL: no real API is called.
 */
class AllowanceHttpClientTest {

    HttpServer api;
    AtomicInteger requests = new AtomicInteger();
    volatile int status = 200;
    volatile String retryAfter;
    Steward steward;
    HttpClient scores;

    @BeforeEach
    void start() throws IOException {
        api = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        api.createContext("/fixtures/PL", exchange -> {
            requests.incrementAndGet();
            if (status == 200) {
                exchange.getResponseHeaders().add("X-RateLimit-Remaining", "587");
                exchange.getResponseHeaders().add("X-RateLimit-Limit", "1000");
            }
            if (retryAfter != null) {
                exchange.getResponseHeaders().add("Retry-After", retryAfter);
            }
            byte[] body = "[]".getBytes();
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        api.start();
        steward = new Steward(List.of(Fixtures.SCORES), new MemoryAllowanceStore(), Clock.fixed(Fixtures.TEN_AM, ZoneOffset.UTC));
        scores = new AllowanceHttpClient(HttpClient.newHttpClient(), steward, "scores-api", 1);
    }

    @AfterEach
    void stop() {
        api.stop(0);
    }

    HttpRequest fixtures() {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + api.getAddress().getPort() + "/fixtures/PL")).build();
    }

    @Test
    void anAnswersHeadersSayWhatsLeft() throws Exception {
        scores.send(fixtures(), BodyHandlers.ofString());

        assertThat(steward.balance("scores-api").remaining()).isEqualTo(587);
        assertThat(steward.balance("scores-api").fromApi()).isTrue();
    }

    @Test
    void sentAsyncToo() {
        scores.sendAsync(fixtures(), BodyHandlers.ofString()).join();

        assertThat(steward.balance("scores-api").remaining()).isEqualTo(587);
    }

    @Test
    void withNothingLeftNothingIsSent() {
        steward.said("scores-api", 0L, 1000L, null);   // the API said 0 left, the reserve too

        Steward.at(Priority.ESSENTIAL, () -> assertThatThrownBy(() -> scores.send(fixtures(), BodyHandlers.ofString()))
                .isInstanceOf(Steward.Refused.class));
        assertThatThrownBy(() -> scores.sendAsync(fixtures(), BodyHandlers.ofString()).join())
                .isInstanceOf(CompletionException.class).hasCauseInstanceOf(Steward.Refused.class);
        assertThat(requests).hasValue(0);
    }

    @Test
    void theApiRefusingAsUsedUpStopsTheNextCalls() throws Exception {
        status = 429;
        retryAfter = "3600";   // an hour: the allowance, not a speed limit

        scores.send(fixtures(), BodyHandlers.ofString());

        assertThat(steward.balance("scores-api").spent()).isZero();   // a refusal isn't counted
        assertThatThrownBy(() -> scores.send(fixtures(), BodyHandlers.ofString())).isInstanceOf(Steward.Refused.class);
        assertThat(requests).hasValue(1);
    }
}
