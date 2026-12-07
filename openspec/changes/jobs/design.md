# Design

## Context

`Action` is a record (resource, name, estimatedCost, mode, priority, upTo, holds) built with `Action.of(...)` and
chained options (`stepByStep()`, `at(p)`, `ranged()`, `reserved()`). `Steward` takes `(Action, long units, String
settings)` in `run`, `estimate`, `room`, `offer`, `level`, `likely`, `most`; `Plan.add` likewise. `Learnt` keys runs by
`Learnt.key(settings)` (`""` for none). `Steward.java` is at 594 lines; `ClassSizeTest` fails above 600.

## Goals / Non-Goals

**Goals:** one value for one piece of work; no number that looks like a second cost; typed settings; the count
worked out for repeated work; old calls still compile until 1.0.

**Non-Goals:** changing how costs are learnt (last 10 runs, 3 needed), or what is printed.

## Decisions

- **`Job` is a record:** `Job(Action action, long count, Duration every, List<Object> with, Cost cost)`.
  `Action.times(n)` and `Action.every(d).over(span)` make one; `with(...)` and `costing(...)` return copies.
  `every(d)` returns a small `Action.Every` that only offers `over(span)`, so a frequency can't be passed without a span.
- **Count from every/over:** `span / every`, rounded down, at least 1 (2 h every 120 s → 60). `times(n)` needs
  `n >= 0`; `every` and `over` must be positive. Anything else is an `IllegalArgumentException`.
- **The learnt-cost key** is built from the job, in order: `every <seconds> s` if repeated, then each `with` value's
  `toString()` (an enum's name), joined with `, ` – e.g. `every 120 s, FULL`. Empty for neither, as today. Old string
  settings are stored as given, so the deprecated forms keep their history.
- **`costing(Cost)`** replaces the action's estimated cost for this job only; learnt costs still win once there are 3
  runs under the same key.
- **An action on its own is once:** `Action` and `Job` both implement a sealed `Work` interface with `job()`;
  Steward's new methods take `Work`. So `estimate(DAILY_SYNC)` and `estimate(FIXTURES.times(5))` are one method.
- **Old forms** become one-line deprecated methods that build a `Job` with the settings string as its key and call the
  new ones. To stay under 600 lines, `likely`/`most` move behind `Learnt` (or into a small `Jobs` helper) rather than
  adding a line limit exception.
- **Names** were chosen with the user: `times`, `every`/`over` (a `Duration`), `with`, `costing`; `count` and
  `seconds` in docs. Rejected: `variant`, `setting`, `per`, `using` (vague or confusable with Spring's settings).

## Risks / Trade-offs

- Learnt costs under the old text keys aren't reused by new-style calls → they restart once; noted in the CHANGELOG.
- `with(Object...)` accepts anything; a value with an unstable `toString()` (an object hash) would split the history →
  documented: pass enums, numbers or strings.
