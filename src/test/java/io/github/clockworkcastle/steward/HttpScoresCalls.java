package io.github.clockworkcastle.steward;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;

/**
 * The docs' Java HttpClient way: the app's own class for a {@code @StewardApi} interface, sending each request
 * through a Java HttpClient (wrapped by Steward, so each request is counted from the API's response). Only fixtures
 * goes over HTTP here; the API is the JDK's own server on 127.0.0.1, so no real API is called.
 */
class HttpScoresCalls implements ScoresCalls {

    /** A made-up Football Scores API: GET /fixtures/{league} answers one game, with what's remaining in its headers. */
    static final class Api implements AutoCloseable {
        final HttpServer server;
        final AtomicInteger requests = new AtomicInteger();
        volatile String remaining;                     // null: the API says nothing

        Api(String remaining) {
            this.remaining = remaining;
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            server.createContext("/fixtures/", exchange -> {
                requests.incrementAndGet();
                String league = exchange.getRequestURI().getPath().substring("/fixtures/".length());
                if (remaining != null) {
                    exchange.getResponseHeaders().add("X-RateLimit-Remaining", remaining);
                    exchange.getResponseHeaders().add("X-RateLimit-Limit", "1000");
                }
                byte[] body = (league + " game").getBytes();
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
        }

        String url() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }

    private final HttpClient http;
    private final String base;

    HttpScoresCalls(HttpClient http, String base) {
        this.http = http;
        this.base = base;
    }

    public List<String> fixtures(String league) { return List.of(send("/fixtures/" + league)); }
    public List<String> results(String league, int page) { throw new UnsupportedOperationException(); }
    public List<String> odds(String event, List<String> markets, List<String> regions) { throw new UnsupportedOperationException(); }
    public Usage usage() { throw new UnsupportedOperationException(); }

    private String send(String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + path)).build();
        try {
            return http.send(request, BodyHandlers.ofString()).body();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
