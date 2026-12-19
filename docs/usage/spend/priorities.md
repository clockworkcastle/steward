# Priorities

Run work at a priority, and when a limit runs low the less important work stops first: what a person is waiting for
goes on, background work waits.

After a restart with the count kept in memory, optional work waits until Steward has heard the API's own count (from a
response's headers or the [usage check](../../configuration/allowances/usage-check.md)): until then it can't know how much is really left. In tests, use
[`Steward.forTests`](../../testing.md).

```java
Steward.at(Priority.ESSENTIAL, () -> liveScore(matchId));    // GET /matches/{id}/live: may spend the 50 kept spare
Steward.at(Priority.OPTIONAL, () -> loadLastSeason("PL"));   // GET /results pages: stops once 30% is remaining
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

Every call made inside `Steward.at(...)`, however deep in your code, is checked at that priority. Calls outside it
are `NORMAL`.

- **`ESSENTIAL`** – goes while anything's remaining, the reserve too. What a person is waiting for right now.
- **`NORMAL`** (default) – goes while more than the reserve is remaining. Everyday work.
- **`OPTIONAL`** – goes while more than 30% is remaining. Work that can wait, such as a one-off backfill.

With 1,000 a day, 50 kept spare and optional work stopping at 30%, each priority may spend down to its own line:

```mermaid
flowchart LR
    A["1,000 remaining"] -->|optional work stops at 300| B["300 remaining"]
    B -->|normal work stops at 50| C["50 remaining: the reserve"]
    C -->|only essential work| D["0 remaining"]
```

At 0 Steward stops, even for essential work. It doesn't send calls and wait for the API to refuse them, because some
APIs don't refuse past their free amount: they bill for it (Google Maps Platform, for one). The reserve and the 30%
are set on the [allowance](../../configuration/allowances.md) (`reserve`, `optional-floor`).
