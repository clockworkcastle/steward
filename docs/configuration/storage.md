# Storage

Where Steward keeps its count of what's been spent:

- **[In Your Database](#in-your-database)** – survives a restart. The default when the app has one.
- **[In Memory](#in-memory)** – nothing to set up, but a restart forgets.
- **[Somewhere Else](#somewhere-else)** – Redis, a file, another service.

Pick one with `steward.store` in `application.yaml`, or, [without Spring](allowances.md#as-a-plain-java-class), pass it to
`new Steward(...)`.

## In Your Database

<!-- tabs: on the docs site, these are tabs -->

### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  store: database
```

#### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `steward.create-tables` | Steward makes its own tables; `false` if your migrations do | no | `true` |
| `steward.store` | where the count is kept: `database` or `memory` | no | the database, if there is one |

<!-- /code-tabs -->

### Without Spring

<!-- code-tabs -->

```java
JdbcAllowanceStore store = new JdbcAllowanceStore(dataSource);   // any DataSource
store.createTable();                                              // its tables, if they aren't there
Steward steward = new Steward(allowances, store);
```

#### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `new JdbcAllowanceStore(dataSource)`, `new MemoryAllowanceStore()` | where the count is kept: `database` or `memory` | no | the database, if there is one |
| `store.createTable()` | Steward makes its own tables; `false` if your migrations do | no | `true` |

<!-- /code-tabs -->

<!-- /tabs -->

Steward makes its tables itself at start-up, if they aren't there:

- **`steward_allowance`** – one row per allowance.
- **`steward_run`** – what each run of an action cost, for the actual cost.
- **`steward_share`** – each person's spend on a pooled allowance this period (an id the app passes, not personal data).
- **`steward_period`** – each period as it ended (spent, refused, when it ran out), for the "keeps running out" warning.
- **`steward_fetch`** – when each [endpoint](endpoints.md) call was last fetched and saved, so it's due again only after
  it goes stale. The call is kept by name and arguments, such as "ScoresApi.fixtures(PL)", never with an API key: a
  parameter named like a key is left out.

They're in `steward/schema.sql`, in the jar. The SQL is plain (no database-specific upserts) and tested on SQLite. The
schema uses `TEXT` and `INTEGER`, which SQLite and PostgreSQL accept. On a database that wants other types (MySQL,
Oracle), make the tables with [your own migrations](#your-own-migrations-flyway-liquibase).

## In Memory

<!-- tabs: on the docs site, these are tabs -->

### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  store: memory
```

#### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `steward.store` | where the count is kept: `database` or `memory` | no | the database, if there is one |

<!-- /code-tabs -->

### Without Spring

<!-- code-tabs -->

```java
Steward steward = new Steward(allowances, new MemoryAllowanceStore());
```

#### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `new JdbcAllowanceStore(dataSource)`, `new MemoryAllowanceStore()` | where the count is kept: `database` or `memory` | no | the database, if there is one |

<!-- /code-tabs -->

<!-- /tabs -->

A restart forgets what was spent, so:

- **Steward catches up** from the API's next response, or at start-up if the API has a usage check.
- **Until then, optional work waits.** Normal and essential work go on.

An API that says nothing about what's remaining is safest in the database.

## Somewhere Else

Give Steward three methods over your storage (Redis, a file, a cloud table), and it keeps everything there: the
count, runs, periods, shares and the fetch log, as text under keys starting `steward/`:

```java
AllowanceStore store = AllowanceStore.of(new AllowanceStore.KeyValue() {
    public String get(String key) { return redis.get(key); }
    public void put(String key, String value) { redis.set(key, value); }
    public void remove(String key) { redis.del(key); }
});
```

Make `store` a bean, or, without Spring, pass it to `new Steward(...)`. A class implementing `AllowanceStore` directly
must keep the fetch log too, or every endpoint call is always due; Steward warns at start-up if it doesn't.

## Your Own Migrations (Flyway, Liquibase)

Steward makes its tables itself; it doesn't use Flyway or Liquibase. This is only for an app whose own migrations
must be the only thing that changes its database:

1. **Copy** – `steward/schema.sql` from the jar into a migration: `src/main/resources/db/migration/V7__steward.sql`.
2. **Turn Steward's off** – so it doesn't make them:

   ```yaml
   steward:
     create-tables: false
   ```

3. **Test it** – a test that fails if a new Steward adds to its tables, so an upgrade can't slip by:

   ```java
   @Test
   void ourMigrationMakesStewardsTables() throws IOException {
       assertThat(sql("/db/migration/V7__steward.sql")).isEqualTo(sql("/steward/schema.sql"));
   }

   String sql(String file) throws IOException {   // without comments and spacing
       try (InputStream in = getClass().getResourceAsStream(file)) {
           return new String(in.readAllBytes(), UTF_8).replaceAll("--[^\\n]*", "").replaceAll("\\s+", " ").trim();
       }
   }
   ```

When the test fails, add a migration with what's new (`V8__steward_more.sql`) and compare both. Steward only ever adds
tables or columns; it never changes or removes them. `steward_fetch` is its note of when each
[endpoint](endpoints.md) call was fetched: if your app ever wipes its data, empty `steward_fetch` too, or those calls
look fresh while their data is gone.
