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
- One way to declare work, named `Action`, and no public way to make the old record.
- Names that say what they mean: `@Spends`, `Endpoints.saveWithFetch`.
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
2. **`Action` (the interface) is work.** `Work` becomes `sealed ... permits Action, Job, Calls`, with `Action`
   `non-sealed`: an action instance on its own is once (`job()` is `times(1)`), as the record was. `every(Duration)`
   moves onto the interface, returning `Every` (now `Action.Every`, holding the action instance).
3. **Public methods take actions or jobs, never `ActionInfo`.** `Calls.of(Class, supplier)` stays and
   `Calls.of(ActionInfo, …)` becomes package-private (endpoints use it). `Calls.action()` still returns `ActionInfo`
   (apps that write their own `Calls` delegate it, as the betting app's `OddsPlan` does). `steward.likely(Job)` and
   `most(Job)` replace the `(record, units, settings)` forms. `Actions.of(steward, calls, classes)` replaces the forms
   taking records; `StewardAutoConfiguration` stops reading `Action` beans (a bean of the new interface type is just
   a class instance and isn't a registry entry).
4. **`@Spends` keeps `@StewardApi`'s meaning and places:** on an action class (which allowance its runs spend) and on
   an endpoint interface (which allowance its calls count against). The error for an unmarked interface reads
   "Unmarked isn't marked @Spends: …".
5. **`Endpoints.saveWithFetch(Runnable)`:** same behaviour as `save`, the name saying Steward ties the app's save to its
   fetch log row in one transaction.
6. **The apps change in the same session**, after Steward builds: they depend on Steward's snapshot, so the watcher
   build of all three is the check.

## Risks / Trade-offs

- [`Action` is also `javax.swing.Action`] → neither app imports Swing; a wrong import fails to compile at once.
- [Many test files touch the old record] → `ActionInfo.of` stays package-private for them; a mechanical rename keeps
  every expected number.
- [Calls written by apps return `ActionInfo`] → only by delegating to Steward's own (`matched.action()`); documented.
