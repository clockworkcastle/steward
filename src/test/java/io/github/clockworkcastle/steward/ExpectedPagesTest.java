package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.ExpectedPages;
import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.LastPage;
import io.github.clockworkcastle.steward.endpoint.Pages;
import io.github.clockworkcastle.steward.endpoint.StewardApi;
import io.github.clockworkcastle.steward.endpoint.Values;

/** @Pages expect: the app says how many pages a call should take (a season saved: the newest page only). */
class ExpectedPagesTest {

    @StewardApi("scores-api")
    @Cost(1)
    interface Results {
        @ForEach(Leagues.class)
        @Pages(param = "page", atMost = 5, until = ShortPage.class, expect = SeasonSaved.class)
        List<String> results(String league, int page);
    }

    static final class Leagues implements Values {
        public Collection<?> values() { return List.of("PL", "ELC"); }
    }

    static final class ShortPage implements LastPage<List<String>, Void> {
        public boolean last(List<String> response, Void none) { return response.size() < 2; }
    }

    record League(String league) { }

    static final Set<String> SAVED = new HashSet<>();

    /** A season saved: only the newest page; not saved yet: not known (up to atMost). */
    static final class SeasonSaved implements ExpectedPages<League> {
        public OptionalLong pages(League l) { return SAVED.contains(l.league()) ? OptionalLong.of(1) : OptionalLong.empty(); }
    }

    final Steward steward = new Steward(List.of(Fixtures.QUIET_SCORES), new MemoryAllowanceStore());
    final Endpoints endpoints = new Endpoints(steward);

    {
        endpoints.register(Results.class, (league, page) -> List.of());
    }

    @Test
    void theAppsExpectationComesBeforeUpToAtMost() {
        SAVED.clear();
        SAVED.add("PL");
        List<Calls.Call> calls = endpoints.calls(Results::results).calls();
        assertThat(calls).extracting(Calls.Call::label).filteredOn(l -> l.contains("PL")).hasSize(1);
        assertThat(calls).extracting(Calls.Call::label).filteredOn(l -> l.contains("ELC")).hasSize(5);
        Calls.Answer a = endpoints.calls(Results::results).answer(steward);
        assertThat(a.amount()).isEqualTo(6);
        assertThat(a.cost()).as("ELC not known yet: still up to").isEqualTo("up to 6 calls");
        SAVED.add("ELC");
        Calls.Answer both = endpoints.calls(Results::results).answer(steward);
        assertThat(both.amount()).isEqualTo(2);
        assertThat(both.cost()).as("both expected: a count, not an up to").isEqualTo("2 calls");
    }
}
