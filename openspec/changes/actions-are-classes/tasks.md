## 0. Before

- [ ] 0.1 `remove-deprecated` applied and archived (it removes the `(action, units, settings)` forms this change would otherwise have to rename)

## 1. Steward: the names

- [ ] 1.1 Rename the record `Action` → `ActionInfo` and make it a final class with package-private construction (`of`, `stepByStep`, `at`, `ranged`, `reserved` package-private); every Steward class and test follows
- [ ] 1.2 Rename `StewardAction` → `Action`; add `every(Duration)` (with `Action.Every`); `Work` permits `Action` (non-sealed), `Job`, `Calls`; an action instance alone is once
- [ ] 1.3 `@StewardApi` → `@Spends` (action classes and endpoint interfaces), its messages included
- [ ] 1.4 `Endpoints.save` → `Endpoints.saveWithFetch`

## 2. Steward: the public API

- [ ] 2.1 `Calls.of(ActionInfo, …)` package-private; `Calls.of(Class, …)` stays
- [ ] 2.2 `steward.likely(Job)` and `most(Job)` replace the record forms
- [ ] 2.3 `Actions.of(steward, calls, classes)`; `StewardAutoConfiguration` stops reading `Action` beans
- [ ] 2.4 Tests: `ActionInfoTest` (no public constructor or `of`: reflection), the "Declared as a class" scenario in `StewardWebControllerTest`; every existing test green with the same numbers

## 3. Apps

- [ ] 3.1 Betting app: 18 action classes (`implements Action`, `@Spends`), `OddsPlan`'s `Calls.action()` overrides (`ActionInfo`), `LiveCosts` (`likely(job)`), `GoalCalls.saved` → `saveWithFetch`, `GoalEndpoints`/`OddsEndpoints` `@Spends`, `StewardRulesTest`, `ActionClassesTest`; its docs and decisions
- [ ] 3.2 Quartermaster: `StewardWebApiTest`'s `sync` as a class (`@Spends("notes-api") record Sync() implements Action`); its docs if they name `@StewardApi`
- [ ] 3.3 Watcher build green for Steward, Quartermaster and the betting app

## 4. Docs

- [ ] 4.1 README: Actions section (one way, as a class), `@Spends`, `saveWithFetch`, examples using classes; no `Action.of` or `StewardAction` left
- [ ] 4.2 CHANGELOG 0.12: the renames and what replaces the record
- [ ] 4.3 Docs site rebuilt
