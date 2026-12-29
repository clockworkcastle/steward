# Changelog

## 0.15.0 (29 December 2026)

The last breaking release before 1.0: each public name now means one thing, and `Steward` shows only what an app
does. Behaviour is unchanged. These renames break without a deprecation step; from 1.0, every rename is deprecated
for a version first. 0.14's deprecated names are removed.

| 0.14 | 0.15 |
|---|---|
| `steward.said(...)`, `spent`, `check`, `answered`, `pace`, `catchUp`, `usage`, `refusals`… | `steward.hooks().said(...)` and so on (for adapters and tests) |
| `StewardEndpoints.Call` (`call.arg("league")`), its map `args()` | `StewardEndpoints.Args` (`args.arg("league")`, `args.text(...)`), its map `values()` |
| `Calls.Call` (a call the app lists) | `Calls.Entry` |
| `Calls.Item` (a line of Steward's answer) | `Calls.Line` |
| `Calls.Answer`, `calls.answer(steward)` (what a calls list says: its cost, the due calls, in order) | `Calls.Breakdown`, `calls.breakdown(steward)`, as `plan.breakdown()` already says |
| `actions.estimate("squads", 12, null)`, `estimate(name, fields)`, `estimate(name, calls)`, `estimateFor(asks)`, `estimate(parts)`, `estimate(action)` | `actions.estimate(Ask.of("squads").units(12))`, `actions.estimate(List<Ask>)`; an action instance: `steward.estimate(action)` |
| `endpoints.calls(m).fetch(new Object[] {"PL", 1})`, `dueArgs()` | `endpoints.call(m, "PL", 1).fetch()` (whatever its age) or `.fetchIfDue()`; `calls(m).due()` gives handles |
| `plan.due()` (values) | `plan.due()` (handles: `args()`, `fetchIfDue()`, `fetch()`) |
| `@Priority(OPTIONAL)` (the annotation) | `@RunsAt(OPTIONAL)`; the enum stays `Priority` |
| `new Estimate(...)` and the `Calls` answers' public constructors | none: they're answers; their JSON is unchanged |
| a store of your own: implement `AllowanceStore` | `AllowanceStore.of(AllowanceStore.KeyValue)`: `get`, `put`, `remove` |
| `@StaleAfter`, `@StaleOn`, `endpoints.read/readWithInfo/evict/fetched`, `steward.call` (deprecated in 0.14) | removed: `@Stale`, `endpoints.call(...)` handles, `steward.spend` |

- Steward warns at start-up when endpoints are registered over a store of the app's own that keeps no fetch log
  (every call would be due every time).
- `public-api.txt`: 707 entries (0.14: 725).
- Fixed: a call an adapter counts itself through `hooks().spent(...)` or `hooks().answered(...)` inside an endpoint
  call or `spend(...).run(...)` is no longer counted a second time by the call around it.
- Fixed: an endpoint call inside an action's run now counts towards that run too, so what the action really costs is
  learnt with its endpoint calls in it; and a held action's hold no longer stops the calls inside it.

## 0.14.0 (never released: these changes came out in 0.15.0)

Clearer names before 1.0. Behaviour is unchanged: what's due, counted and refused is as in 0.13. The 0.13 names still
work, deprecated, and are removed in 0.15.

| 0.13 | 0.14 |
|---|---|
| `endpoints.read(ScoresApi::fixtures, "PL", reader)` | `endpoints.call(ScoresApi::fixtures, "PL").read(reader)` |
| `endpoints.readWithInfo(m, p, reader)` | `endpoints.call(m, p).readWithInfo(reader)` |
| `endpoints.evict(m, p)` | `endpoints.call(m, p).evict()` |
| `endpoints.fetched(m, p, at)` | `endpoints.call(m, p).fetchedBefore(at)` |
| `endpoints.read(m, p, () -> null)` to fetch if due | `endpoints.call(m, p).fetchIfDue()` |
| `@StaleAfter("6h")`, `@StaleOn(GameFinished.class)` | `@Stale(after = "6h", on = GameFinished.class)` |
| `steward.call("scores-api")` (`CallBuilder`) | `steward.spend("scores-api")` (`Spend`) |
| `record League(String league)` for a rule | the call: `LastPage<Results, Call>`, `call.text("league")` |
| a `LastPage` class of your own | often none: `LastPage.WhenEmpty`, or `LastPage.WhenShort` with `@Pages(size = 100)` |
| `new Steward(..., new MemoryAllowanceStore())` + `said(...)` in tests | `Steward.forTests(allowance)` |

- **One handle per call:** `EndpointCall`, with `fetchIfDue()`, `read`, `readWithInfo`, `due()` (with why), `evict()`
  and `fetchedBefore(at)`.
- **Endpoints need no Spring jar.** A vendor SDK's interface, or Java's `HttpClient`, works with only Steward on the
  class path (it used to need `spring-tx`).
- `Steward`'s Javadoc opens with a which-to-use table; Priorities says up front that optional work waits for the API's
  count after a restart.

## 0.13.0 (18 December 2026)

- **One estimate.** `steward.estimate(work)` (an action, `action.times(n)`, `action.every(..).over(..)`, a calls list),
  `steward.estimate(resource, cost)` and `plan.estimate()` all answer one `Estimate`: `affordable()`, `cost()`,
  `likely()`, `most()`, `upTo()`, `remaining()`, `howMany()`, `text()`, `ask()` / `why()` / `choices()`,
  `useItOrLoseIt()`, `afterTheReset()`, `optional()`, `usage()` and `level(bands)`. The numbers and words are unchanged.
- **Removed, with what replaces each:** `plan.confirmation()` and `Offer` → `plan.estimate()` (its `ask()`, `why()`,
  `choices()`); `Plan.Total` → `Estimate`; the old `Steward.Estimate` → `Estimate`; `steward.affordable(r, cost, p)`
  and `Steward.Affordable` → `Steward.at(p, () -> steward.estimate(r, cost))` (`affordable()`, `useItOrLoseIt()`);
  `steward.level(work, bands)` and `level(resource, each, bands)` → `steward.estimate(...).level(bands)`;
  `steward.likely(job)` / `most(job)` → `steward.estimate(job).likely()` / `most()`; `Confirmation` →
  `Estimate` (`Confirmation.Part` → `Estimate.Part`, `Confirmation.Ask` → `StewardActions.Ask`);
  `StewardActions.confirmation(...)` / `confirmationFor(...)` → `estimate(...)` / `estimateFor(...)`.
- **`fits` is `affordable`**, in `Estimate`, each choice, and the web API's JSON.
- **The web API says estimate:** `GET {base}/actions/{action}/estimate` and `POST {base}/estimate` (were
  `.../confirmation`), answering the `Estimate` shape.
- **Renamed annotations:** `@Importance(Priority.OPTIONAL)` → `@Priority(OPTIONAL)` (the level by static import: the
  enum is also `Priority`); `@UpTo` → `@AtMost`; `@Reserved` → `@Held` (`ActionInfo.holds()` → `held()`).
- **One `run`:** `steward.run(action, settings, work)` is gone; run `action.times(1, settings)` instead. A one-off
  call's `.importance(p)` is `.priority(p)`.
- **Smaller public surface:** `StewardWebController`, `SpendsPostProcessor`, `RefusedAdvice`, `StewardUserFilter` and
  `StewardActuatorEndpoint` are no longer public (Spring still finds them); `Job`'s constructor is package-private
  (jobs come from `times(...)` and `every(...).over(...)`). `StewardMetrics` stays public for apps without Spring Boot.
- **`PublicApiTest`** lists Steward's public API (`src/test/resources/public-api.txt`), so it only grows on purpose.
- **Docs:** a [Pick Your Path](README.md#pick-your-path) table (which part of Steward an app needs) and a
  [Glossary](README.md#glossary).


## 0.12.0 (18 December 2026)

- **Endpoints:** describe an API once, as a Spring HTTP service interface in a group named like its allowance
  (`@ImportHttpServices`), and Steward knows every call: `@ForEach` (with `after`), `@With`, `@Pages`,
  `@Cost` (else learnt from the headers), `@StaleAfter`, `@Importance`, `@StepByStep`.
- **Endpoints from any interface**: an interface marked `@Spends("scores-api")`, implemented by the app's own
  class (calling a vendor SDK, or a wrapped Java HttpClient), has every endpoint feature, read from the same annotations
  as an HTTP interface: any number of parameters. A call through a guard is counted there, once; `@CountFrom` takes
  the API's count from an SDK's response. `stale-after` rules can name a method (`call: ScoresApi.fixtures`).
  Without Spring Boot, `endpoints.register(ScoresApi.class, impl)` reads the allowance from the mark.
- **A fetch log** (`steward_fetch`): when each call was last fetched and saved; `@StaleAfter` on the method says when
  it's due again, and an allowance's `fetch` rules (`path`, `stale-after`) override it without a rebuild. `@SaveWith` hands each response to the app's code and logs the fetch together; a failed
  save leaves the call due. Steward never keeps or maps the data.
- **The `StewardEndpoints` bean:** `read` and `readWithInfo` (fetch first only if due), `evict`, `StewardEndpoints.refetch`,
  `StewardEndpoints.savedOnly`, `stale-if-low`, `StalenessPolicy`; `calls(ScoresApi::fixtures)` as plan work, with
  `forEach(param, items)` and `times(n)`. Outside Spring Boot: `new StewardEndpoints(steward, beans).register(...)`.
- **No code in annotation strings:** endpoint rules name classes the compiler checks (`@ForEach(Leagues.class)`,
  `@With(…, value = TickedMarkets.class)`, `@Pages(…, until = LastResultsPage.class)`, `@SaveWith(FixtureSaver.class)`,
  `@CountFrom(UsageShown.class)`); `@Cost(1)` is a number, on a method or the whole interface, times each `@CostEach`
  parameter's items. An app's own class saves with the fetch through `StewardEndpoints.save(…)`. Steward no longer needs
  `spring-expression` at all; `new StewardEndpoints(steward, rules…)` replaces the map of beans.
- **Actions are classes:** a record implementing `StewardAction`, with `@Spends` and `@Cost` when it spends calls;
  `steward.run(action, work)` for those, `steward.publish(action)` (or a Spring event) for ones that cost nothing.
  On its own it is work done once; `times(units[, settings])`, `every(frequency).over(span)`, `@UpTo`, `@Importance`,
  `@StepByStep`, `@Reserved` (holds its likely cost while it runs), a calls list (`Calls.of(Squads.class, …)`), and a
  cost from `@CostEach` fields or its own `cost()`. `steward.likely(job)` and `most(job)` say what one is likely to
  cost. This is the only way to declare work: the value record (`Action.of(…)`, `stepByStep()`, `at()`, `ranged()`,
  `reserved()`) is gone, and what Steward knows about an action is now `ActionInfo`, handed out to read
  (`job.action()`, `calls.action()`) but not made by apps. `StewardActions.of(steward, calls[, classes])`; Spring `Action`
  beans are no longer read.
- **Names:** what an app implements or injects carries Steward's name, so it can't clash with another library's
  (Java has no import aliases): `Allowance` → `StewardAllowance`, `Endpoints` → `StewardEndpoints`, `Actions` →
  `StewardActions`; the actions interface is `StewardAction`. What Steward hands back keeps a plain name. The Actuator
  endpoint class is `StewardActuatorEndpoint` (its URL is unchanged). `@StewardApi` → `@Spends`, one mark for "this
  spends that allowance" on action classes, endpoint interfaces and bean methods (`@Spends(resource = …)` →
  `@Spends(value = …)`, or `@Spends("trains-api")`). A `cost` or `priority` in `@Spends` on a type stops the start:
  types take `@Cost` and `@Importance`.
- **`@StaleOn(GameFinished.class)`:** an endpoint's calls go stale when an action happens, matched by field name (a
  list matches each value); `now = true` fetches them straight away. Kept in the fetch log over a restart.
- **Estimates count what an action sets off** straight away, so a free action that fetches has a cost.
- **`@Describe` and `CallNames`:** lists of calls in your words ("Premier League · results"), with why one isn't due.
- **Written calls keep their values:** `endpoints.calls(Api.class, a -> a.odds(null, markets, regions))` gives every
  call the values written; `forEach(records)` fills parameters by name; `as(BetWindow.class)` lists them as an action,
  each call at its own cost.
- **Web API** (Spring Boot): balances, usage level, whether to ask before work (one action or a plan) and an
  action's calls, for an app's pages, under `steward.web.base-path` (default `/allowances`); off with
  `steward.web.enabled: false`. Reads and plans only. **`StewardActions`** gives the same answers in plain Java.
- **Prices:** a calls answer gives each call's cost and adds the due ones up (`amount`, and "24 credits");
  `actions.price(action, units, fields)` and `GET {base}/actions/{action}/price` say what an action costs from its
  fields, worded, so a page shows costs without knowing any.
- **Offers from calls lists:** a plan part with no units, or `?calls=due|all` on an action's confirmation, is
  priced from the action's own calls list, each call at its own cost. A plan holding calls of their own cost (12
  competitions at 2 credits) now prices them at that cost, not at the action's per unit (`StewardActions.confirmationFor`,
  `Confirmation.Ask`).
- **Expected pages:** `@Pages(..., expect = SeasonSaved.class)` names an `ExpectedPages` class that says how many pages
  a call should take (a season's results already saved: the newest page). Estimates and calls lists count that, then
  what Steward has learnt, then `atMost` ("up to").
- **No usage:** a usage level for a run that costs nothing is `NONE` (was `LOW`).
- **Runs left:** a usage level also says how many more runs fit in what's left now (`Level.left`), so a page shows
  "5 more matches today" without dividing anything itself.
- **One-off calls**: `steward.call(resource)` with `.cost`, `.importance`, and `.costAtMost` for a cost from the
  response.
- **Plans:** `due()` and `run()` (the due endpoint calls, made, saved and logged; `after` ones last).
- **Warnings** for calls through a group's client outside its interface, and for a fresh call made again and again.
- **Removed, everything deprecated** (each with what replaces it): `steward.spend(…)` → `steward.call(resource)`
  (`.cost`, `.importance`, `.costAtMost`); `StewardGuard` → `AllowanceInterceptor`; `AllowanceRepository` →
  `JdbcAllowanceStore`; `Breakdown` → `Calls`; `Steward.Now` and `now(resource)` → `Balance` and `balance(resource)`;
  every `left()` → `remaining()`; `Headers.left(…)` → `Headers.remaining(…)`; the `left-header` setting →
  `remaining-header`; the `steward.left` gauge → `steward.remaining`; `estimate`, `offer`, `room` (and `Room`), `run`
  and `level` with `(action, units, settings)`, `Plan.add(action, units…)` and `afterTheReset(action, units, settings)`
  → a job (`action.times(n)`, `action.every(…).over(…)`) in `plan().add(…)`; `plan(resource)` → `plan()`; `total()` and
  `Plan.offer()` → `estimate()` and `confirmation()`; `Level.times()` → `howMany()`; `Action.cost()` →
  `estimatedCost()`.
- **Fixed:** a `long` parameter Steward fills itself was given `0.0` instead of `0`.
- **The docs are about APIs only:** no database, AI agent or other clients, for now.

## 0.11.0 (7 December 2026)

- **`plan.breakdown()`**: a plan read piece by piece, in the order added: for calls, every call, the due ones numbered
  and the others with why not (all of them after `all()`); for a job or an action, its count and cost. Each piece is a
  `Calls.Answer`, as calls give on their own. A plan can now be read three ways: `estimate()`, `breakdown()` and
  `confirmation()`.

## 0.10.0 (7 December 2026)

- **`Calls`:** an action's list of calls this time, each due or not, built by the app from its own data and settings
  (`Calls.of(action, () -> ...)`). It's work like a job: add it to a plan, confirm it or run it, and Steward counts it,
  so no `times(...)`.
- **`plan.all()`** counts every listed call, due or not: what the work costs from fresh. Without it a plan counts the
  due ones. Jobs count the same either way.
- **`Breakdown` is deprecated until 1.0**, now a `Calls` (its `Breakdown.Call` and `Breakdown.Answer` are `Calls`'s).
  The Actuator endpoint finds beans of either type.

## 0.9.0 (7 December 2026)

- **Jobs:** the action is what one costs, the job is how many: `FIXTURES.times(5)`, or for repeated work
  `LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2))`, which works out the count (60) and learns the
  actual cost per frequency. An action on its own is once.
- **Plans are the way to ask before work**, for one job or several: `steward.plan().add(job).add(job).estimate()`,
  or `.confirmation()` for the choices to put to the person. The allowance comes from the jobs.
- **How many more fit is part of the estimate:** `howMany()`, and "· fits 8 times" in a job's line.
  `Level.times()` is `Level.howMany()`.
- **`run(job, work)` and `level(job, bands)`** take a job.
- **Deprecated until 1.0, still working:** `estimate`, `offer`, `room`, `run` and `level` with
  `(action, units, settings)`; `Room`; `plan(resource)`, `Plan.add(action, units[, settings])`,
  `afterTheReset(action, units, settings)`, `total()` and `Plan.offer()`; `Level.times()`.
- Actual costs learnt under a settings text are kept for the old forms; jobs learn under their frequency ("every 120 s"),
  so an app moving to jobs starts learning again once.

## 0.8.0 (7 December 2026)

- **`steward.balance(resource)`** gives a `Steward.Balance`: spent, remaining, the reserve, what's available, when it
  starts again, whether the number is the API's, its warnings. `steward.all()` now gives every allowance's `Balance` (it gave `Now`s).
- **"remaining", not "left", everywhere:** `Share`, `Usage`, `Estimate`, `Allowance.Count`, `AllowanceStore.Row` and
  `Headers` (`Headers.remaining(...)`); `remaining-header` in `application.yaml`; the gauge `steward.remaining`; the
  JSON (Actuator); every printed line ("12 calls · 488 remaining", "5 calls needed, 3 remaining until it resets").
- **Warnings say "responses" and "estimated":** "No usage headers read in the last 20 responses", "…since its last
  response", "…not 1 as estimated".
- **An action's cost is its `estimatedCost()`**, beside the actual cost its runs learn.
- **Deprecated until 1.0, still working:** `now()` and `Steward.Now`; `Action.cost()`; each record's `left()`;
  `Headers.left(...)`; `left-header`; the gauge `steward.left` (published beside `steward.remaining`).

## 0.7.0 (7 December 2026)

- **Every option in `application.yaml`:** an allowance there can now do everything a class can:
  `reset-header` and `reset-format` (its own header saying when it starts again), `pace-wait` (the longest a call
  waits for the pace), `used-up-status` and `used-up-retry-after` (which responses mean used up), and `usage-url`
  with `usage-cost` (its usage endpoint, read with its own headers, not counted as a call). Only a usage check that
  needs something from outside configuration, such as a key kept in the app's database, still needs a class.
- A wrong value stops the start, naming the setting and its choices.

## 0.6.0 (6 December 2026)

- **Usage level:** `steward.level(resource, each, Level.Bands.of(low, medium))` (or for an action at its likely cost):
  `LOW`, `MEDIUM` or `HIGH`, how many runs a period covers, and a line ("about 21 a month at 23 credits each").
- **Forecast:** `steward.forecast(resource)`, and a warning once a tenth of the period has gone and it's heading for
  empty: "At this rate it runs out around 24 Dec, 7 days before it resets."
- **Keeps running out:** each period is recorded as it ends (new table `steward_period`); when it ran out in 3 or more
  of the last 7, a warning says how often, about when, and how much a period would cover what was asked for.
- `AllowanceStore` gains `recordPeriod` / `recentPeriods` (default: not kept).

## 0.5.0 (6 December 2026)

- **Pooled allowances:** `Allowance.mode()` (`INDIVIDUAL`, the default, or `POOLED`), an optional per-user limit
  (`perUser()`, or `mode`, `per-user-limit`, `per-user-period` in config), `Steward.as(user, work)`, and
  `steward.share(resource, user)` (spent, left, and what's available to them: never more than the pool can give).
  Refusals say whether their share or the pool ran out. Spring web apps can run each request as its signed-in user
  (`steward.pooled.user-from-principal`). New table `steward_share`.
- **Reservations:** `Action.reserved()`: a run holds its likely cost while it runs; other work can't spend it.
- **Changed:** `Steward.Now` has a new last component, `mode`; `Action` has a new last component, `holds`;
  `AllowanceProperties` has `mode`, `perUserLimit`, `perUserPeriod`. Code that builds these records itself needs the
  new values (0.x: the API may still change before 1.0.0).

## 0.4.0 (6 December 2026)

- **What work calls (`Breakdown`):** an app lists the calls one declared action would make, each due or not (and why
  not); `breakdown.answer(steward)` gives the action's priority, the unit, how many are due, their order and the due
  ones' cost. No calls, nothing held. Spring apps' `Breakdown` beans are on `/actuator/steward/{resource}/{action}`.

## 0.3.1 (5 December 2026)

- **What Fits for a plan:** a plan's parts in order, optional ones last, each cut down where it can be.

## 0.3.0 (5 December 2026)

- **Ask first:** `steward.offer(...)` and `plan.offer(...)` say whether to ask the person before spending, why, and
  the choices (a smaller job if the whole won't fit).
- "1 call needed", not "1 calls": a number is written with its unit.

## 0.2.0 (4 December 2026)

- **Any Java app:** Spring's dependencies are optional; `JdbcAllowanceStore` on plain JDBC; `AllowanceHttpClient`
  wraps the JDK's `HttpClient`.
- **`AllowanceInterceptor`** for Spring's `RestClient`. It was called `StewardGuard` in 0.1; that name still works
  until 1.0.
- **Allowances in `application.yaml`**, as well as classes.
- **Re-checked when old:** the usage check is asked again once the API's number is older than `recheckAfter()`, and
  a check's own cost is counted.
- **The API's refusals put the count right**, and a jump in the API's count is reported as a warning.
- **A refused call answers 503** by itself in a Spring web app, with a Problem Detail and `Retry-After`.
- **`@Spends`** takes a resource, a cost and its own priority.

## 0.1.0 (4 December 2026)

The first release. Steward manages an app's limited resources and priorities: API calls, database reads, AI tokens
and more.

- **Allowances:** a limit, a period (a day or a month), a reserve; kept in the app's database or in memory.
- **Guards:** `StewardGuard` on Spring's `RestClient` or `RestTemplate` (reads the API's own numbers from its
  headers), `@Spends` on any bean's method, or `spend` by hand.
- **Priorities:** `ESSENTIAL`, `NORMAL`, `OPTIONAL`. Running low, optional work stops first.
- **Actions and plans:** named costs ("up to 40 calls"), runs that learn what they really cost per setting, plans
  added up before they run, and how many more fit (`room`).
- **What counts:** free errors or empty answers (`Charges`), or a cost worked out from the answer.
- **Speed limits:** `Pace.perMinute(10)`: waits for a free slot, or refuses.
- **Caches:** `affordable(...)`, with "use it or lose it" near the reset.
- **Warnings:** when Steward's numbers and the API's disagree, saying how sure it is.
- **Metrics and an endpoint:** Micrometer meters per API, and `/actuator/steward`.

Settings: `steward.store` (database, memory or auto), `steward.create-tables`, `steward.catch-up-on-start`.

0.x: the API may still change before 1.0.0.
