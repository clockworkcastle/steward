package io.github.clockworkcastle.steward;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * The fetch log's shared part, for endpoints and calls defined by hand: how old a call's saved data is, whether a read
 * may use it when only the reserve is left, the Refresh-button and offline scopes, and how an age reads. Core: no Spring.
 */
final class Fetches {

    /** Reads inside fetch whatever their age (StewardEndpoints.refetch). */
    static final ScopedValue<Boolean> REFETCH = ScopedValue.newInstance();
    /** Reads inside never fetch (StewardEndpoints.savedOnly). */
    static final ScopedValue<Boolean> SAVED_ONLY = ScopedValue.newInstance();

    private Fetches() {
    }

    /** How long ago a call was last fetched and saved (null: never). */
    static Duration age(Steward steward, String resource, String key) {
        Optional<AllowanceStore.FetchRow> row = steward.saved.readFetch(resource, key);
        Instant now = steward.clock.instant();
        return row.map(r -> Duration.between(r.fetchedAt(), now)).orElse(null);
    }

    /** Notes a call as fetched and saved now, in this many pages. */
    static void noted(Steward steward, String resource, String key, int pages) {
        steward.saved.writeFetch(resource, key, new AllowanceStore.FetchRow(steward.clock.instant(), pages));
    }

    /** Whether a read refused for the allowance may use what's saved: it's no older than the allowance's stale-if-low. */
    static boolean usableWhenLow(Steward steward, String resource, Duration age) {
        Duration staleIfLow = steward.allowance(resource).staleIfLow();
        return staleIfLow != null && age != null && age.compareTo(staleIfLow) <= 0;
    }

    /** "2 h ago", "just now". */
    static String words(Duration d) {
        long minutes = d.toMinutes();
        return minutes < 1 ? "just now" : (minutes < 60 ? minutes + " min" : minutes < 48 * 60 ? d.toHours() + " h" : d.toDays() + " days") + " ago";
    }
}
