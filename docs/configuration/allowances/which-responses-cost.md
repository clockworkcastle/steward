# Which Responses Cost

If the API says what a call cost (in its headers), Steward uses that. If not, every response counts as your estimated
cost, unless you say which responses are free:

<!-- tabs: on the docs site, these are tabs -->

## In application.yaml

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      charges: not-for-empty     # empty responses (204, or no body) are free
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `charges` | which responses cost: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |

<!-- /code-tabs -->

## In A Class

<!-- code-tabs -->

```java
public Charges charges() { return Charges.NOT_FOR_EMPTY; }
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `charges()` | which responses cost: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |

<!-- /code-tabs -->

<!-- /tabs -->

- **`ALWAYS`** (default) – every response costs.
- **`NOT_FOR_ERRORS`** – errors (4xx, 5xx) are free.
- **`NOT_FOR_EMPTY`** – empty responses (204, or no body) are free.
- **`ONLY_WITH_DATA`** – errors and empty responses are free.

When only your app can tell, count from the response:

```java
steward.spend("scores-api").costAtMost(1).run(() -> client.results(team), r -> r.isEmpty() ? 0 : 1);
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

A `429 Too Many Requests` never counts: the call was refused, not used.
