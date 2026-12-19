# Usage Check

Some APIs have an endpoint that says how much is remaining, such as the example's `GET /usage`. Steward asks it to put
its own count right. Give the allowance its address, or a class that asks it:

<!-- tabs: on the docs site, these are tabs -->

## In application.yaml

Its address; Steward sends a GET there (not counted as a call) and reads the response with the allowance's own
headers:

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      headers: x-ratelimit
      usage-url: https://api.football-scores.example/usage
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `recheck-after` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `steward.catch-up-on-start` | ask each API's usage check at start-up; `false` in tests | no | `true` |
| `usage-cost` | what one usage check costs, counted each time | no | 0 |
| `usage-url` | the API's usage endpoint, asked for its own count | no | none |

<!-- /code-tabs -->

## In A Class

For a check that needs more, such as a key kept in your app's database, with a client that isn't connected to
Steward (the check isn't a call):

<!-- code-tabs -->

```java
public Count usage() {
    Usage u = usageClient.get().uri("/usage").retrieve().body(Usage.class);   // GET /usage: what the API says is remaining
    return new Count(u.remaining(), u.limit(), u.resetsAt());
}
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `recheckAfter()` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `usage()` | the API's usage endpoint, asked for its own count | no | none |
| `usageCost()` | what one usage check costs, counted each time | no | 0 |

<!-- /code-tabs -->

<!-- /tabs -->

Steward asks the usage check:

- **At start-up** – when it keeps its count in memory and doesn't know (`steward.catch-up-on-start: false` turns
  this off, for tests).
- **When the API refuses a call.**
- **Before a decision** (a call, an estimate, how many more fit, spare capacity, a plan) – once the API's own number
  is older than `recheckAfter()`: 15 minutes by default.

It never asks for a plain read (`now`, `all`, `available`), or while responses keep bringing the API's number. If the
API bills past its free amount rather than refusing, make `recheckAfter()` a minute or two, as long as its usage check
is free.

The limit you declare works the same way: it's the fallback until the API says its own, in its headers or its usage
check. Buy a bigger plan, and Steward follows the API.
