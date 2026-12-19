# Proposal

## Why

0.14 made the main paths clear, but a re-read of the whole public API (725 entries) found what would still lose a
newcomer: `Steward` shows 34 methods, half of them hooks for client adapters (`spend` beside `spent`); "call" names
three different things; `StewardActions` has six `estimate` overloads; `EndpointCalls` keeps an older way to fetch
(`fetch(new Object[] {"PL", 1})`); answers such as `Estimate` show 16-argument public constructors nobody uses; the
`Priority` enum and annotation share a name; and a store of your own looks like 46 things to write, while its
defaults quietly keep no fetch log. 0.15 is the last breaking release before 1.0, and it removes 0.14's deprecated
names anyway.

## What Changes

1. **Hooks out of `Steward`.** `steward.hooks()` (`Hooks`) holds what adapters and tests tell Steward: `check`,
   `spent`, `said`, `answered`, `refusedByApi`, `rateLimited`, `pace`, `usage`, `catchUp`, `refusals`. `Steward` keeps
   about 20 methods, all things an app does.
2. **One meaning for "call".** `StewardEndpoints.Call` → `StewardEndpoints.Args` (`args.text("league")`);
   `Calls.Call` (a call an app lists) → `Calls.Entry`; `Calls.Item` (a line of Steward's answer) → `Calls.Line`.
   `EndpointCall` stays the handle.
3. **Pricing by name in two methods.** `StewardActions.estimate(Ask)` and `estimate(List<Ask>)`; `Ask` gains
   `fields` and `settings`, built with `Ask.of("squads").units(12)`. `price(...)` stays.
4. **Due calls as handles.** `endpoints.calls(m).due()` and `plan.due()` return `EndpointCall`s (with `args()`, and
   `fetch()` for whatever its age); `fetch(Object)`,
   `dueArgs()`, `waitsFor` and `stepByStep()` leave the public API.
5. **No public constructors on answers.** `Estimate`, `Calls.Answer` and `Calls.Line` become final classes; their JSON
   keeps the same fields.
6. **`@RunsAt(OPTIONAL)`** replaces the `@Priority` annotation; the enum stays `Priority` (no static-import trick).
7. **A store from get and put.** `AllowanceStore.of(AllowanceStore.KeyValue)`: a store of your own is three methods (`get`,
   `put`, `remove`). Steward warns at start-up when endpoints are registered over a store that keeps no fetch log.
8. **0.14's deprecated names removed** (`endpoints.read/readWithInfo/evict/fetched`, `@StaleAfter`, `@StaleOn`,
   `steward.call`).

Renames in 0.15 break without deprecation: it's the last breaking release before 1.0 and only this workspace's apps
use Steward. From 1.0, every rename is deprecated for a version first.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `api-allowance`: hooks, call names, pricing by name, due handles, answers, `@RunsAt`, key-value stores; requirements
  naming 0.14's deprecated forms lose them.

## Out of Scope

- New behaviour: what's due, counted and refused stays as in 0.14.
- The docs rewrite (the user's); README and CHANGELOG follow the new names only.
- Automation in the betting app.

## Impact

Steward's public API and `public-api.txt`; its tests; the betting app (`OddsPlan`, `StatsRefreshService`, action and
endpoint classes, tests using `said`); Quartermaster (its `StewardWebApiTest`, anything reading `Calls.Call`); README,
CHANGELOG 0.15.0, docs site.
