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

## Spending the reserve (priorities)

A reserve that nothing can spend only matters if something else uses the key. Calls should say how much they matter:
ordinary ones stop at the reserve, essential ones may spend it (e.g. the bet-window odds that a bet depends on, not a
background refresh). Goes with `steward-costs`.

## Knowing what a call really cost, by itself

Today the caller says what a call cost, and the API's own count (`said`) corrects what's left. Better:

- a `RestClient` interceptor per vendor (`steward.guard("goal-api")`) that checks before sending and reads the answer's
  headers itself, so nothing needs wiring call by call and nothing slips past;
- per-vendor header readers (`X-RateLimit-Remaining`, `x-requests-remaining`, `x-requests-last`...);
- the real cost from the API (its "this call cost" header, else what's left before less after), recorded instead of
  the declared one, with a warning when they differ.
