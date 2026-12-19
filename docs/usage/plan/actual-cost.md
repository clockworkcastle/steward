# Actual Cost

The actual cost of work, learnt from its runs, in place of your estimated cost, for work that can't be costed in advance: how many calls it makes depends on what happens while it runs. In the
example, a live match is 2 calls a refresh (`/live` and `/stats`), plus one for each event (`/events/{n}`), and nobody
knows how many there will be.

```java
steward.plan().add(new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
        .estimate().cost();   // 132: the average of recent runs
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

Steward learns from the runs it has seen at the same frequency; you only read the result:

| | Actual cost | Estimate for the next run |
|---|---|---|
| Before any run | | **120**: your estimated cost, 2 × 60 refreshes |
| Run 1 (9 events) | 129 | 120: fewer than 3 runs, still your estimate |
| Run 2 (21) | 141 | 120 |
| Run 3 (6) | 126 | **about 132**: the average of 129, 141 and 126 |
| Run 11 on | | the average of the last 10 runs |

- **A new frequency** – refresh every 60 s instead, and it starts again from your estimated cost.
- **An estimate, never a promise** – a busy run costs more than the average, a quiet one less. The calls *remaining* are
  exact; what work *will* cost is not. That's why the lines say "about", and why the reserve exists.
- **Only estimates change** – never a limit, the reserve or your settings.
- **Known costs need no learning** – 5 items = 5 calls: give it its exact count.

## Runs

Run work through Steward, so every call inside counts towards it and its actual cost is learnt.

```java
Job match = new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2));   // a 2-hour match, 60 refreshes
Steward.Ran<Match> ran = steward.run(match, () -> followMatch(id));
ran.spent();     // 129
ran.stopped();   // null, or "Stopped: 1 call needed, 0 remaining (50 kept spare) until it resets"
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

- **All-or-nothing** – refused before it starts unless its most fits.
- **Step-by-step** – stops part way when the next call won't fit, and `stopped()` says why.

Only runs that finish are learnt from.

Work that mustn't stop half way can hold its likely cost while it runs, so other work can't take it:

```java
@Spends("scores-api") @Cost(2) @StepByStep @Held
public record LiveMatch() implements StewardAction {}

steward.run(match, () -> followMatch(id));   // holds about 132 calls; what's unspent is released at the end
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>
