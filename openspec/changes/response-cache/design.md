# Design

## Decisions

- **Where:** in `AllowanceInterceptor` and `AllowanceHttpClient`, before the check: a fresh hit returns a built
  response and never reaches `Steward.spend`. The decision is one method on Steward (`saved(resource, request)`), so
  both clients behave the same.
- **Key:** method + path + query, with `secret-params` removed and the rest sorted; headers aren't part of it (an API
  whose answer varies by header, other than auth, isn't cached: documented).
- **Rules:** the first matching `path` (Ant pattern, as Spring's `PathPattern`) wins; no match means no caching.
  `fresh-for` is a duration or `forever`. `stale-if-low` applies when the call would be refused at its priority:
  a saved response up to that old is returned, marked stale, instead of `Refused`.
- **Stored:** `steward_response(resource, request_key, status, content_type, body, saved_at)`; created with Steward's
  other tables (`create-tables`), and listed for apps with their own migrations. Memory mode keeps a map. Only 200s.
- **Size:** `steward.cache.max-size` (default 50MB) over all bodies; the oldest saved are removed first.
- **`Steward.fresh`:** a ScopedValue, like `Steward.at`; inside it a rule never serves a saved response (it still saves the new one).
- **Logs and traces:** names and times only, as now ("scores-api GET /fixtures/{id}: hit"); never the body or the query.

## Risks / Trade-offs

- A wrong rule serves old data → every served response is marked, and `Steward.fresh` gets new.
- Raw bodies take space, and duplicate data an app already keeps in its own tables → opt-in per path; capped.
- Keys in URLs → `secret-params` is required whenever the allowance's key is a query parameter; Steward refuses to
  start if a rule exists and a request it would save carries a parameter named like a key (`key`, `apiKey`,
  `api_key`, `token`) not listed (it warns which).
