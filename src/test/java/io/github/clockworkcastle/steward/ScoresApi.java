package io.github.clockworkcastle.steward;

import java.util.List;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.StaleAfter;
import io.github.clockworkcastle.steward.endpoint.Pages;
import io.github.clockworkcastle.steward.endpoint.SaveWith;
import io.github.clockworkcastle.steward.endpoint.StepByStep;
import io.github.clockworkcastle.steward.endpoint.With;

/** The docs' Football Scores API as an HTTP service interface, for the endpoints' tests. */
public interface ScoresApi {

    @GetExchange("/fixtures/{league}")
    @ForEach(param = "league", values = "@settings.leagues()")
    @StaleAfter("1h")                                    // the allowance's /fixtures/** rule (6h) overrides it
    @SaveWith("@store.save(#league, #response)")
    List<String> fixtures(@PathVariable String league);

    @GetExchange("/teams/{id}/squad")
    @ForEach(param = "id", values = "@settings.teamIds()", atMost = "@settings.clubs()", after = "fixtures")
    @StepByStep
    @StaleAfter("1d")
    @SaveWith("@store.save('squad ' + #id, #response)")
    List<String> squad(@PathVariable long id);

    @GetExchange("/results/{league}")
    @ForEach(param = "league", values = "@settings.leagues()")
    @Pages(param = "page", atMost = 5, until = "#response.size() < 2")
    @StaleAfter("PT24H")
    @SaveWith("@store.save('results ' + #league + ' ' + #page, #response)")
    List<String> results(@PathVariable String league, @RequestParam int page);

    @GetExchange("/odds/{event}")
    @With(param = "markets", value = "@settings.markets()")
    @Cost("#markets.size() * 2")
    List<String> odds(@PathVariable String event, @RequestParam List<String> markets);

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
}
