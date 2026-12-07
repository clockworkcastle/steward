# Tasks

## 1. Reset header and pace wait

- [x] 1.1 `ConfiguredAllowancesTest`: `reset-header` + `reset-format: epoch-seconds` with `left-header` (412 left, starts again 2026-12-08 00:00 UTC); `reset-header` replacing `x-ratelimit`'s; `reset-format: unix` stops the start, naming the setting and the three choices
- [x] 1.2 `AllowanceProperties`: `resetHeader`, `resetFormat`; `ConfiguredAllowance.headers` applies them
- [x] 1.3 `ConfiguredAllowancesTest`: `pace: 10/minute` + `pace-wait: 5s` refuses at once when the slot is 40 s away; `pace-wait` without `pace` stops the start
- [x] 1.4 `AllowanceProperties.paceWait`; `ConfiguredAllowance.pace` applies `waitingAtMost`

## 2. Used-up rule

- [x] 2.1 `ConfiguredAllowancesTest`: `used-up-status: 401` + `used-up-retry-after: 0s` → a 401 with no `Retry-After` is used up; neither set → the interface's default (429 over 60 s yes, 429 in 30 s no)
- [x] 2.2 `AllowanceProperties.usedUpStatus`, `usedUpRetryAfter`; `ConfiguredAllowance.usedUp`

## 3. Usage endpoint

- [x] 3.1 `ConfiguredAllowancesTest`, against a local `HttpServer` (never a real API): `usage-url` answering `X-RateLimit-Remaining: 587`, `-Limit: 1000` → 587 of 1,000 left at start-up (memory store), the request not counted; `usage-cost: 1` → 1 counted per check; a 500 → the "Couldn't read the API's count" warning; `usage-url` with `headers: none` stops the start
- [x] 3.2 `AllowanceProperties.usageUrl`, `usageCost`; `ConfiguredAllowance.usage()` over the JDK's `HttpClient` (10 s timeouts), read with the allowance's headers; `usageCost()`

## 4. Docs and release

- [ ] 4.1 README: Allowances' intro (only a usage check needing a key from outside configuration needs a class); every Options row with its `application.yaml` name; Usage Headers' own names show `reset-header` in YAML; Rate Limits and When The API Refuses A Call show the YAML; `AllowanceProperties`' javadoc example
- [ ] 4.2 Spec "Checked by" lines; CHANGELOG 0.7.0; `docs/ideas.md` (freshness moves to a later version)
- [ ] 4.3 pom 0.7.0; `.\run test` green (Steward, Quartermaster, the betting app); archive; tag `v0.7.0` (the user pushes); rebuild the site and `llms.txt`
