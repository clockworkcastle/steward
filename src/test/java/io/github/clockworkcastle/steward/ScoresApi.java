package io.github.clockworkcastle.steward;

import java.util.Collection;
import java.util.List;
import java.util.OptionalLong;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

import io.github.clockworkcastle.steward.endpoint.Stale;
import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.CostEach;
import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.LastPage;
import io.github.clockworkcastle.steward.endpoint.Pages;
import io.github.clockworkcastle.steward.endpoint.SaveWith;
import io.github.clockworkcastle.steward.endpoint.Saver;
import io.github.clockworkcastle.steward.endpoint.StepByStep;
import io.github.clockworkcastle.steward.endpoint.Value;
import io.github.clockworkcastle.steward.endpoint.Values;
import io.github.clockworkcastle.steward.endpoint.With;

/** The docs' Football Scores API as an HTTP service interface, for the endpoints' tests. */
public interface ScoresApi {

    @GetExchange("/fixtures/{league}")
    @ForEach(Leagues.class)
    @Stale(after = "1h")                                    // the allowance's /fixtures/** rule (6h) overrides it
    @SaveWith(SaveFixtures.class)
    List<String> fixtures(@PathVariable String league);

    @GetExchange("/teams/{id}/squad")
    @ForEach(value = TeamIds.class, after = "fixtures")
    @StepByStep
    @Stale(after = "1d")
    @SaveWith(SaveSquad.class)
    List<String> squad(@PathVariable long id);

    @GetExchange("/results/{league}")
    @ForEach(Leagues.class)
    @Pages(param = "page", atMost = 5, until = ShortPage.class)
    @Stale(after = "PT24H")
    @SaveWith(SaveResults.class)
    List<String> results(@PathVariable String league, @RequestParam int page);

    @GetExchange("/odds/{event}")
    @With(param = "markets", value = Markets.class)
    @Cost(2)                                             // 2 credits a market
    List<String> odds(@PathVariable String event, @RequestParam @CostEach List<String> markets);

    /** The app's settings: which leagues are ticked, and the teams in what's saved. */
    class Settings {
        public List<String> leagues = List.of("PL", "ELC", "FAC");
        private final Store store;

        public Settings(Store store) {
            this.store = store;
        }

        public List<String> leagues() {
            return leagues;
        }

        public List<Long> teamIds() {                    // known once a league's fixtures are saved
            return store.saved.containsKey("PL") ? List.of(1L, 2L) : List.of();
        }

        public int clubs() {
            return 4;
        }

        public List<String> markets() {
            return List.of("h2h", "totals");
        }
    }

    /** Where the app keeps what it fetched: here a map; a table or a cache in an app. */
    class Store {
        public final java.util.Map<String, List<String>> saved = new java.util.LinkedHashMap<>();
        public boolean fail;

        public void save(String key, List<String> response) {
            if (fail) {
                throw new IllegalStateException("the table is locked");
            }
            saved.put(key, response);
        }
    }

    /** The ticked leagues: one call each. */
    class Leagues implements Values {
        private final Settings settings;
        public Leagues(Settings settings) { this.settings = settings; }
        public Collection<?> values() { return settings.leagues(); }
    }

    /** The teams in what's saved: up to every club until the fixtures are in. */
    class TeamIds implements Values {
        private final Settings settings;
        public TeamIds(Settings settings) { this.settings = settings; }
        public Collection<?> values() { return settings.teamIds(); }
        public OptionalLong atMost() { return OptionalLong.of(settings.clubs()); }
    }

    /** The ticked markets, the same for every odds call. */
    class Markets implements Value {
        private final Settings settings;
        public Markets(Settings settings) { this.settings = settings; }
        public Object value() { return settings.markets(); }
    }

    /** The arguments the savers take, filled by name. */
    record League(String league) { }
    record Squad(long id) { }
    record Page(String league, int page) { }

    class SaveFixtures implements Saver<List<String>, League> {
        private final Store store;
        public SaveFixtures(Store store) { this.store = store; }
        public void save(List<String> response, League a) { store.save(a.league(), response); }
    }

    class SaveSquad implements Saver<List<String>, Squad> {
        private final Store store;
        public SaveSquad(Store store) { this.store = store; }
        public void save(List<String> response, Squad a) { store.save("squad " + a.id(), response); }
    }

    class SaveResults implements Saver<List<String>, Page> {
        private final Store store;
        public SaveResults(Store store) { this.store = store; }
        public void save(List<String> response, Page a) { store.save("results " + a.league() + " " + a.page(), response); }
    }

    /** A page of fewer than 2 results is the last. */
    class ShortPage implements LastPage<List<String>, Void> {
        public boolean last(List<String> response, Void none) { return response.size() < 2; }
    }

    /** Every rule class, for plain Java: {@code new StewardEndpoints(steward, ScoresApi.rules(settings, store))}. */
    static Object[] rules(Settings settings, Store store) {
        return new Object[] {new Leagues(settings), new TeamIds(settings), new Markets(settings),
                new SaveFixtures(store), new SaveSquad(store), new SaveResults(store)};
    }
}
