package io.github.clockworkcastle.steward;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.Describe;
import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.StaleAfter;
import io.github.clockworkcastle.steward.endpoint.StaleOn;
import io.github.clockworkcastle.steward.endpoint.StewardApi;

/** The made-up football API of the typed-actions tests, its actions, and an app class that counts each call. */
@StewardApi("scores-api")
interface OnActionsApi {

    @ForEach(Leagues.class)
    @StaleOn(GameFinished.class)
    @Describe(what = "results", why = "scores for form and the model", group = "league")
    String results(String league);

    @StaleOn(GameFinished.class)
    String squad(long team);

    @StaleOn(NewSeason.class)
    String teams(String league);

    @StaleAfter("6h")
    @StaleOn(GameFinished.class)
    String table(String league);

    @StaleOn(value = LiveRefresh.class, now = true)
    String stats(long game);

    @StaleOn(value = GameFinished.class, now = true)
    String scorers(String league);

    /** A game ended: free, the app publishes it. */
    record GameFinished(String league, long game, List<Long> team) implements StewardAction {
    }

    /** A new season: free, no fields (every call). */
    record NewSeason() implements StewardAction {
    }

    /** A live refresh: 2 calls, run by the app. */
    @StewardApi("scores-api")
    @Cost(2)
    record LiveRefresh(long game, String league) implements StewardAction {
    }

    /** The leagues @ForEach lists. */
    final class Leagues implements io.github.clockworkcastle.steward.endpoint.Values {
        public java.util.Collection<?> values() { return List.of("PL", "ELC"); }
    }

    /** The app's class: answers and counts every call. */
    final class Sdk implements OnActionsApi {
        final List<String> calls = new ArrayList<>();
        public String results(String league) { calls.add("results " + league); return "[]"; }
        public String squad(long team) { calls.add("squad " + team); return "[]"; }
        public String teams(String league) { calls.add("teams " + league); return "[]"; }
        public String table(String league) { calls.add("table " + league); return "[]"; }
        public String stats(long game) { calls.add("stats " + game); return "{}"; }
        public String scorers(String league) { calls.add("scorers " + league); return "[]"; }
    }

    static Object[] rules() {
        return new Object[] {new Leagues()};
    }
}
