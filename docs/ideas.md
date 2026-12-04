# Ideas for later

Not planned yet: noted so they aren't lost. Each becomes an OpenSpec change when it's wanted.

## Guard our own API (inbound allowances)

Today Steward guards calls going **out** to other APIs. The same idea pointed **in**: limit how often callers may use
an app's own endpoints, e.g. "each API key: 1,000 calls a day to /api/forecast/**".

- A Spring filter or interceptor that matches a request to an allowance (by path, and by caller: an API key or user),
  counts it and refuses it when it's used up.
- Answers `429 Too Many Requests` with `X-RateLimit-Limit`, `X-RateLimit-Remaining` and `X-RateLimit-Reset`.
- Allowances per caller (plans: free 1,000 a day, paid 100,000), and the usage records to bill from (the "charge by
  usage" case).
- Rates (5 a second) stay with Bucket4j beside it; Steward keeps the budget.
- Not for a local single-user app (its only caller is the browser): for an API others call.
- It's each caller's allowance, not protection from floods (DoS): that stays with a gateway, a firewall or a rate
  limiter in front.

## Wait out a 429's Retry-After

After a `429 Too Many Requests`, hold background work on that API until the time its `Retry-After` gives, so an app
doesn't spend its retries on a wall. Normal and essential work would still go (and fail fast) as now.

Priorities, the guard, real costs, mismatch warnings and cache affordability are now planned in
`openspec/changes/steward-costs`.

## Not just APIs: any metered resource

A free database's reads or writes a day, an AI model's tokens, emails or texts a day, a storage service's operations:
an allowance is just a name, a unit, a limit and a period. Today: `spend`/`spent` around the work. Later, guards
like the HTTP one for other clients: a `JdbcClient` or repository wrapper counting queries (or rows read, where the
provider meters those), and readers for providers that report usage (e.g. a database's usage API).
