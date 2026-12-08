package io.github.clockworkcastle.steward;

import java.io.IOException;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;

/**
 * Spends an allowance on the JDK's own HTTP client (java.net.http.HttpClient), for apps without Spring: every request is
 * checked before it's sent (refused with Steward.Refused when the allowance can't take it at the work's priority:
 * Steward.at), and every answer is read after for the API's numbers and the call's real cost, as AllowanceInterceptor
 * does for Spring's clients. It is an HttpClient, so it goes wherever one does; everything but sending is the wrapped
 * client's.
 * <pre>
 * HttpClient scores = new AllowanceHttpClient(HttpClient.newHttpClient(), steward, "scores-api", 1);
 * scores.send(request, BodyHandlers.ofString());   // checked, sent, counted
 * </pre>
 * sendAsync checks (and keeps the API's pace) on the calling thread; a refusal comes back as a failed future.
 */
public class AllowanceHttpClient extends HttpClient {

    private final HttpClient client;
    private final Steward steward;
    private final String resource;
    private final long cost;

    /** cost: what a request is declared to cost (the API's own numbers, when it gives them, correct it). */
    public AllowanceHttpClient(HttpClient client, Steward steward, String resource, long cost) {
        this.client = client;
        this.steward = steward;
        this.resource = resource;
        this.cost = cost;
    }

    @Override
    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) throws IOException, InterruptedException {
        long cost = Declared.cost(this.cost);
        java.util.concurrent.atomic.AtomicBoolean guarded = Declared.GUARDED.isBound() ? Declared.GUARDED.get() : null;
        steward.check(resource, cost);   // at Steward.priority(): refused before anything's sent
        if (guarded == null) {
            steward.pace(resource);      // a call defined by hand paces itself
        }
        return read(client.send(request, handler), cost, guarded);
    }

    @Override
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> handler) {
        return sendAsync(request, handler, null);
    }

    @Override
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> handler,
            HttpResponse.PushPromiseHandler<T> push) {
        long cost = Declared.cost(this.cost);
        java.util.concurrent.atomic.AtomicBoolean guarded = Declared.GUARDED.isBound() ? Declared.GUARDED.get() : null;
        try {
            steward.check(resource, cost);
            if (guarded == null) {
                steward.pace(resource);
            }
        } catch (Steward.Refused refused) {
            return CompletableFuture.failedFuture(refused);
        }
        return client.sendAsync(request, handler, push).thenApply(r -> read(r, cost, guarded));
    }

    /** guarded: a call defined by hand's flag, set once this counts it (captured, as the answer may come on another thread). */
    private <T> HttpResponse<T> read(HttpResponse<T> response, long cost, java.util.concurrent.atomic.AtomicBoolean guarded) {
        boolean empty = response.statusCode() == 204
                || response.headers().firstValueAsLong("Content-Length").orElse(-1) == 0;
        Answers.read(steward, resource, cost, response.statusCode(), name -> response.headers().firstValue(name).orElse(null), empty);
        if (guarded != null) {
            guarded.set(true);
        }
        return response;
    }

    @Override public Optional<CookieHandler> cookieHandler() { return client.cookieHandler(); }
    @Override public Optional<Duration> connectTimeout() { return client.connectTimeout(); }
    @Override public Redirect followRedirects() { return client.followRedirects(); }
    @Override public Optional<ProxySelector> proxy() { return client.proxy(); }
    @Override public SSLContext sslContext() { return client.sslContext(); }
    @Override public SSLParameters sslParameters() { return client.sslParameters(); }
    @Override public Optional<Authenticator> authenticator() { return client.authenticator(); }
    @Override public Version version() { return client.version(); }
    @Override public Optional<Executor> executor() { return client.executor(); }
    @Override public WebSocket.Builder newWebSocketBuilder() { return client.newWebSocketBuilder(); }
    @Override public void shutdown() { client.shutdown(); }
    @Override public boolean awaitTermination(Duration duration) throws InterruptedException { return client.awaitTermination(duration); }
    @Override public boolean isTerminated() { return client.isTerminated(); }
    @Override public void shutdownNow() { client.shutdownNow(); }
    @Override public void close() { client.close(); }
}
