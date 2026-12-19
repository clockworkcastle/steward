# Usage Headers

Many APIs say in every response how much is remaining, in its HTTP headers. Steward reads them, so its count matches the
API's. Without them, Steward counts each call itself, which can [drift](../../usage.md#when-the-count-can-drift) from the API's
count.

## Which Headers

Check your API's documentation for which it sends, and set `headers` on its [allowance](../allowances.md):

| In `application.yaml` | In a class | What the API sends |
|---|---|---|
| `x-ratelimit` | `Headers.X_RATELIMIT` | `X-RateLimit-Remaining`, `-Limit`, `-Reset`: a convention many APIs follow (GitHub's, for one), not a formal standard |
| `ietf-structured` | `Headers.IETF_STRUCTURED` | `RateLimit: "default";r=15;t=23`: the IETF's draft standard in its current form |
| `ietf` | `Headers.IETF` | `RateLimit-Remaining`, `-Limit`, `-Reset`: the draft's earlier form |
| `none` (default) | `Headers.NONE` | nothing: Steward counts each call itself |

Name the headers for the **day's or month's** allowance, not a per-minute [rate limit](rate-limits.md)'s.

## Its Own Header Names

An API with its own names: name each one it sends. Every part is optional.

<!-- tabs: on the docs site, these are tabs -->

### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      remaining-header: x-calls-remaining    # what's remaining
      limit-header: x-calls-limit  # the limit
      used-header: x-calls-used    # or what's used: limit = remaining + used
      cost-header: x-call-cost     # what this one call cost
      reset-header: x-calls-reset  # when it starts again ...
      reset-format: epoch-seconds  # ... as epoch-seconds, seconds-from-now or iso-8601
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

#### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `headers` | which standard headers it sends: `x-ratelimit`, `ietf`, `ietf-structured`, `none` | no | `none`: Steward counts |
| `remaining-header`, `limit-header`, `used-header`, `cost-header` | its own header names | no | none |
| `reset-header`, `reset-format` | the header saying when it starts again, and its format: `epoch-seconds`, `seconds-from-now`, `iso-8601` | no | none; `epoch-seconds` |

<!-- /code-tabs -->

### In A Class

<!-- code-tabs -->

```java
public Headers headers() {
    return Headers.remaining("x-calls-remaining")                                   // what's remaining
            .withLimit("x-calls-limit")                                   // the limit
            .withUsed("x-calls-used")                                     // or what's used: limit = remaining + used
            .withReset("x-calls-reset", Headers.Reset.EPOCH_SECONDS)      // when it starts again
            .withCost("x-call-cost");                                     // what this one call cost
}
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

#### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `.withReset(name, Headers.Reset...)` | the header saying when it starts again, and its format: `epoch-seconds`, `seconds-from-now`, `iso-8601` | no | none; `epoch-seconds` |
| `headers()` | which standard headers it sends: `x-ratelimit`, `ietf`, `ietf-structured`, `none` | no | `none`: Steward counts |
| `Headers.remaining(...)`, `.withLimit`, `.withUsed`, `.withCost` | its own header names | no | none |

<!-- /code-tabs -->

`Headers.Reset` is `EPOCH_SECONDS`, `SECONDS_FROM_NOW` or `ISO_8601`.

<!-- /tabs -->

An API that reports what's remaining and used, but not the limit, names both: the limit is the two added up.

## Not In A Header

Some APIs say what's remaining in the response body instead. The interceptor can't see the body, so pass the numbers on
yourself; Steward treats them exactly like headers:

```java
Fixtures f = scores.get().uri("/fixtures/{league}", "PL").retrieve().body(Fixtures.class);
steward.hooks().said("scores-api", f.rateLimit().remaining(), f.rateLimit().limit(), f.rateLimit().resetsAt());
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

An API that says nothing in its responses can still have a [usage endpoint](usage-check.md), or
Steward counts the calls itself.
