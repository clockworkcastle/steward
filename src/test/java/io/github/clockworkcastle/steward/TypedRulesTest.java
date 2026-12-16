package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.CostEach;
import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.SaveWith;
import io.github.clockworkcastle.steward.endpoint.Saver;
import io.github.clockworkcastle.steward.endpoint.StaleAfter;
import io.github.clockworkcastle.steward.endpoint.StewardApi;
import io.github.clockworkcastle.steward.endpoint.Values;

/** typed-endpoint-rules: rules name classes, costs are numbers or per item, and the app's own class saves with the fetch. */
class TypedRulesTest {

    @StewardApi("scores-api")
    @Cost(1)                                             // every call, unless it says otherwise
    interface Api {
        @ForEach(Leagues.class)
        @StaleAfter("6h")
        String fixtures(String league);

        String odds(String sport, @CostEach String markets);

        @Cost(2)
        String table(@CostEach String[] leagues, @CostEach int days);
    }

    static final class Leagues implements Values {
        public Collection<?> values() { return List.of("PL", "ELC"); }
    }

    final Map<String, String> saved = new LinkedHashMap<>();
    boolean locked;
    final Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore());
    final Endpoints endpoints = new Endpoints(steward);
    final Api api = endpoints.register(Api.class, new Api() {
        public String fixtures(String league) {
            String body = league + " games";
            Endpoints.save(() -> {                       // saved with the fetch, once the call returns
                if (locked) {
                    throw new IllegalStateException("the table is locked");
                }
                saved.put(league, body);
            });
            return body;
        }
        public String odds(String sport, String markets) { return "{}"; }
        public String table(String[] leagues, int days) { return "[]"; }
    });

    private boolean due(String league) {
        return endpoints.calls(Api::fixtures).calls().stream().filter(c -> c.label().contains(league)).findFirst().orElseThrow().due();
    }

    private long spent() {
        return steward.balance("scores-api").spent();
    }

    @Test
    void savedAndLoggedTogether() {
        api.fixtures("PL");
        assertThat(saved).containsEntry("PL", "PL games");
        assertThat(due("PL")).as("fetched just now").isFalse();
        assertThat(due("ELC")).isTrue();
        assertThat(spent()).as("@Cost(1) on the interface").isEqualTo(1);
    }

    @Test
    void aFailingSaveLogsNothing() {
        locked = true;
        assertThatThrownBy(() -> api.fixtures("PL")).hasMessageContaining("the table is locked");
        assertThat(saved).isEmpty();
        assertThat(due("PL")).as("still due").isTrue();
        assertThat(spent()).as("the call was made").isEqualTo(1);
    }

    @Test
    void outsideACallItJustRuns() {
        Endpoints.save(() -> saved.put("x", "y"));
        assertThat(saved).containsKey("x");
    }

    @Test
    void costsPerItem() {
        api.odds("soccer_epl", "h2h,totals");
        assertThat(spent()).as("a comma-separated text's parts").isEqualTo(2);
        api.table(new String[] {"PL", "ELC"}, 3);
        assertThat(spent()).as("2 × 2 leagues × 3 days").isEqualTo(14);
    }

    // ---- start-up checks

    record League(String competition) {
    }

    static final class WrongSaver implements Saver<String, League> {
        public void save(String response, League args) { }
    }

    @StewardApi("scores-api")
    interface BadArgs {
        @SaveWith(WrongSaver.class)
        String fixtures(String league);
    }

    static final class Unmakeable implements Values {
        Unmakeable(String why) { }
        public Collection<?> values() { return List.of("PL"); }
    }

    @StewardApi("scores-api")
    interface Missing {
        @ForEach(Unmakeable.class)
        String fixtures(String league);
    }

    @Test
    void argumentsThatDontMatchStopTheStart() {
        assertThatThrownBy(() -> endpoints.register(BadArgs.class, league -> "[]"))
                .hasMessage("BadArgs.fixtures: @SaveWith League.competition names no parameter (it has: league)");
    }

    @Test
    void aClassThatCantBeHadStopsTheStartUnlessRegistered() {
        assertThatThrownBy(() -> endpoints.register(Missing.class, league -> "[]"))
                .hasMessage("Missing.fixtures: names Unmakeable, which isn't registered with endpoints.use(...) and has no no-argument constructor");
        Endpoints other = new Endpoints(steward, new Unmakeable("given"));
        Missing ok = other.register(Missing.class, league -> "[]");
        assertThat(other.calls(Missing::fixtures).calls()).hasSize(1);
        assertThat(ok).isNotNull();
    }
}
