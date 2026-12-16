package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.PayloadApplicationEvent;
import org.sqlite.SQLiteDataSource;

import io.github.clockworkcastle.steward.OnActionsApi.GameFinished;
import io.github.clockworkcastle.steward.OnActionsApi.LiveRefresh;
import io.github.clockworkcastle.steward.OnActionsApi.NewSeason;
import io.github.clockworkcastle.steward.endpoint.StaleOn;
import io.github.clockworkcastle.steward.endpoint.StewardApi;

/** typed-actions: endpoints go stale on actions, matched by field name; now fetches; kept over a restart. */
class StaleOnTest {

    EndpointsTest.Moving clock;
    Steward steward;
    Endpoints endpoints;
    OnActionsApi.Sdk sdk;
    OnActionsApi api;

    @BeforeEach
    void open() {
        open(new MemoryAllowanceStore());
    }

    void open(AllowanceStore store) {
        clock = new EndpointsTest.Moving();
        steward = new Steward(List.of(Fixtures.QUIET_SCORES), store, clock);
        endpoints = new Endpoints(steward, OnActionsApi.rules());
        sdk = new OnActionsApi.Sdk();
        api = endpoints.register(OnActionsApi.class, sdk);
    }

    boolean fetched(Endpoints.M2<OnActionsApi, String, String> m, String value) {
        return endpoints.readWithInfo(m, value, () -> "saved").fetched();
    }

    @Test
    void oneLeague() {
        fetched(OnActionsApi::results, "PL");
        fetched(OnActionsApi::results, "ELC");
        clock.now = clock.now.plus(Duration.ofHours(2));
        steward.publish(new GameFinished("PL", 5512, List.of(64L, 65L)));
        assertThat(endpoints.calls(OnActionsApi::results).calls()).extracting(c -> c.label() + " " + c.due() + " " + c.notDueBecause())
                .containsExactly("PL · results true null", "ELC · results false waiting for GameFinished");
        assertThat(fetched(OnActionsApi::results, "PL")).isTrue();
        assertThat(fetched(OnActionsApi::results, "ELC")).isFalse();
        assertThat(fetched(OnActionsApi::results, "PL")).as("fetched again: not due").isFalse();
    }

    @Test
    void bothTeams() {
        for (long team : List.of(64L, 65L, 66L)) {
            endpoints.read(OnActionsApi::squad, team, () -> "saved");
        }
        clock.now = clock.now.plusSeconds(60);
        steward.publish(new GameFinished("PL", 5512, List.of(64L, 65L)));
        sdk.calls.clear();
        for (long team : List.of(64L, 65L, 66L)) {
            endpoints.read(OnActionsApi::squad, team, () -> "saved");
        }
        assertThat(sdk.calls).containsExactly("squad 64", "squad 65");
    }

    @Test
    void noFieldsMatchEveryCall() {
        fetched(OnActionsApi::teams, "PL");
        fetched(OnActionsApi::teams, "ELC");
        clock.now = clock.now.plusSeconds(60);
        steward.publish(new NewSeason());
        assertThat(fetched(OnActionsApi::teams, "PL")).isTrue();
        assertThat(fetched(OnActionsApi::teams, "ELC")).isTrue();
    }

    @Test
    void besideStaleAfterEitherMakesItDue() {
        fetched(OnActionsApi::table, "PL");
        clock.now = clock.now.plus(Duration.ofHours(7));                 // past its 6 hours
        assertThat(fetched(OnActionsApi::table, "PL")).isTrue();
        clock.now = clock.now.plusSeconds(60);
        steward.publish(new GameFinished("PL", 1, List.of()));
        assertThat(fetched(OnActionsApi::table, "PL")).isTrue();
    }

    @Test
    void nowFetchesStraightAway() {
        steward.said("scores-api", 900L, 1000L, null);
        steward.run(new LiveRefresh(42, "PL"), () -> null);
        assertThat(sdk.calls).containsExactly("stats 42");
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(899);
    }

    @Test
    void nowLeavesForLaterWhatDoesntFit() {
        steward.said("scores-api", 50L, 1000L, null);                      // all kept spare
        steward.publish(new GameFinished("PL", 5512, List.of(64L)));       // scorers: now
        assertThat(sdk.calls).isEmpty();
        assertThat(steward.balance("scores-api").warnings()).anyMatch(w -> w.text().startsWith("OnActionsApi.scorers(PL) left for later"));
    }

    @Test
    void keptOverARestart(@TempDir Path dir) {
        SQLiteDataSource data = new SQLiteDataSource();
        data.setUrl("jdbc:sqlite:" + dir.resolve("app.db"));
        JdbcAllowanceStore store = new JdbcAllowanceStore(data);
        store.createTable();
        open(store);
        fetched(OnActionsApi::results, "PL");
        clock.now = clock.now.plusSeconds(60);
        steward.publish(new GameFinished("PL", 5512, List.of(64L)));
        open(new JdbcAllowanceStore(data));                                // the app starts again
        clock.now = clock.now.plusSeconds(120);
        assertThat(fetched(OnActionsApi::results, "PL")).isTrue();
    }

    @StewardApi("scores-api")
    interface Wrong {
        @StaleOn(OrderShipped.class)
        String fixtures(String league);

        record OrderShipped(long orderId) implements StewardAction {
        }
    }

    @Test
    void fieldsThatMatchNoParameterStopTheStart() {
        assertThatThrownBy(() -> endpoints.register(Wrong.class, league -> "[]"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Wrong.fixtures: OrderShipped has no field named like its parameters (league)");
    }

    @Test
    void aSpringEventDoesTheSame() {
        fetched(OnActionsApi::results, "PL");
        clock.now = clock.now.plusSeconds(60);
        new StewardAutoConfiguration().stewardActionEvents(steward)
                .onApplicationEvent(new PayloadApplicationEvent<>(this, new GameFinished("PL", 5512, List.of(64L))));
        assertThat(fetched(OnActionsApi::results, "PL")).isTrue();
    }

    @Test
    void theAppsOwnLastFetchCarriesOverOnce() {
        endpoints.fetched(OnActionsApi::table, "PL", clock.now.minus(Duration.ofHours(1)));   // the app's marker: an hour ago
        assertThat(fetched(OnActionsApi::table, "PL")).as("6 hours not passed: not due").isFalse();
        endpoints.fetched(OnActionsApi::table, "PL", clock.now.minus(Duration.ofDays(2)));    // Steward knows it now: ignored
        assertThat(fetched(OnActionsApi::table, "PL")).isFalse();
        assertThat(sdk.calls).isEmpty();
    }
}
