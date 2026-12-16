package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.StewardApi;
import io.github.clockworkcastle.steward.endpoint.With;

/** Calls named by writing them (any number of parameters), and @ForEach items whose fields fill the parameters by name. */
class WrittenCallsTest {

    /** A game to price: its sport and event fill eventOdds' parameters of the same names. */
    record Game(String sport, String event) {
    }

    @StewardApi("scores-api")
    interface Odds {
        @ForEach(values = "@games.all()")
        @With(param = "markets", value = "'h2h,totals'")
        @With(param = "bookmaker", value = "'skybet'")
        @Cost("#markets.split(',').length")
        String eventOdds(String sport, String event, String markets, String bookmaker);
    }

    static final class Games {
        public List<Game> all() { return List.of(new Game("soccer_epl", "e1"), new Game("soccer_efl_champ", "e2")); }
    }

    final List<String> made = new ArrayList<>();
    Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore());
    Endpoints endpoints = new Endpoints(steward, Map.of("games", new Games()));
    Odds odds = endpoints.register(Odds.class, (sport, event, markets, bookmaker) -> {
        made.add(sport + " " + event + " " + markets + " " + bookmaker);
        return "{}";
    });

    @Test
    void anyNumberOfParametersByWritingTheCall() {
        EndpointCalls calls = endpoints.calls(Odds.class, o -> o.eventOdds(null, null, null, null));
        assertThat(calls.calls()).extracting(Calls.Call::label)
                .containsExactly("Odds.eventOdds(soccer_epl, e1, h2h,totals, skybet)", "Odds.eventOdds(soccer_efl_champ, e2, h2h,totals, skybet)");
        assertThat(steward.plan().add(calls).estimate().cost()).as("2 games, 2 markets each").isEqualTo(4);

        endpoints.read(Odds.class, o -> o.eventOdds("soccer_epl", "e1", null, null), () -> "saved");
        assertThat(made).containsExactly("soccer_epl e1 h2h,totals skybet");          // @With filled what was left out
    }

    @Test
    void aPlanMakesEachItemsCall() {
        steward.plan().add(endpoints.calls(Odds.class, o -> o.eventOdds(null, null, null, null))).run();
        assertThat(made).containsExactly("soccer_epl e1 h2h,totals skybet", "soccer_efl_champ e2 h2h,totals skybet");
    }

    @Test
    void writingNoCallIsRefused() {
        assertThatThrownBy(() -> endpoints.calls(Odds.class, o -> { })).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Write one call of Odds");
    }
}
