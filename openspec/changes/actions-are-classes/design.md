# Design

## Context

See proposal.md (Why). Today the record `Action` is both the public way to declare work and Steward's internal
description of it: `TypedActions.action(Squads.class)` turns a class into one, `EndpointCalls.action()` makes one per
endpoint, and `Job`, `Plan.Item`, `Calls`, `Offer`, `Estimates` and the web answers all carry it. `Work` is
`sealed ... permits Action, Job, Calls`. `StewardAutoConfiguration` collects `Action` beans and scans the app's
packages for `StewardAction` classes. `remove-deprecated` (applied first) removes the `(action, units, settings)`
forms, so fewer public methods take the record.

## Goals / Non-Goals

**Goals:**
- One way to declare work (`Action` classes), and no public way to make the old record.
- One naming rule: `Steward` only on Steward and its Spring plumbing; app-facing types named for what they are.
- One annotation for "spends that allowance" (`@Spends`). (`Endpoints.save` keeps its name.)
- Every number Steward gives stays the same; the apps change by renames only.

**Non-Goals:**
- Splitting Steward into packages, or changing how costs are learnt, priced or counted.
- Deprecated aliases for the old names.

## Decisions

1. **The record becomes `ActionInfo`, a read-only final class.** Steward still needs a description of each action
   (endpoint calls have no class of their own), so the record stays inside under a new name. It becomes a final class
   with package-private construction (`ActionInfo.of(...)` and its `with...` methods are package-private), so apps can
   read it where Steward hands it out but can't make one. A record was rejected: its canonical constructor is always
   public. Steward's own tests sit in its package and keep using `ActionInfo.of(...)`, so their numbers don't move.
2. **`StewardAction` becomes `Action`, and is work.** By the naming rule an app-facing type carries no library name;
   `AllowanceAction` reads wrongly on free actions (`GameFinished` spends nothing). `Action` is also
   `javax.swing.Action`: an app's classes say `implements Action` with Steward's import, and a wrong import fails to
   compile at once. `Work` becomes `sealed ... permits Action, Job, Calls`, with `Action` `non-sealed`: an action
   instance on its own is once (`job()` is `times(1)`), as the record was. `every(Duration)` moves onto the interface,
   returning `Action.Every` (holding the action instance).
3. **Public methods take actions or jobs, never `ActionInfo`.** `Calls.of(Class, supplier)` stays and
   `Calls.of(ActionInfo, …)` becomes package-private (endpoints use it). `Calls.action()` still returns `ActionInfo`
   (apps that write their own `Calls` delegate it, as the betting app's `OddsPlan` does). `steward.likely(Job)` and
   `most(Job)` replace the `(record, units, settings)` forms. `Actions.of(steward, calls, classes)` replaces the forms
   taking records; `StewardAutoConfiguration` stops reading `Action` beans (action classes are found by scanning the app's packages, as
   now).
4. **One `@Spends`.** `@StewardApi` goes; the existing `@Spends` (method guard) gains `TYPE` as a target and `value()`
   for the allowance (replacing `resource()`), so `@Spends("goal-api")` marks an action class or an endpoint interface,
   and `@Spends(value = "trains-api", cost = 2)` guards a bean method. `cost` and `priority` only apply to a method;
   on a type they're a start-up error naming the type ("use @Cost"), so nothing is silently ignored. Plain Java reads
   it by reflection (no Spring `@AliasFor`). The unmarked-interface error reads "Unmarked isn't marked @Spends: …".
5. **The apps change in the same session**, after Steward builds: they depend on Steward's snapshot, so the watcher
   build of all three is the check.

## Risks / Trade-offs

- [`Action` is also `javax.swing.Action`] → neither app imports Swing; a wrong import fails to compile at once.
- [Many test files touch the old record] → `ActionInfo.of` stays package-private for them; a mechanical rename keeps
  every expected number.
- [Calls written by apps return `ActionInfo`] → only by delegating to Steward's own (`matched.action()`); documented.
