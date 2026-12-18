## 0. Before

- [x] 0.1 `remove-deprecated` applied and archived (it removes the `(action, units, settings)` forms this change would otherwise have to rename)

## 1. Steward: the names

- [x] 1.1 Rename the record `Action` → `ActionInfo` and make it a final class with package-private construction (`of`, `stepByStep`, `at`, `ranged`, `reserved` package-private); every Steward class and test follows
- [x] 1.2 Rename `StewardAction` → `Action`; add `every(Duration)` (giving `ActionInfo.Every`, which `.over(span)` makes a job); `Work` permits `Action` (non-sealed), `Job`, `Calls`; an action instance alone is once
- [x] 1.3 `@StewardApi` goes; `@Spends` gains `TYPE` and `value()` (replacing `resource()`); `cost`/`priority` on a type is a start-up error; `SpendsPostProcessor`, `Endpoint(s)`, `TypedActions`, `StewardAutoConfiguration` read it; messages say `@Spends`

## 2. Steward: the public API

- [x] 2.1 `Calls.of(Class, …)` stays. Deviation: `Calls.of(ActionInfo, …)` stays public, since a static method on an interface can't be package-private; an app can't make an `ActionInfo`, so it is reachable only with one Steward handed out
- [x] 2.2 `steward.likely(Job)` and `most(Job)` replace the record forms
- [x] 2.3 `Actions.of(steward, calls, classes)`; `StewardAutoConfiguration` stops reading `Action` beans
- [x] 2.4 Tests: `ActionInfoTest` (no public constructor or `of`: reflection), the "Declared as a class" scenario in `StewardWebControllerTest`; every existing test green with the same numbers

## 3. Apps

- [x] 3.1 Betting app: 18 action classes (`implements Action`, `@Spends`), `OddsPlan`'s `Calls.action()` overrides (`ActionInfo`), `LiveCosts` (`likely(job)`), `GoalEndpoints`/`OddsEndpoints` `@Spends`, `StewardRulesTest`, `ActionClassesTest`; its docs and decisions
- [x] 3.2 Quartermaster: `StewardWebApiTest`'s `sync` as a class (`@Spends("notes-api") record Sync() implements Action`); any `@Spends(resource = …)` becomes `@Spends(value = …)`; its docs if they name `@StewardApi`
- [x] 3.3 Watcher build green for Steward, Quartermaster and the betting app

## 4. Docs

- [x] 4.1 README: the naming rule; Actions section (one way, as a class, `implements Action`), `@Spends` in all three places, examples using classes; no `Action.of`, `StewardAction` or `@StewardApi` left
- [x] 4.2 CHANGELOG 0.12: the renames and what replaces the record
- [x] 4.3 Docs site rebuilt

## 5. Found while building

- [x] 5.1 `@Reserved` on an action class (holds its likely cost while it runs), so `reserved()` keeps a class equivalent; README's held-run example uses it; checked by `ActionInfoTest`
