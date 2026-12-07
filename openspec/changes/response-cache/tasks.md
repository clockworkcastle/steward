# Tasks

## 1. Steward

- [ ] 1.1 `ResponseCacheTest`: fresh, too old, low (stale), `Steward.fresh`, no key saved, size cap, no rule no caching, both clients
- [ ] 1.2 `cache` rules, `stale-if-low`, `secret-params` and `steward.cache.max-size` in `AllowanceProperties`/`Allowance`; refused at start when a key-like parameter isn't listed
- [ ] 1.3 The store: `steward_response` (JDBC) and memory; size cap
- [ ] 1.4 `AllowanceInterceptor` and `AllowanceHttpClient` serve and save; `X-Steward-Cache`; `Steward.fresh`
- [ ] 1.5 README: the Caching page about Steward's cache (rules, stale-if-low, fresh, the header, secret params); Storage lists the table; CHANGELOG; version

## 2. Release

- [ ] 2.1 `.\run test` green; site rebuilt; archive; tag (the user pushes)
