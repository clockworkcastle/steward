# Proposal

## Why

Steward's docs and code reach past APIs: database reads, AI tokens, texts a day. There's no use for them yet, and they
make every page longer and the model harder to follow. Steward should be for APIs for now; the rest can come back
when there's a real case.

## What Changes

- **Docs about APIs only:** What It Is drops "a free database plan" and "AI tokens"; Set Up's Clients is the API
  section alone (RestClient, Java's HttpClient, Vendor SDK, Annotations), without Database, AI Agent and Other; the
  allowance intro, units ("calls", "credits"), Modes' example and Limitations lose the database and AI lines.
- **`spend(resource, most, call, cost)`** (check up to a most, then count from the result: rows read, tokens used) is
  deprecated until 1.0; nothing an API does needs it (an API's own count comes from its headers).
- `spend(resource, cost, call)` and `@Spends` stay: they're how a vendor SDK's calls are counted.
- An allowance's unit stays the app's word ("calls", "credits", or anything else); the docs show API units only.

## Capabilities

### New Capabilities
None.

### Modified Capabilities
- `api-allowance`: "Any method guarded" is about API calls; the cost-from-the-result form is deprecated.

## Out of Scope

- Removing anything before 1.0 (deprecated only).
- The response cache (its own change, `response-cache`).
