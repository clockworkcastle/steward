## Why

On a free tier an allowance is small (1,000 calls a day, 500 credits a month), and the API spends it first come,
first served: a background refresh can use the last calls, and the call that mattered fails later. Steward (0.1)
keeps the total and refuses what won't fit, but every call counts the same, the app works out every cost itself,
and Steward only knows what a call cost if the app tells it. Its purpose is to **spend a small allowance on what
matters**: that needs priorities, costs it can see for itself, and plans.

## What Changes

1. **Priorities.** A call or action is essential, normal or optional (was: background). Thresholds per allowance decide what's still
   allowed: essential always (it may spend the reserve), normal down to the reserve, optional only while plenty is
   left (default: above 30%). Running low, optional work stops first.
2. **Affordable now? (caches).** `steward.affordable(api, cost, priority)` for work that's optional: a cache refresh
   runs when there's plenty, is skipped when low (the app serves what it has), and near the reset with lots unused
   ("use it or lose it") Steward says it's a good time to prefetch. Caching itself stays in the app or Spring.
3. **A guard on the HTTP client.** `steward.guard(api, priority)` is a `RestClient` interceptor (Spring's): checked
   before a request is sent, the answer's usage headers read after (an error answer too), the request and answer
   untouched. Nothing slips past; nothing needs wiring call by call.
4. **Where each API says its numbers.** An allowance names its headers: ready-made `X_RATELIMIT` and `IETF`
   (`RateLimit-*`), or its own names (left, limit, reset, this call's cost). The app declares them, beside its vendor
   code; Steward has no vendor in it.
5. **Real costs and mismatch warnings.** A call's real cost from the API (its cost header, else left before less
   after), recorded instead of the declared one. Warnings, as likely misconfiguration: the API's limit isn't the
   declared one; its count falls faster than our spends (another program on the key, or calls cost more); no usage
   headers read in the last 20 calls (wrong header names); measured cost far from the declared one. "Left" says how
   sure it is: from the API (and when), or our count.
6. **Actions, ranges and plans.** Named actions with declared costs (base + per unit x units, a range "up to"),
   all-or-nothing (checked at their most) or step-by-step (each call checked, stopping at its threshold with a
   warning); measured averages per action and settings (last 10 runs); plans added up against what's left
   ("249 calls · fits · 653 to spare"), items after the reset against the next period.
7. **Optional: metrics.** Steward's numbers (left, spent, reserve per API) published to Micrometer (Spring's), for
   anyone's dashboards.

Steward still depends only on the JDK and Spring (the guard adds `spring-web`), and has no subject words: an action
is a name, a cost, a mode and a priority. Settings stay in the app, which turns them into units.

Out of scope: guarding the app's own API (inbound: `docs/ideas.md`), caching itself, rate limits, budgets shared
between machines.

## Capabilities

- **api-allowance**: modified: priorities, affordability, the guard, header readers, real costs and warnings,
  actions, ranges, measured costs, plans.

## Impact

Steward (new: `Priority`, `Headers`, the guard, `Action`, `Cost`, `Plan`; `steward_spend` in `steward/schema.sql`),
README. Quartermaster: `GET /api/allowances` shows actions, warnings and how sure; a plan endpoint. The betting app
moves onto it: guards on its two clients, its actions and priorities, the Settings page and pop-ups reading Steward's
cost lines.
