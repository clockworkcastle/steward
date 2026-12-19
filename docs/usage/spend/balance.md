# Balance

What's been spent and what's remaining. These are Steward's own numbers, kept up to date from every response, so
reading them never calls the API. [Where the count comes from](../../usage.md#how-calls-are-counted) and
[what each warning means](../../troubleshooting.md#warnings) are explained elsewhere.

```java
Steward.Balance b = steward.balance("scores-api");
b.remaining();   // 952
b.spent();       // 48
b.available();   // 902: remaining less the reserve
b.resetsAt();    // 2026-12-05T00:00:00Z
b.fromApi();     // true: "remaining" is the API's own count, not Steward's
b.warnings();    // anything that doesn't add up (Warnings)

steward.all();   // every allowance's balance, in the order declared
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

To ask the API itself now, call `steward.hooks().catchUp("scores-api")`. It asks the allowance's
[usage endpoint](../../configuration/allowances/usage-check.md), if it has one, and the next balance shows the API's own count.

## Spare Capacity

Background work that only needs to run when the calls are there (refreshing data nobody asked for yet, backfilling)
can ask whether now is a good time:

```java
Estimate e = steward.estimate(new LastSeason().times(40));   // a @RunsAt(OPTIONAL) action
if (e.affordable()) loadLastSeason("PL");                    // plenty remaining: go ahead
if (e.useItOrLoseIt()) refreshSquads();                      // lots unused, and the reset is near
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

- **`affordable()`** – there's enough remaining at its priority.
- **`useItOrLoseIt()`** – lots is unused and the reset is near: it would go to waste anyway.

## Usage Level

To show a person how heavy their settings are on an allowance ("High Usage"), give Steward what one run costs and your
own bands, in runs per period, to its [estimate](../plan/plans.md#estimate). Steward answers the level and a line; the words and colours
are yours.

```java
Level l = steward.estimate(new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
        .level(Level.Bands.of(10, 5));   // a live match: about 132 calls, at a run's likely cost
l.kind();    // MEDIUM (10 or more a day is LOW, 5 or more MEDIUM, fewer HIGH)
l.howMany(); // 7
l.text();    // "about 7 a day at 132 calls each"

steward.estimate("scores-api", 132).level(Level.Bands.of(10, 5));   // the same for a cost you know
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

- **A run that costs nothing** is NONE (no usage).
- **`left`** is how many more runs fit in what's left now (its reserve kept): "5 more matches today".
- **Inside `Steward.as`** on a pooled allowance with a per-user limit, it's the person's limit that's covered.

To know whether an allowance will last the period, `steward.forecast("scores-api")` gives when it would run out at the
rate spent so far (`runsOutAt`, null when it lasts or it's too early to tell) and what the period would spend in all.
The same shows as a [warning](../../troubleshooting.md#warnings) once it's heading for empty.
