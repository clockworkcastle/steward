package io.github.clockworkcastle.steward;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Spends an allowance on an HTTP client's calls to one API (Spring's RestClient or RestTemplate): every request your
 * app sends is checked before it goes (refused with Steward.Refused when the allowance can't take it at the work's
 * priority: Steward.at), and every answer, errors too, is read after for the API's numbers and the call's real cost.
 * The request and the answer go through untouched; a request that gets no answer spends nothing.
 * <ul>
 * <li>A 429 Too Many Requests is a speed limit's: nothing spent, though its headers are still read.
 * <li>An answer the allowance says means "used up" (Allowance.usedUp) isn't counted either, and puts Steward's count
 * right: from its headers, else the usage check, else nothing is sent until its Retry-After or the reset.
 * <li>An answer the allowance's Charges say is free (an error, or empty: 204 or Content-Length 0) counts 0, unless
 * the API's headers say otherwise.
 * </ul>
 * <pre>
 * RestClient scores = builder.requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1)).build();
 * </pre>
 */
public class AllowanceInterceptor implements ClientHttpRequestInterceptor {

    private final Steward steward;
    private final String resource;
    private final long cost;

    /** cost: what a request is declared to cost (the API's own numbers, when it gives them, correct it). */
    public AllowanceInterceptor(Steward steward, String resource, long cost) {
        this.steward = steward;
        this.resource = resource;
        this.cost = cost;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
        steward.check(resource, cost);   // at Steward.priority(): refused before anything's sent
        steward.pace(resource);          // waits for a free slot, if the API has a speed limit too
        ClientHttpResponse response = execution.execute(request, body);
        int status = response.getStatusCode().value();
        Long retryAfter = steward.retryAfterSeconds(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
        if (steward.usedUp(resource, status, retryAfter)) {
            steward.refusedByApi(resource, response.getHeaders()::getFirst, retryAfter);
        } else if (status == 429) {
            steward.rateLimited(resource, response.getHeaders()::getFirst);
        } else {
            boolean empty = status == 204 || response.getHeaders().getContentLength() == 0;
            boolean free = steward.charges(resource).free(status, empty);
            steward.answered(resource, response.getHeaders()::getFirst, free ? 0 : cost);   // the API's headers still win
        }
        return response;
    }
}
