# Proposal: Typed Rules, No Code In Annotation Strings

## Why

Endpoint rules hold code as text: `@ForEach(values = "@refreshLists.competitions()")`,
`@SaveWith("@goalStats.saveFixtures(#league, #response)")`, `@Cost("#markets.split(',').length")`. The compiler doesn't
check it, a rename doesn't follow it, and a typo shows only when the app runs. Endpoints are new in 0.12, which isn't
tagged, so this is the moment to change them without breaking anyone.

Action classes (`record GameFinished(...) implements StewardAction`) were meant to replace `Action.of(...)`, but they
can't yet: there's no way to run one N times, give it a calls list, or work its cost out from its fields. Apps keep
both styles.

## What Changes

- **No code in annotation strings.** Every rule that runs the app's code names a class instead, checked by the
  compiler: `@ForEach(Competitions.class)`, `@With(param = "markets", value = TickedMarkets.class)`,
  `@Pages(..., until = ResultsDone.class)`, `@SaveWith(FixtureSaver.class)`, `@CountFrom(UsageShown.class)`. The class
  is a bean (Spring) or registered with `endpoints.use(...)` (plain Java). The SpEL forms go (**BREAKING** for 0.12
  previews only).
- **Saving in the app's own class:** an implementation calls `Endpoints.save(() -> stats.saveFixtures(league, body))`;
  Steward runs it with the fetch log in one transaction once the method returns, as `@SaveWith` does.
- **Costs as values:** `@Cost(1)` takes a number, on a method, or on the interface for every method. `@CostEach` on a
  parameter multiplies by its number of items (a list, or a comma-separated text). The expression form goes.
- **Arguments as a record:** where a class needs the call's arguments (a saver, a last-page check), it names a record
  whose fields Steward fills from the parameters of the same names, as for actions and `@ForEach` items.
- **Action classes do everything `Action.of` does:** run or confirm one N times (`units`, as today), `Calls.of(Squads.class, ...)`,
  and a computed cost: a class may implement `cost()` instead of `@Cost`.

What stays text: `@Describe`'s words, `@StaleAfter("6h")`, and `after = "fixtures"` (a method of the same interface,
checked at start-up).

## Capabilities

### Modified Capabilities
- `api-allowance`: endpoint rules name classes instead of expressions; costs are numbers or per item; saving from the
  app's own class; action classes take units, calls lists and computed costs.

## Impact

- Steward: the `endpoint` annotations, `Endpoints` (no SpEL; endpoints then need no Spring expression library),
  `Calls`, `Actions`, `TypedActions`, tests that use the SpEL forms, README (Endpoints, Actions), CHANGELOG.
- The betting app is the only user: its own change (`actions-as-classes`) moves onto this.

**Out of scope:** removing `Action.of` itself (it stays for apps that prefer values; `remove-deprecated` is separate);
`@Describe` text; automatic fetching; turning the betting app's clients into Spring HTTP interfaces.
