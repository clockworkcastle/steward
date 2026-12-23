# When The API Refuses A Call

Sometimes Steward thinks there's room and the API says no: another app used the rest, or the count drifted. Steward
doesn't count the refused call, and puts its count right straight away:

1. **From the refusal's usage headers** – if it has them.
2. **Else from the usage check** – if there is one.
3. **Else by sending nothing** – until the refusal's `Retry-After`, or the reset.

Which responses mean "used up" is the allowance's to say. By default it's a `429` whose `Retry-After` is more than a
minute away (a shorter one is a [rate limit](rate-limits.md)'s). An API that says it differently names it:

<!-- tabs: on the docs site, these are tabs -->

## In application.yaml

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      used-up-status: 401        # an API that responds with 401
      used-up-retry-after: 0s    # whatever its Retry-After
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `used-up-status`, `used-up-retry-after` | which responses mean the API refused a call as used up (such as `401`, `0s`: any `Retry-After`) | no | 429, over 60s |

<!-- /code-tabs -->

## In A Class

<!-- code-tabs -->

```java
public boolean usedUp(int status, Long retryAfterSeconds) { return status == 401; }   // an API that responds with 401
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `usedUp(status, retryAfter)` | which responses mean the API refused a call as used up (such as `401`, `0s`: any `Retry-After`) | no | 429, over 60s |

<!-- /code-tabs -->

<!-- /tabs -->
