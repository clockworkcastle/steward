package io.github.clockworkcastle.steward;

import java.io.IOException;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Guards an HTTP client (Spring's RestClient or RestTemplate) for one API: every request is checked before it's sent
 * (refused with an IllegalStateException when the allowance can't take it at the work's priority: Steward.at), and
 * every answer, errors too, is read after for the API's numbers and the call's real cost. The request and the answer
 * go through untouched; a request that gets no answer spends nothing, and neither does one refused as too fast
 * (429 Too Many Requests: a rate limit's, which Steward leaves to a rate limiter), though its headers are still read.
 * An answer the allowance's Charges say is free (an error, or empty: 204 or Content-Length 0) counts 0, unless the
 * API's headers say otherwise.
 * <pre>
 * RestClient trains = builder.requestInterceptor(new StewardGuard(steward, "trains-api", 1)).build();
 * </pre>
 */
public class StewardGuard implements ClientHttpRequestInterceptor {

    private final Steward steward;
    private final String resource;
    private final long cost;

    /** cost: what a request is declared to cost (the API's own numbers, when it gives them, correct it). */
    public StewardGuard(Steward steward, String resource, long cost) {
        this.steward = steward;
        this.resource = resource;
        this.cost = cost;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
        steward.check(resource, cost);   // at Steward.priority(): refused before anything's sent
        steward.pace(resource);          // waits for a free slot, if the API has a speed limit too
        ClientHttpResponse response = execution.execute(request, body);
        if (response.getStatusCode().value() == 429) {
            steward.rateLimited(resource, response.getHeaders()::getFirst);
        } else {
            int status = response.getStatusCode().value();
            boolean empty = status == 204 || response.getHeaders().getContentLength() == 0;
            boolean free = steward.charges(resource).free(status, empty);
            steward.answered(resource, response.getHeaders()::getFirst, free ? 0 : cost);   // the API's headers still win
        }
        return response;
    }
}
