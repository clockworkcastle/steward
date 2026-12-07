# Proposal

## Why

Steward's docs and code reach past APIs: database reads, AI tokens, texts a day. There's no use for them yet, and they
make every page longer and the model harder to follow. Steward should be for APIs for now; the rest can come back
when there's a real case.

## What Changes

- **Docs about APIs only:** What It Is lists API uses only; Set Up's Clients is the API's client alone (RestClient,
  Java's HttpClient, Vendor SDK, Annotations), without the Database, AI Agent and Other sections; the allowance intro,
  units ("calls", "credits"), Modes' example and Limitations lose every database and AI line. Nothing says they were
  there.
- **No code changes:** there was no database or AI code, only docs using `spend(...)`. `spend(resource, most, call,
  cost)` stays: a vendor SDK's call whose empty response is free needs it ("What counts").

## Capabilities

### New Capabilities
None.

### Modified Capabilities
None: the requirements are already about API calls.

## Out of Scope

- Databases and AI agents (later, as their own change, when there's a use).
- The response cache (its own change, `response-cache`).
