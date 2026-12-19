# Testing

So your app's tests never call a real API, keep the count in memory and turn the start-up check off.

<!-- tabs: on the docs site, these are tabs -->

### In application.yaml

```yaml
steward:
  store: memory
  catch-up-on-start: false
```

### By Hand

`Steward.forTests` keeps the count in memory and takes the API's count as heard, so optional work runs as it would in
a running app (a new Steward in memory waits for the API's count first). With a fixed clock, too:

```java
Steward steward = Steward.forTests(Clock.fixed(tenAm, ZoneOffset.UTC), new ScoresAllowance());
steward.hooks().said("scores-api", 52L, 1000L, null);   // as if the API said 52 remaining
```

<sub>Example: [Football Scores API](../README.md#example)</sub>

<!-- /tabs -->

## Testing Endpoints

Bind Spring's `MockRestServiceServer` to the group's client, so the interface's calls get your canned responses, and
the saver, the note of what was fetched and plans all run as they would:

```java
static MockRestServiceServer server;

@Bean
RestClientHttpServiceGroupConfigurer testServer() {
    return groups -> groups.filterByName("scores-api").forEachClient((group, builder) ->
            server = MockRestServiceServer.bindTo(builder).build());
}

@Test
void refreshSavesWhatsDue() {
    server.expect(requestTo("https://api.football-scores.example/fixtures/PL"))
          .andRespond(withSuccess("[{\"id\": 1, \"home\": \"Arsenal\"}]", MediaType.APPLICATION_JSON));
    steward.plan().add(endpoints.calls(ScoresApi::fixtures)).run();
    assertThat(fixtures.findByLeague("PL")).hasSize(1);
}
```

<sub>Example: [Football Scores API](../README.md#example)</sub>

To test code that reads without any calls, run it inside `StewardEndpoints.savedOnly(() -> …)`.
