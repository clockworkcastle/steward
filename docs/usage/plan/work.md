# Work

What goes into a [plan](plans.md): an action you declare, run as a job, or the calls your app lists for one.

## Actions

Name each kind of work once, and Steward can price it, check it and learn what it really costs. Most work is more than
one call: a batch across several items, or a job that keeps calling for an hour or two. Things your app only notices,
such as a game finishing, are actions too: they cost nothing, but they can make saved data out of date.

A class of its own, usually a record whose fields say what it's about. One that spends calls says which allowance and
what one costs; one that costs nothing needs nothing more.

<!-- code-tabs -->

```java
@Spends("scores-api") @Cost(1)                                           // 1 per competition
public record Fixtures() implements StewardAction {}

@Spends("scores-api") @Cost(1) @AtMost                                     // 1 per page, up to that many
@RunsAt(OPTIONAL)
public record LastSeason() implements StewardAction {}

@Spends("scores-api") @Cost(2) @StepByStep @Held                     // 2 per refresh: /live, /stats
public record LiveMatch() implements StewardAction {}

@Spends("scores-api") @Cost(2)
public record LiveRefresh(long game, String league) implements StewardAction {}

public record GameFinished(String league, long game, List<Long> team) implements StewardAction {}   // costs nothing
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

#### Annotations

| Annotation | What it sets | Required | Default |
|---|---|---|---|
| `@Spends("scores-api")` | which allowance it spends: without it, it costs nothing | for one that spends | costs nothing |
| `@Cost(2)` | your estimated cost of one; runs then learn the [actual cost](actual-cost.md). Or `@CostEach` on a field, or your own `cost()` | no | 1 |
| `@RunsAt(OPTIONAL)` | the [priority](../spend/priorities.md) it runs at (`OPTIONAL` by static import from `Priority`) | no | `NORMAL` |
| `@StepByStep` | each call checked; it stops when the next won't fit | no | all-or-nothing |
| `@AtMost` | its units are a most, not an exact count ("up to 40 calls") | no | exact |
| `@Held` | [holds its likely cost](actual-cost.md#runs) while it runs, so other work can't take it | no | holds nothing |

<!-- /code-tabs -->

Its name is the class's in kebab case (`live-refresh`), shown in estimates, breakdowns and the
[web API](../web-api.md). On a class, `@Spends` takes only the allowance: a cost there stops the start ("Fixtures: @Spends
cost is for methods; use @Cost").

- **Once** – an action on its own is work: `plan.add(new Fixtures())`.
- **Units** – `steward.run(new LastSeason().times(6), work)` runs it for 6 units; `times(6, settings)` keeps its
  learnt cost apart for those settings. The web API takes `?units=6` for it too.
- **Repeated** – `new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2))` is 60 refreshes.
- **A cost of its own** – one that depends on its fields: `@CostEach` on a field (`@CostEach List<String> markets`),
  or a `cost()` method (`return commentary ? 3 : 2;`).
- **A calls list** – `Calls.of(LastSeason.class, () -> ...)` lists the calls it would make.
- **What it's likely to cost** – `steward.estimate(new LiveRefresh(42, "PL").times(1, settings)).likely()`, and
  `most()` for the highest lately.

What Steward knows about an action (its allowance, name, cost of one, priority, "up to") is an `ActionInfo`, which it
hands out to read (`job.action()`, `calls.action()`); your app declares actions as classes, never as one of these.

You choose what one is: an item, a page, a refresh. Without step by step, an action is all-or-nothing: refused before
it starts unless its most fits. Either way, say how many times as a [job](#jobs) wherever that work comes up:
[Plans](plans.md), [Asking First](plans.md#asking-first), [Runs](actual-cost.md#runs) (which learn the [actual cost](actual-cost.md)),
[Usage Level](../spend/balance.md#usage-level) and [Calls](#calls). The calls inside are counted either way.

### Run Or Publish

An action class that spends calls is run: Steward checks it fits, runs your code, and counts its calls. One that costs
nothing is published, when your app notices it. Either way, once it has happened, endpoints that are
[stale on](../fetch/when-its-due.md) it go stale:

```java
steward.run(new LiveRefresh(42, "PL"), () -> scores.live(42));        // checked, run, counted; then it has happened
steward.publish(new GameFinished("PL", 5512, List.of(64L, 65L)));     // free: it happened
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

In Spring Boot, publishing it as a Spring event does the same: `publisher.publishEvent(new GameFinished(...))`. A run
that's refused or stops early hasn't happened.

### What It Sets Off

A plan of an action counts its own cost and the calls it [fetches straight away](../fetch/when-its-due.md), so the estimate is
what it will really spend, and even a free action has one when it sets fetches off:

```java
steward.plan().add(new LiveRefresh(42, "PL")).estimate();                      // 2, and stats(42) fetched now: 3 calls
steward.plan().add(new GameFinished("PL", 5512, List.of(64L))).estimate();    // only what it fetches now: 1 call
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

Calls that only go stale add nothing until they're fetched.

### Jobs

The action is what one costs; the job is how many. Say it the way you know it:

| You know | Write | Such as |
|---|---|---|
| the exact calls | [`Calls`](#calls) | the competitions due for a refresh: Steward counts them |
| just how many | `.times(count)` | 5 pages of last season |
| how often, for how long | `.every(frequency).over(span)` | a live match: nobody knows its calls in advance |


```java
int count = 5;                                                  // how many this time: 5 competitions
new Fixtures().times(count);

int seconds = 120;                                              // refresh every 120 s
new LiveMatch().every(Duration.ofSeconds(seconds)).over(Duration.ofHours(2));   // for 2 hours: 60 refreshes
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

- **Once** – an action on its own counts as one: `.add(new Fixtures())`.
- **Repeated work** – `every(...).over(...)` works out the count (rounded down, at least 1), and its
  [actual cost](actual-cost.md) is learnt separately for each frequency.
- **A setting that changes how many** – work out the count in your app and pass it to `times(count)`.
- **A setting that changes what one costs** – declare another action, such as one with full detail and one without, and
  pick the one the setting asks for.

## Calls

An action's calls this time: your app lists the calls its work will make, in order, each due or not, built from its own
data and settings each time it's asked. Steward counts them, so a [plan](plans.md) needs no `times(...)`, and answers what
a person sees: the action's priority, the unit, how many are due, their order and what the due ones cost.

```java
Calls squads = Calls.of(SQUADS, () -> teams.playingSoon().stream()
        .map(t -> new Calls.Entry(t.name() + " · squad", "players and their season stats", t.nextGameDay(),
                t.squadIsOld(), t.squadIsOld() ? null : "saved after their last game"))
        .toList());

steward.plan().add(squads).estimate().text();          // the due ones: "up to 2 calls · 902 remaining · fits 451 times"
steward.plan().add(squads).all().estimate().text();    // every one, as if nothing were saved: "up to 3 calls · …"

Calls.Breakdown a = squads.breakdown(steward);       // the same as a plan's breakdown() gives for it
a.priority();   // NORMAL
a.due();        // 2 (of a.total(): 3)
a.cost();       // "up to 2 calls"
a.calls();      // Brentford · squad (not due: saved after their last game), 1. Peterborough · squad, 2. Oxford · squad
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

- **Due or all** – a plan counts the due calls (what running it now costs); `all()` counts every one listed (what it
  costs from fresh, for a settings page). Jobs from `times` and `every`/`over` count the same either way.
- **In order** – list the calls in the order your work makes them. The due ones are numbered from 1 in that order,
  which is the order What Fits cuts them in.
- **Due or not** – a call that isn't due (what's saved is still current) is listed but not counted; say why with its
  last argument, or leave it null.
- **Nothing spent** – counting and pricing make no calls and hold nothing. Build the list from what's saved, never
  by calling the API.

Declared as a Spring bean, its calls are also on the [Actuator Endpoint](../../monitoring.md#actuator-endpoint) at
`/actuator/steward/{resource}/{action}`.
