# When A Call Is Refused

When the allowance can't take a call at its priority, it throws `Steward.Refused` (an `IllegalStateException`)
where your code made the call, before anything is sent. Its message says why, and `retryAfter()` when it could go:
the reset, the API's `Retry-After`, or the next free slot.

```
1 call needed, 0 remaining (50 kept spare) until it resets
```

## In A Web Request

Nothing to write: Steward responds with `503 Service Unavailable`, with the reason as a Problem Detail (RFC 9457) and a
`Retry-After`, so the page can show it.

```
HTTP/1.1 503 Service Unavailable
Retry-After: 3600
Content-Type: application/problem+json

{"type": "about:blank", "title": "Service Unavailable", "status": 503, "detail": "1 call needed, 0 remaining (50 kept spare) until it resets"}
```

To respond differently, your own handler wins:

```java
@RestControllerAdvice
class ApiLimits {

    @ExceptionHandler(Steward.Refused.class)
    ResponseEntity<String> refused(Steward.Refused e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfter().toSeconds()))
                .body("Out of calls for today: " + e.getMessage());
    }
}
```

## In A Scheduled Job

Catch it, and try again once it could go:

```java
@Scheduled(fixedRate = 30, timeUnit = TimeUnit.MINUTES)
void refresh() {
    try {
        scores.fixtures("PL");
    } catch (Steward.Refused low) {
        log.info("Skipping this refresh: {}", low.getMessage());          // the next run tries again
    }
}
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

## With Endpoints

Often there's nothing to catch. A [read](../fetch/reading.md) that's due but can't be afforded uses what's saved, up to
`stale-if-low` old, and only throws when there's nothing recent enough; a plan's `run()` doesn't throw at all, it
says why it stopped:

```java
StewardEndpoints.Read<List<Fixture>> r = endpoints.call(ScoresApi::fixtures, "PL").readWithInfo(() -> fixtures.findByLeague("PL"));
r.stale();          // true: the allowance was low, so this is the saved copy

Steward.Ran<Integer> ran = steward.plan().add(endpoints.calls(ScoresApi::squad)).run();
ran.stopped();      // "Stopped: 1 call needed, 0 remaining until it resets", or null
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>
