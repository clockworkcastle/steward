# Design

## Context

`ConfiguredAllowance` turns `steward.allowances.<name>` (bound to the record `AllowanceProperties`) into an
`Allowance`, checking it at start-up. It covers every option except the reset header, the pace's wait, `usedUp`,
`usage()` and `usageCost()`. Configured allowances exist only in Spring Boot apps; the core stays JDK-only.

## Goals / Non-Goals

**Goals:**
- Every `Allowance` option settable in YAML, with the same default as the interface.
- Wrong values stop the start, naming the setting and the choices (as `headers` and `pace` do today).

**Non-Goals:**
- A usage check that needs a key, a body or another method (a class does that).
- Any change to how Steward uses these options once set: a configured allowance behaves exactly like a bean with the
  same values.

## Decisions

- **Names follow the existing kebab-case ones:** `reset-header` + `reset-format` (beside `left-header` etc.),
  `pace-wait` (beside `pace`), `used-up-status` + `used-up-retry-after`, `usage-url` + `usage-cost`. Durations are
  Spring's (`5s`, `15m`), as `recheck-after` already is.
- **`reset-header` works with the named sets too:** with `headers: x-ratelimit` it replaces that set's reset header;
  with `left-header` it's added. `reset-format` defaults to `epoch-seconds`.
- **`usedUp` from two values:** `status == used-up-status` and (`used-up-retry-after` is 0, or `Retry-After` is more
  than it). Setting neither keeps the interface's default (429, over 60s) exactly.
- **The usage check over the JDK's `HttpClient`,** not `RestClient`: no `spring-web` needed (a configured allowance
  can be in a non-web Spring Boot app), and it's outside the guard by construction, as a usage check must be. One
  client per allowance, 10-second timeouts. The response's headers are read with the allowance's own `Headers` (the
  same reading the interceptor does), giving a `Count`; a non-2xx status or a missing "left" throws, which Steward
  already turns into its "Couldn't read the API's count" warning.
- **`usage-url` needs headers:** without any, there's nothing to read, so the start stops (better than a check that
  never says anything).
- **Version 0.7.0:** new options are a feature. Freshness, on hold, takes a later number.

## Risks / Trade-offs

- **A key in `usage-url`:** someone could put `?apiKey=...` in the file. The docs say not to, and that such an API
  needs a class; Steward can't tell a key from any other parameter, so it doesn't try.
- **`ConfiguredAllowance` grows** (about 60 lines): still far under 600; the header and pace parsing stay small
  static methods.
