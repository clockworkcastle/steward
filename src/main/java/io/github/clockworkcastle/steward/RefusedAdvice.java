package io.github.clockworkcastle.steward;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * In a Spring web app, a call Steward refused answers 503 Service Unavailable: an RFC 9457 Problem Detail with the
 * reason ("5 calls needed, 3 left until it resets") and a Retry-After in seconds, when it's known. Made by
 * StewardAutoConfiguration in web apps only, last in order (and registered after the app's own beans), so an app's own
 * handler for it, or for IllegalStateException, wins.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class RefusedAdvice {

    @ExceptionHandler(Steward.Refused.class)
    public ResponseEntity<ProblemDetail> refused(Steward.Refused refused) {
        ResponseEntity.BodyBuilder answer = ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE);
        if (refused.retryAfter() != null) {
            answer.header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, (refused.retryAfter().toMillis() + 999) / 1000)));
        }
        return answer.body(ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, refused.getMessage()));
    }
}
