## Why

Steward knows each API's allowance and refuses one action that won't fit, but an app still works out every
cost itself: how many calls a refresh needs, what a long-running job will use, whether "up to" fits, what a day's plan
adds up to. Each app does those sums in several places (services, pop-ups, page scripts), each a little differently,
and none knows what an action really cost last time. Steward should own the arithmetic and the memory; the app
should only say what it's about to do.

## What Changes

- **Actions with declared costs.** An app declares each action of an API once, as *base + per unit x units*, e.g.
  "forecast refresh: 1 per city", "live feed: 3 per poll + 1 per alert". The app passes the units (only it knows how
  many cities, how many polls its settings make), Steward does the sums. A cost can be **a range**: at least, likely,
  at most ("up to 75 calls" when the app only knows the most it can be).
- **Two ways to run an action**, so nothing overspends:
  - **all or nothing** (a batch that's no use half done): checked against its most before it starts;
  - **step by step** (work that can stop at any call): planned on its likely cost, then every call is checked as it
    goes; low on allowance, the next call is refused at the reserve and the action stops with a warning ("Stopped: 3
    calls left until it resets").
- **Measured costs.** Every spend is recorded against its action (and the run it belongs to, e.g. one live feed),
  tagged with the settings it ran under (a short text the app gives, e.g. "every 2 min, alerts on"). Steward then
  says what an action really costs ("about 80 per run, last 10") and uses that instead of the declared cost once there
  are enough runs under the same settings; a big gap from the declared cost is a warning.
- **Plans.** A list of actions (and when) added up against what's left and the reserve: total, fits or not, to spare;
  an item after the reset counts against the next period. Batches count at their most, step-by-step work at its
  likely cost.
- **Cost lines, number first:** "up to 75 calls · 902 left", "about 80 calls (up to 120)"; `steward.actions(api)`
  gives each action's cost now (an app's API can serve it; Quartermaster's `GET /api/allowances` does).

Steward still depends only on the JDK and Spring, and knows nothing of any app's subject: an action is a name, a
cost and a mode. Settings stay in the app, which turns them into units.

Out of scope: metering our own API, cross-machine budgets, forecasting from history beyond averages.

## Capabilities

- **api-allowance**: modified: actions, ranges, modes, measured costs, plans.

## Impact

Steward (new: `Action`, `Cost`, `Plan`; a `steward_spend` table in `steward/schema.sql`), README. Quartermaster's
`GET /api/allowances` shows actions and serves plans; apps move their cost sums onto it (the betting app first).
