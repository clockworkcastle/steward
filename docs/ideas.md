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

After a `429 Too Many Requests`, hold optional work on that API until the time its `Retry-After` gives, so an app
doesn't spend its retries on a wall. Normal and essential work would still go (and fail fast) as now.


## Not just APIs: more readers

`@Spends` now guards any method, and `usage()` reads a provider's own count. Still to come: ready-made readers for
providers that report usage in other ways (a database's usage API, an AI provider's token counts in its answers).
