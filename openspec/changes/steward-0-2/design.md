# Design: Steward 0.2

## Context

`Steward` decides under its own lock (`check`, `estimate`, `room`). The usage check (`Allowance.usage()`) is a call
to the API, made today only by `catchUp()` at start-up for allowances kept in memory (`unsure`). Each answer's
headers update `checkedAt` and `left` (`said`, `answered`). `Refused` extends `IllegalStateException`; Quartermaster
turns that into a 503, other apps get a 500. Allowances come only from beans.

## Goals / Non-Goals

**Goals:** the count puts itself right without a scheduler; Spring-shaped names and errors; simple allowances
without code; a cautious figure beside the likely one.

**Non-Goals:** background polling; checking an allowance that has no usage check (its count can still drift, as
the README says); sharing an allowance between machines.

## Decisions

**Re-check lazily, outside the lock.** Before a decision, `Steward` looks at the allowance's `checkedAt`: if it's
older than `recheckAfter()` (a new `Allowance` default, `Duration.ofMinutes(15)`; `Duration.ZERO` turns it off) and
no re-check is under way, it calls `usage()` first, outside its lock, then decides. One re-check at a time per
allowance (an `AtomicBoolean`); others decide on what's known. A failure is remembered for the re-check time, so a
broken usage endpoint isn't hammered, and adds a "Couldn't read the API's count" warning.
*Instead of:* a scheduled re-check (needs a scheduler, spends checks when nothing's happening); a re-check only
before refusing (misses drift that lets a call through that shouldn't go).

**`AllowanceInterceptor`, with `StewardGuard extends AllowanceInterceptor`**, `@Deprecated(since = "0.2.0",
forRemoval = true)`. Spring names interceptors for what they do (`BasicAuthenticationInterceptor`).

**`Refused extends ErrorResponseException`** (spring-web, already on the classpath for the interceptor), status
503, `ProblemDetail` detail = the reason, `Retry-After` header = seconds until the reset (or the pace's next slot).
`getMessage()` is overridden to the plain reason, so `Ran.stopped()` and logs read as before.
*Instead of:* an auto-configured `@ExceptionHandler` (only works in apps that don't have their own advice ordering
first, and not outside MVC controllers).

**Allowances from configuration:** `steward.allowances.<name>` bound to a record (`label`, `unit`, `limit`,
`period`, `reserve`, `optional-floor`, `headers`: `x-ratelimit` / `ietf` / `ietf-structured` / `none` or
`left` + `cost` names, `charges`, `pace: 10/minute`, `recheck-after`), each turned into an `Allowance` alongside the
beans. A usage check needs code, so it stays bean-only.

**`steward.most(action, units, settings)`**: the highest of the last 10 runs once there are 3, else the declared
cost. `room` and `estimate` keep using the likely cost; an app that wants the cautious figure asks for it.

## Risks / Trade-offs

- [Breaking: `Refused` no longer an `IllegalStateException`] → called out in the proposal and README; Quartermaster
  already handles `ErrorResponseException`; a test in each app moving to 0.2.0.
- [A slow usage endpoint delays the first call after a quiet spell] → only once per re-check time, outside the lock.
- [A usage check that costs] → `recheckAfter()` can be made longer or `Duration.ZERO`; the README says so.

## Migration Plan

Release 0.2.0. Quartermaster then moves to it (its `IllegalStateException` handler already covers
`ErrorResponseException` separately), and the betting app swaps `StewardGuard` for `AllowanceInterceptor`.
