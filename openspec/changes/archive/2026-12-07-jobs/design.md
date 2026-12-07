# Design

## Context

`Action` is a record (resource, name, estimatedCost, mode, priority, upTo, holds) built with `Action.of(...)` and
chained options (`stepByStep()`, `at(p)`, `ranged()`, `reserved()`). `Steward` takes `(Action, long units, String
settings)` in `run`, `estimate`, `room`, `offer`, `level`, `likely`, `most`; `Plan.add` likewise. `Learnt` keys runs by
`Learnt.key(settings)` (`""` for none). `Steward.java` is at 594 lines; `ClassSizeTest` fails above 600.

## Goals / Non-Goals

**Goals:** one value for one piece of work; no number that looks like a second cost; no settings text; the count
worked out for repeated work; old calls still compile until 1.0.

**Non-Goals:** changing how costs are learnt (last 10 runs, 3 needed), or what is printed.

## Decisions

- **`Job` is a record:** `Job(Action action, long count, Duration every)`.
  `Action.times(n)` and `Action.every(d).over(span)` make one.
  `every(d)` returns a small `Action.Every` that only offers `over(span)`, so a frequency can't be passed without a span.
- **Count from every/over:** `span / every`, rounded down, at least 1 (2 h every 120 s → 60). `times(n)` needs
  `n >= 0`; `every` and `over` must be positive. Anything else is an `IllegalArgumentException`.
- **The learnt-cost key** is `every <seconds> s` for repeated work, else empty, as today. Old string settings are
  stored as given, so the deprecated forms keep their history.
- **Settings:** one that changes how many is the app's count; one that changes what one costs is another action (the
  betting app's commentary on/off already is). So no `with`/`costing`; added later only if a real case needs it.
- **An action on its own is once:** `Action` and `Job` both implement a sealed `Work` interface with `job()`;
  `Plan.add`, `afterTheReset`, `run`, `room` and `level` take `Work`. So `add(DAILY_SYNC)` and `add(FIXTURES.times(5))`
  are one method.
- **The plan is the only way to estimate or confirm.** A single estimate was a plan of one, and `plan(resource)`
  repeated what the jobs already say. `steward.plan()` takes the resource from the first job added; a job on another
  resource is an `IllegalArgumentException`. Reading an empty plan is an `IllegalStateException`.
- **`Plan.estimate()`** returns the same `Plan.Total` as `total()` did, and **`Plan.confirmation()`** the same `Offer`
  as `offer()` did, so only the method names move; the type names stay (out of scope).
- **`Plan.Total` gains `remaining` and `howMany`** (the plan's cost against what's available, at the plan's lowest
  priority; "about" for learnt costs, counted at the most for "up to"). `available` stays. `howMany` replaces
  `steward.room`, whose name said nothing; `Level.times` becomes `howMany` so `times` only ever builds a job.
- **One job's line keeps its wording:** a plan of one job reads as `steward.estimate` did ("5 calls · 902 remaining",
  "up to 75 calls · …"); two or more read as a plan ("125 calls · fits · 777 to spare"). How many more fit is added when it is more than
  1 ("· fits 8 times").
- **Old forms** become one-line deprecated methods that build a `Job` with the settings string as its key and call the
  new ones. To stay under 600 lines, `likely`/`most` move behind `Learnt` (or into a small `Jobs` helper) rather than
  adding a line limit exception.
- **Names** were chosen with the user: `times`, `every`/`over` (a `Duration`); `count` and `seconds` in docs.
  Rejected: `variant`, `setting`, `per`, `using`, and `with`/`costing` altogether (settings are the count or the action).

## Risks / Trade-offs

- Learnt costs under the old text keys aren't reused by new-style calls → they restart once; noted in the CHANGELOG.
