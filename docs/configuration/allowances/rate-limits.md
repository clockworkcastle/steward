# Rate Limits

Some APIs limit speed as well as the total: 1,000 a day **and** 10 a minute. Declare it on the allowance:

<!-- tabs: on the docs site, these are tabs -->

## In application.yaml

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      pace: 10/minute            # default: none
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `pace` | a speed limit as well as the total (such as `10/minute`, `2/second`; `Pace.perMinute(10)`) | no | none |
| `pace-wait` | the longest a call waits for a free slot (such as `5s`) | no | a minute |

<!-- /code-tabs -->

## In A Class

<!-- code-tabs -->

```java
public Pace pace() { return Pace.perMinute(10); }   // default: none
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `.waitingAtMost(Duration)` | the longest a call waits for a free slot (such as `5s`) | no | a minute |
| `pace()` | a speed limit as well as the total (such as `10/minute`, `2/second`; `Pace.perMinute(10)`) | no | none |

<!-- /code-tabs -->

<!-- /tabs -->

A call past the pace waits for the next free slot, up to a minute. One that would wait longer is refused:

```
Too fast: 10 calls a minute, the next can go in 40 s
```

- **Shorter waits** – `Pace.perMinute(10).waitingAtMost(Duration.ofSeconds(5))`.
- **Per second** – `Pace.perSecond(2)`.

It's a simple window, for one app. For bursts, several windows or retries, use a rate limiter such as Bucket4j
beside Steward.
