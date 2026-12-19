package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.OnActionsApi.GameFinished;

/** typed-actions: lists of calls in the app's words (@Describe, CallNames) and why a call isn't due. */
class DescribeTest {

    EndpointsTest.Moving clock = new EndpointsTest.Moving();
    Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore(), clock);
    StewardEndpoints endpoints = new StewardEndpoints(steward, OnActionsApi.rules());
    OnActionsApi api = endpoints.register(OnActionsApi.class, new OnActionsApi.Sdk());

    @Test
    void inTheAppsWords() {
        endpoints.useNames((param, value) -> param.equals("league") && "PL".equals(value) ? "Premier League" : null);
        endpoints.call(OnActionsApi::results, "PL").read(() -> "saved");
        Calls.Entry pl = endpoints.calls(OnActionsApi::results).calls().get(0);
        assertThat(pl.label()).isEqualTo("Premier League · results");
        assertThat(pl.why()).isEqualTo("scores for form and the model");
        assertThat(pl.group()).isEqualTo("Premier League");
        assertThat(pl.due()).isFalse();
        assertThat(pl.notDueBecause()).isEqualTo("waiting for GameFinished");
        Calls.Entry elc = endpoints.calls(OnActionsApi::results).calls().get(1);
        assertThat(elc.label()).as("no name given: the value").isEqualTo("ELC · results");
        assertThat(elc.notDueBecause()).as("never fetched: due").isNull();
    }

    @Test
    void theReasons() {
        endpoints.call(OnActionsApi::results, "PL").read(() -> "saved");
        endpoints.call(OnActionsApi::table, "PL").read(() -> "saved");
        clock.now = clock.now.plus(Duration.ofHours(2));
        assertThat(endpoints.state(endpoints.all().stream().filter(e -> e.name.equals("OnActionsApi.table")).findFirst().orElseThrow(),
                new Object[] {"PL"}, null).why()).isEqualTo("fetched 2 h ago");
        steward.publish(new GameFinished("PL", 5512, List.of()));
        assertThat(endpoints.calls(OnActionsApi::results).calls().get(0).due()).isTrue();
    }

    @Test
    void withoutDescribeTheCallsKey() {
        assertThat(endpoints.calls(OnActionsApi::squad).calls()).extracting(Calls.Entry::label).containsExactly("OnActionsApi.squad(0)");
    }

    @io.github.clockworkcastle.steward.Spends("scores-api")
    interface Squads {
        @io.github.clockworkcastle.steward.endpoint.ForEach(Brentford.class)
        @io.github.clockworkcastle.steward.endpoint.Stale(on = GameFinished.class)
        @io.github.clockworkcastle.steward.endpoint.Describe(what = "squad", group = "team", notDue = "saved after their last game")
        String squad(long team);
    }

    /** One team: 64. */
    static final class Brentford implements io.github.clockworkcastle.steward.endpoint.Values {
        public java.util.Collection<?> values() { return List.of(64L); }
    }

    @Test
    void theAppsGroupsAndReasons() {
        endpoints.useNames(new CallNames() {
            public String name(String param, Object value) { return "Brentford"; }
            public String group(String param, Object value) { return "Playing Sat 20 Dec"; }
        });
        endpoints.register(Squads.class, team -> "[]");
        endpoints.call(Squads::squad, 64L).read(() -> "saved");
        Calls.Entry c = endpoints.calls(Squads::squad).calls().get(0);
        assertThat(c.label()).isEqualTo("Brentford · squad");
        assertThat(c.group()).isEqualTo("Playing Sat 20 Dec");
        assertThat(c.notDueBecause()).isEqualTo("saved after their last game");
    }
}
