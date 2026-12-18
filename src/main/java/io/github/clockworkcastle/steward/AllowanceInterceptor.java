package io.github.clockworkcastle.steward;

import java.io.IOException;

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
 * <li>An answer the allowance says means "used up" (StewardAllowance.usedUp) isn't counted either, and puts Steward's count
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
        long cost = Declared.cost(this.cost);   // an endpoint's own (@Cost, or learnt), else this
        steward.check(resource, cost);   // at Steward.priority(): refused before anything's sent
        if (!Declared.GUARDED.isBound()) {
            steward.pace(resource);      // waits for a free slot, if the API has a speed limit too (a call defined by hand paces itself)
        }
        ClientHttpResponse response = execution.execute(request, body);
        boolean empty = response.getStatusCode().value() == 204 || response.getHeaders().getContentLength() == 0;
        Answers.read(steward, resource, cost, response.getStatusCode().value(), response.getHeaders()::getFirst, empty);
        if (Declared.GUARDED.isBound()) {
            Declared.GUARDED.get().set(true);                     // counted here: the call defined by hand doesn't count it again
        }
        return response;
    }
}
