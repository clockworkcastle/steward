## Why

Steward already lists an action's calls (`/actions/{action}/calls`, from the endpoints' `@ForEach` values) and
prices each one, but an offer still needs a count from outside: `POST /confirmation` takes `[{action, units}]` and
`/actions/{action}/confirmation` takes `?units=`. So an app works out "44 squads" or turns the calls list's credit
total back into units and passes it in. The app should say only *what* (its values classes), and Steward work out
how many and what they cost.

## What Changes

- A plan part without `units` (`{"action": "squads"}`) is priced from the action's own calls list: its due calls,
  each at its own cost, "up to" kept. `GET {base}/actions/{action}/confirmation?calls=due` does the same (no units there already means an action class's fields).
- `calls=all` (`{"action": "squads", "calls": "all"}`, `?calls=all`) prices every call in the list, due or not:
  what a full refresh costs (Settings), not what's due now (the pop-up).
- An action with no calls list and no units: 400 naming the action ("give units, or declare its calls").
- Given units work exactly as before.
- Found while building: a plan holding calls that carry their own cost priced them at the action's per-unit cost
  (6 odds calls at 2 credits read as 6). Steward now counts such calls in the API's units, each at its own cost.

## Out of scope

- Which calls an app's values classes list (that's the app's: the betting app's `js-tidy`).
