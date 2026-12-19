# Reading

`endpoints.call(...).read(...)` fetches first only when the call is due and affordable, then runs your reader:

```java
List<Fixture> pl = endpoints.call(ScoresApi::fixtures, "PL").read(() -> fixtures.findByLeague("PL"));

StewardEndpoints.Read<List<Fixture>> r = endpoints.call(ScoresApi::fixtures, "PL").readWithInfo(() -> fixtures.findByLeague("PL"));
r.age();       // 2h: "updated 2 hours ago"
r.fetched();   // whether it called the API just now
r.stale();     // older than its @Stale(after), because the allowance was low
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

| To | Write |
|---|---|
| fetch it only if it's due, with no reader | `endpoints.call(ScoresApi::squad, 64).fetchIfDue()` (true if it fetched) |
| ask whether it's due, and why | `endpoints.call(ScoresApi::squad, 65).due()` ("due: never fetched") |
| note a fetch your app made before Steward | `endpoints.call(ScoresApi::fixtures, "PL").fetchedBefore(at)` (only if Steward has none) |
| fetch whatever its age (a Refresh button) | `StewardEndpoints.refetch(() -> …)` |
| never fetch (offline, or saving calls) | `StewardEndpoints.savedOnly(() -> …)` |
| make it due now (you know it changed) | `endpoints.call(ScoresApi::fixtures, "PL").evict()` |
| stale sooner this time (match day) | `endpoints.call(ScoresApi::fixtures, "PL").read(Duration.ofMinutes(10), reader)` |

When only the reserve is left, a due read uses what's saved, up to `stale-if-low` old, rather than refusing.
