# Configuration

After [installing](../README.md#install), tell Steward about each API your app calls, such as the Football Scores API in the
[example](../README.md#example) (not an API your app serves), and where to keep its count:

1. **[Endpoints](configuration/endpoints.md)** – define the endpoints you use once, as an interface, register it and call it.
2. **[Allowances](configuration/allowances.md)** – how much of each API you may use, its [usage headers](configuration/allowances/usage-headers.md), and how long
   its calls go stale.
3. **[Storage](configuration/storage.md)** – where Steward keeps its count: your database, memory, or somewhere else.
