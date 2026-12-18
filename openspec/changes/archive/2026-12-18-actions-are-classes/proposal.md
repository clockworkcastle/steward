## Why

Steward has two ways to declare work: the older value record (`Action.of("goal-api", "squads", Cost.each(1))`) and
action classes (`record Squads() implements StewardAction`). The apps use classes only: the betting app forbids
`Action.of(` in its code, and Quartermaster uses it in one demo test. Keeping both costs two names for one idea, and
the plain name, `Action`, belongs to the way nobody writes any more.

Steward's names also follow no stated rule: some app-facing types carry the library's name (`StewardAction`,
`@StewardApi`) and some don't (`Plan`, `Calls`, `Allowance`), and two annotations mean "this spends that allowance"
(`@StewardApi` on a type, `@Spends(resource = …)` on a bean method). 0.12 isn't published, so this is the cheapest moment.

## What Changes

- **The naming rule** (decided 18 Dec): `Steward` only on Steward itself and its Spring plumbing (`Steward`,
  `StewardAutoConfiguration`, `StewardWebController`, `StewardEndpoint`, `StewardMetrics`, `StewardUserFilter`);
  everything an app writes is named for what it is (`Allowance…`, `Action`, `Plan`, `Calls`, `@Spends`, `@Cost`…).
  Written into the README.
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
- **BREAKING** One annotation for "this spends that allowance": `@StewardApi("goal-api")` is replaced by
  `@Spends("goal-api")`, on action classes and endpoint interfaces; the existing bean-method guard
  `@Spends(resource = "trains-api", cost = 1)` becomes `@Spends(value = "trains-api", cost = 1)` (`@Spends("trains-api")`
  for 1). `cost` stays a method-guard setting; types take `@Cost`.
- No old names kept as deprecated aliases: nothing published uses them.
- The apps follow the same day: the betting app (its 18 action classes, `GoalEndpoints`/`OddsEndpoints`, `OddsPlan`'s
  calls lists, `LiveCosts`, `StewardRulesTest`, `ActionClassesTest`) and Quartermaster's demo (`StewardWebApiTest`'s
  `sync` action becomes a class). README, CHANGELOG and the docs site.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `api-allowance`: actions are declared only as classes implementing `Action`; `@Spends` marks what spends an
  allowance; jobs, plans, calls lists, `Actions` and prices in those terms.

## Impact

- Steward's public API (0.12, unpublished): `Action` (the record becomes `ActionInfo`), `StewardAction` (becomes
  `Action`), `@StewardApi` (goes), `@Spends`, `Job`, `Plan`, `Calls`, `Actions`, `Steward` (`likely`, `most`), `Work`,
  `Endpoints`, `SpendsPostProcessor`, `StewardAutoConfiguration`.
- Steward's tests: the old record's factory stays package-private for them, so most keep their numbers unchanged.
- The betting app and Quartermaster's demo: renames only, no behaviour change.
- Builds after `remove-deprecated`, which removes the deprecated code first.

## Out of scope

- Renaming `Endpoints.save(...)`: it stays (decided 18 Dec).
- Renaming the `Allowance…` types or Steward's Spring classes: they already follow the rule.
- Any change to what is priced, counted, learnt or fetched; tagging 0.12.0.
