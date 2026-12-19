package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.endpoint.Stale;

/** tidy-surface: a store of the app's own from get, put and remove; and a warning for one that keeps no fetch log. */
class KeyValueStoreTest {

    static final Clock TEN_AM = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);

    @Spends("scores-api")
    interface Sdk {
        @Stale(after = "6h")
        List<String> fixtures(String league);
    }

    /** A map standing in for Redis, a file or a cloud table. */
    static final class MapValues implements AllowanceStore.KeyValue {
        final Map<String, String> map = new ConcurrentHashMap<>();
        public String get(String key) { return map.get(key); }
        public void put(String key, String value) { map.put(key, value); }
        public void remove(String key) { map.remove(key); }
    }

    /** A store of the app's own that keeps only the count and runs. */
    static final class MyStore implements AllowanceStore {
        private final MemoryAllowanceStore inner = new MemoryAllowanceStore();
        public Optional<Row> read(String resource) { return inner.read(resource); }
        public void write(String resource, Row row) { inner.write(resource, row); }
        public void recordRun(String resource, String action, String settings, long cost, Instant at) { inner.recordRun(resource, action, settings, cost, at); }
        public List<Long> recentRuns(String resource, String action, String settings, int count) { return inner.recentRuns(resource, action, settings, count); }
    }

    @Test
    void theCountAndTheFetchLogSurviveANewSteward() {
        MapValues values = new MapValues();
        Steward steward = new Steward(List.of(ForTestsTest.SCORES), AllowanceStore.of(values), TEN_AM);
        for (int i = 0; i < 3; i++) {
            steward.spend("scores-api").run(() -> "GET /results/PL");
        }
        StewardEndpoints endpoints = new StewardEndpoints(steward);
        endpoints.register(Sdk.class, league -> List.of("Arsenal v Leeds"));
        assertThat(endpoints.call(Sdk::fixtures, "PL").fetchIfDue()).isTrue();
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(996);

        Steward restarted = new Steward(List.of(ForTestsTest.SCORES), AllowanceStore.of(values), TEN_AM);
        StewardEndpoints again = new StewardEndpoints(restarted);
        again.register(Sdk.class, league -> List.of("Arsenal v Leeds"));
        assertThat(restarted.balance("scores-api").remaining()).isEqualTo(996);
        assertThat(again.call(Sdk::fixtures, "PL").due().due()).as("fetched an hour ago at most: not due").isFalse();
        assertThat(values.map.keySet()).allMatch(k -> k.startsWith("steward/scores-api/"));
    }

    @Test
    void aStoreWithNoFetchLogIsWarnedAbout() {
        StewardEndpoints endpoints = new StewardEndpoints(new Steward(List.of(ForTestsTest.SCORES), new MyStore(), TEN_AM));
        assertThat(endpoints.noFetchLog("scores-api"))
                .isEqualTo("MyStore keeps no fetch log: every call of scores-api's endpoints is always due");
        assertThat(new StewardEndpoints(Steward.forTests(ForTestsTest.SCORES)).noFetchLog("scores-api")).isNull();
    }
}
