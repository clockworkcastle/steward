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
broken usage endpoint isn't hammered, and adds a "Couldn't read the API's count" warning. A check's own cost is
`usageCost()` (a new `Allowance` default, 0), spent when it's made. Worst case, an API with no headers and steady
traffic: one check per re-check time (96 a day at 15 minutes), which is why the README says to point `usage()` at a
free endpoint (most are: The Odds API's sports list, GitHub's rate-limit endpoint) or lengthen the time.
*Instead of:* a scheduled re-check (needs a scheduler, spends checks when nothing's happening); a re-check only
before refusing (misses drift that lets a call through that shouldn't go).

**`AllowanceInterceptor`, with `StewardGuard extends AllowanceInterceptor`**, `@Deprecated(since = "0.2.0",
forRemoval = true)`. Spring names interceptors for what they do (`BasicAuthenticationInterceptor`).

**A refusal's 503: `RefusedAdvice`**, a `@RestControllerAdvice` with an `@ExceptionHandler(Steward.Refused.class)`
returning `ResponseEntity<ProblemDetail>` (503, the reason as the detail) with `Retry-After` from `Refused.retryAfter()`
(the reset, the API's Retry-After, or the pace's next slot). Auto-configured only in web apps
(`@ConditionalOnWebApplication`), `@Order(LOWEST_PRECEDENCE)` and registered after the app's beans, so an app's own
handler (Quartermaster's for `IllegalStateException`) wins. This is Spring's documented way to render RFC 9457 errors
from an exception handler.
*Instead of:* `Refused extends ErrorResponseException` (makes spring-web required for every app, database-only ones
too, and breaks code catching `IllegalStateException`; chosen against with the user, 4 Dec 2026).

**Allowances from configuration:** `steward.allowances.<name>` bound to a record (`label`, `unit`, `limit`,
`period`, `reserve`, `optional-floor`, `headers`: `x-ratelimit` / `ietf` / `ietf-structured` / `none` or
`left` + `cost` names, `charges`, `pace: 10/minute`, `recheck-after`), each turned into an `Allowance` alongside the
beans. A usage check needs code, so it stays bean-only.

**`Headers.withUsed(name)`:** a new optional field; when an answer has both left and used, the limit said is their
sum. The app's allowance names the header, as with `withCost`: nothing vendor-specific in Steward.

**The API's own refusals:** the interceptor already reads 429s (`rateLimited`). A new `Allowance.usedUp(status, retryAfter)`
(default: a 429 whose `Retry-After` is more than a minute away; a bare or short one stays a speed limit's, as 0.1 had it) names
the answers that mean "used up" (e.g. The Odds API's 401 with its quota message). On one: headers if any; else
`catchUp` now when there's a usage check; else `left = 0` until the reset or `Retry-After`. Never counted as spent.
*Instead of:* sending until the API's headers come back (each refused call wasted, and some APIs bill instead of
refusing).

**One jump reported:** after each answer with a left header, the fall since the last one is compared with what
Steward counted between them; more than `max(10, 5% of the limit)` unexplained adds a warning "The API's count fell
N more than our M calls since its last answer: is another app using this key?" and logs it at WARN (resource and
numbers only). The existing pattern warning stays for slow leaks.

**`steward.most(action, units, settings)`**: the highest of the last 10 runs once there are 3, else the declared
cost. `room` and `estimate` keep using the likely cost; an app that wants the cautious figure asks for it.

**Spring optional, one jar.** `spring-jdbc` and `spring-boot-autoconfigure` become `<optional>` (spring-web,
Actuator and Micrometer already are). Every Spring Boot app already has the auto-configure jar, so nothing changes
for one. The core classes (`Steward`, `Allowance`, `Headers`, `Action`, `Plan`, `Pacer`, `Rechecks`, `Watching`,
`Learnt`, the stores, `AllowanceHttpClient`) use no Spring or Micrometer class; logging is already the JDK's
`System.Logger`. `StewardBoundaryTest` names the Spring-only classes and fails if any other uses Spring.
*Instead of:* two jars, `steward-core` and a Spring Boot starter (Resilience4j's way): Spring Boot users would change
their dependency; it can still come at 1.0 if the optional jars confuse.

**`JdbcAllowanceStore` on plain JDBC.** The same SQL and `steward/schema.sql`, over a `DataSource`
(`PreparedStatement`, a connection per call, so SQLite's single writer is held only for a statement). The
auto-configuration uses it; `AllowanceRepository` is deprecated for removal. Steward's `CLAUDE.md` rule becomes "all
SQL in `JdbcAllowanceStore`, plain JDBC" (decided with the user, 4 Dec 2026).
*Instead of:* keeping `JdbcClient` with spring-jdbc optional: a non-Spring app that wants the database count would
add Spring's jars after all.

**`AllowanceHttpClient extends java.net.http.HttpClient`**, wrapping one, so it drops in wherever an `HttpClient` is:
`send` and `sendAsync` check before sending and read the answer after; everything else delegates. Reading an
answer (usage headers, the API's refusals, `Retry-After`) moves from `AllowanceInterceptor` into a package-private
`Answers`, given the status and a header lookup, which both use.
*Instead of:* `steward.send(client, request)`: not a drop-in, and easy to bypass by calling the client directly.

## Risks / Trade-offs

- [A slow usage endpoint delays the first call after a quiet spell] → only once per re-check time, outside the lock.
- [Optional jars confuse Maven users who expect a starter] → the README's Install says what each kind of app adds.
- [A usage check that costs] → `recheckAfter()` can be made longer or `Duration.ZERO`; the README says so.

## Migration Plan

Release 0.2.0. Quartermaster and the betting app then move to it: `AllowanceInterceptor` for `StewardGuard`, and the
betting app's Odds allowance can name `withUsed("x-requests-used")` and `usedUp` (401).
