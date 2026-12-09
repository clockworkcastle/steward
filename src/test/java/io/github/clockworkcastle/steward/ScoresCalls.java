package io.github.clockworkcastle.steward;

import java.util.List;

import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.CountFrom;
import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.Pages;
import io.github.clockworkcastle.steward.endpoint.SaveWith;
import io.github.clockworkcastle.steward.endpoint.StaleAfter;
import io.github.clockworkcastle.steward.endpoint.StewardEndpoints;

/** The docs' Football Scores API as an interface the app implements itself (an SDK's calls), for AnnotatedCallsTest. */
@StewardEndpoints("scores-api")
public interface ScoresCalls {

    @ForEach(param = "league", values = "@settings.leagues()")
    @StaleAfter("1h")                                  // a call: rule (6h) overrides it in one test
    @SaveWith("@store.save(#league, #response)")
    List<String> fixtures(String league);

    @ForEach(param = "league", values = "@settings.leagues()")
    @Pages(param = "page", atMost = 5, until = "#response.size() < 2")
    @SaveWith("@store.save('results ' + #league + ' ' + #page, #response)")
    List<String> results(String league, int page);

    @Cost("#markets.size() * #regions.size()")
    @StaleAfter("10m")
    List<String> odds(String event, List<String> markets, List<String> regions);

    @Cost("1")
    @CountFrom("#response.remaining()")
    Usage usage();

    record Usage(long remaining) { }

    /** The app's own class: calls the made-up SDK, and counts how often. */
    class Sdk implements ScoresCalls {
        int calls;
        long remaining = 587;

        public List<String> fixtures(String league) { calls++; return List.of(league + " game"); }
        public List<String> results(String league, int page) { calls++; return page == 1 ? List.of("1-0", "2-2") : List.of("0-3"); }
        public List<String> odds(String event, List<String> markets, List<String> regions) { calls++; return List.of(event); }
        public Usage usage() { calls++; Usage u = new Usage(remaining); remaining -= 3; return u; }
    }
}
