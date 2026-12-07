# Proposal

## Why

The cheapest call is the one you don't make, but today the app has to build its own cache in front of Steward and
decide itself when data is too old. Steward already sits on every call and knows the allowance, so it can keep the
responses and decide, by rules the app gives, whether to call or hand back a saved one: older data when the allowance
is low, a fresh call when the person asks.

## What Changes

- **A response cache in Steward, per allowance, by path:**
  ```yaml
  steward:
    allowances:
      scores-api:
        cache:
          - path: /fixtures/**
            fresh-for: 6h
          - path: /results/2025/**
            fresh-for: forever
        stale-if-low: 24h          # when only the reserve is left: hand back data up to this old rather than refuse
  ```
  A GET through Steward's `RestClient` interceptor or `HttpClient` whose saved response is fresh is answered from it:
  no call, nothing spent. Otherwise it's checked, sent, counted and (if 200) saved.
- **The raw response** (status, content type, body), never parsed: no mapping to tables. The app's code doesn't change.
- **Kept where Steward keeps its count:** a `steward_response` table in database mode, or memory; capped in size
  (`steward.cache.max-size`, oldest out first).
- **Never a key:** the saved request leaves out auth headers and the query parameters named in `secret-params`
  (such as `apiKey`); keys never reach the table.
- **`Steward.fresh(() -> ...)`** skips saved responses for calls inside it (a Refresh button).
- **Each response says where it came from:** an `X-Steward-Cache` header ("hit; age=7200", "stale; age=30000",
  "miss"), so a page can say "updated 2 hours ago".
- **Docs:** the Caching page is about Steward's cache; the app's own tables stay as one line ("data you keep for good
  belongs in your own tables").

## Capabilities

### New Capabilities
None.

### Modified Capabilities
- `api-allowance`: responses can be saved and served by rule.

## Out of Scope

- `Calls` marking a call due or not from the cache's freshness (later: the app still says).
- Refreshing early when calls would go unused (later).
- The API's own `Cache-Control`/`ETag` (later; rules only for now).
- `spend(...)` and `@Spends` (a vendor SDK's responses aren't HTTP responses Steward sees).
- POST and other methods.
