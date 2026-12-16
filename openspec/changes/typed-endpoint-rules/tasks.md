# Tasks

## 1. Costs as values
- [ ] 1.1 Tests: `@Cost(1)` on a method and on the interface; `@CostEach` on a list, an array, comma-separated text and a number; several multiply
- [ ] 1.2 `@Cost(long)`, `@CostEach` (parameter and record field); remove the expression form; `EndpointsTest` and `AnnotatedCallsTest` moved over

## 2. Rules name classes
- [ ] 2.1 Tests (`TypedRulesTest`): `@ForEach(Values class)` with plain values and records, `atMost` from the class; `@With(Value class)`; `@Pages(until = LastPage class)`; `@SaveWith(Saver class)` with `has`; `@CountFrom(Remaining class)`; arguments records filled by name; the start-up failures
- [ ] 2.2 The `Values`, `Value`, `LastPage`, `Saver`, `Remaining` interfaces; rule-reading in its own class (`EndpointRules`); beans in Spring, `endpoints.use(...)` in plain Java
- [ ] 2.3 Remove SpEL from `Endpoints` and the auto-configuration; move the remaining tests over

## 3. Saving from the app's class
- [ ] 3.1 Tests: `Endpoints.save` inside a call saves and logs together; a failing save logs nothing; outside a call it just runs
- [ ] 3.2 `Endpoints.save(Runnable)`

## 4. Action classes like Action.of
- [ ] 4.1 Tests (`TypedActionsTest`): units for a class (run, confirm, web API `?units=`); `Calls.of(Class, …)`; `@UpTo`; `@Importance`; `cost()`
- [ ] 4.2 `StewardAction.cost()`, `@UpTo`, `Calls.of(Class, …)`, units in `Actions`, `TypedActions` and `StewardWebController`

## 5. Docs and release
- [ ] 5.1 README (Endpoints, Actions, annotation tables), CHANGELOG; `ClassSizeTest` under 600
- [ ] 5.2 `.\run test` green with the betting app on it (its change `actions-as-classes`); archive
