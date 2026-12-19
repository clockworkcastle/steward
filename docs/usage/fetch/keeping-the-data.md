# Keeping The Data

Steward never keeps or maps your data: `@SaveWith` hands each response to your own saver (here `FixtureSaver`,
with your app's repository), then notes the fetch, in one short transaction after the call. A save that fails notes nothing, so the call stays due. Keep it however suits you:

<!-- tabs: on the docs site, these are tabs -->

## Table Rows

Spring Data JDBC maps it to your table, so you can query it:

```java
@Table("fixture")
public record Fixture(@Id long id, String league, String home, String away, Instant kickoff) { }

public interface FixtureRepository extends ListCrudRepository<Fixture, Long> {
    List<Fixture> findByLeague(String league);
}

// on the endpoint: @SaveWith(FixtureSaver.class)
record FixtureSaver(FixtureRepository fixtures) implements Saver<List<Fixture>, Void> {
    public void save(List<Fixture> response, Void none) { fixtures.saveAll(response); }
}
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

## In-Memory Cache

Spring's cache (Caffeine, say), with `has` so a restart that empties it makes the calls due again:

```java
@SaveWith(CachedFixtures.class)

record CachedFixtures(FixtureCache cache) implements Saver<List<Fixture>, Args> {      // Args: the call's values by name
    public void save(List<Fixture> response, Args args) { cache.put(args.text("league"), response); }
    public boolean has(Args args) { return cache.has(args.text("league")); }
}
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

## Anything Else

A file, Redis, another service: any class that takes the response. With your own class for the interface (an SDK, the
Java HttpClient), you can save in it instead, with the fetch:

```java
public List<Fixture> fixtures(String league) {
    List<Fixture> fixtures = sdk.fixtures(league);
    StewardEndpoints.save(() -> fixtureFiles.write(league, fixtures));   // saved and noted together once this returns
    return fixtures;
}
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

<!-- /tabs -->

Steward's note of what was fetched and your data should last as long as each other: data in tables with
`steward.store: database`, data in memory with `steward.store: memory`, or a `has` check.

## Endpoints Or Spring's Cache?

Spring's `@Cacheable` also reuses a copy until it expires, and with Steward counting its misses it's enough when you
only need "don't call this again for a while", an in-memory copy is fine, and the allowance is roomy. Endpoints add
what a cache can't know:

- **What's coming** – a cache only knows what it was asked for, and can't say how old it is. Steward knows every call
  your app will make (`@ForEach`) and when each was fetched, so a plan can say what tomorrow costs before it runs.
- **The allowance** – a cache refetches when an entry expires, however little is left. Steward checks first, and with
  only the reserve left it uses what's saved (`stale-if-low`).
- **Your own tables** – a cache holds each response as it came; with endpoints the data goes where you can query it,
  and survives a restart.
