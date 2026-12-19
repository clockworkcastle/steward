# Searches

Each call is tracked with its arguments, so a search for something new is always fetched, and the same search again
within its `@Stale(after)` is read from what's saved. But a search can't be planned (nobody knows what people will type),
and with a limited API each one costs a call. Two ways to offer a search:

- **Keep your own copy and search it** (best when you can): fetch the lists you need, only what's stale and planned to
  fit, then search your own tables. Searching then costs nothing, however many people use it.
- **Call the API's search** when a copy doesn't work: the data is too large to copy (every product in a shop, every
  address in a country), it changes too fast to be worth keeping (live prices), the API's terms don't let you store
  it, or searches are rare enough that a copy would cost more calls than it saves. Each search is then checked and
  counted, like a [single call](../../configuration/endpoints.md#vendor-sdk); give it a `@Stale(after)` only if the same searches come up again.
