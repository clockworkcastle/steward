## Why

Steward has two ways to declare work: the older value record (`Action.of("goal-api", "squads", Cost.each(1))`) and
action classes (`record Squads() implements StewardAction`). The apps use classes only: the betting app forbids
`Action.of(` in its code, and Quartermaster uses it in one demo test. Keeping both costs two names for one idea, and
the better name, `Action`, belongs to the way nobody writes any more. Two other names read wrongly: `StewardAction`
and `@StewardApi` carry the library's name rather than what they mean, and `Endpoints.save(...)` sounds like Steward
saves, when it ties the app's own save to its note of the fetch. 0.12 isn't published, so this is the cheapest moment.

## What Changes

- **BREAKING** `StewardAction` is renamed `Action`: the interface an app's action classes implement
  (`record Squads() implements Action`). It keeps `cost()` and `times(units[, settings])`, gains `every(frequency)`
  (`.over(span)`), and is work a plan takes on its own (once).
- **BREAKING** The old value record `Action` is no longer a way to declare work: `Action.of(...)`, `stepByStep()`,
  `at(...)`, `ranged()`, `reserved()` and its public constructor go. It becomes `ActionInfo`: what Steward knows about
  an action (API, name, priority, "up to", cost of one), readable where Steward hands it out (`Job.action()`,
  `Plan.Item.action()`, `Calls.action()`, `Actions.action(name)`) but not made by apps.
- **BREAKING** Public methods that took the old record take action classes or jobs: `Calls.of(Action, …)` goes
  (`Calls.of(Squads.class, …)` stays); `steward.likely(...)` and `most(...)` take a job
  (`new LiveRefresh(true).times(1, settings)`); `Actions.of(...)` takes calls lists and action classes only; Spring
  `Action` beans are no longer read.
- **BREAKING** `@StewardApi("goal-api")` is renamed `@Spends("goal-api")`, on action classes and on endpoint
  interfaces alike.
- **BREAKING** `Endpoints.save(Runnable)` is renamed `Endpoints.saveWithFetch(Runnable)`.
- No old names kept as deprecated aliases: nothing published uses them.
- The apps follow the same day: the betting app (its 18 action classes, `OddsPlan`'s calls lists, `GoalCalls`' helper
  renamed `saveWithFetch`, `StewardRulesTest`, `ActionClassesTest`) and Quartermaster's demo (`StewardWebApiTest`'s
  `sync` action becomes a class). README, CHANGELOG and the docs site.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `api-allowance`: actions are declared only as classes implementing `Action`; `@Spends` names an allowance;
  `Endpoints.saveWithFetch`; jobs, plans, calls lists, `Actions` and prices in those terms.

## Impact

- Steward's public API (0.12, unpublished): `Action`, `StewardAction`, `Job`, `Plan`, `Calls`, `Actions`, `Steward`
  (`likely`, `most`, `run`), `Work`, the endpoint annotations, `Endpoints`, `StewardAutoConfiguration`.
- Steward's tests: the old record's factory stays package-private for them, so most keep their numbers unchanged.
- The betting app and Quartermaster's demo: renames only, no behaviour change.
- Builds after `remove-deprecated`, which removes the deprecated `(action, units, settings)` forms first.

## Out of scope

- Any change to what is priced, counted, learnt or fetched: renames and a narrower public API only.
- Tagging 0.12.0.
