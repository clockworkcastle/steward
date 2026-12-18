package io.github.clockworkcastle.steward;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Each person's spend on a pooled allowance with a per-user limit (Steward.as): kept through the store (steward_share)
 * and in memory, started again each of the limit's own periods. Called under Steward's lock.
 */
final class Shares {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM").withZone(ZoneOffset.UTC);

    private final AllowanceStore saved;
    private final Clock clock;
    private final Map<String, AllowanceStore.ShareRow> kept = new ConcurrentHashMap<>();

    Shares(AllowanceStore saved, Clock clock) {
        this.saved = saved;
        this.clock = clock;
    }

    /** Whether this allowance has a ceiling per person. */
    static boolean limited(StewardAllowance a) {
        return a.mode() == StewardAllowance.Mode.POOLED && a.perUser() != null;
    }

    /** This person's row this period (a new period starts it again). */
    AllowanceStore.ShareRow current(StewardAllowance a, String who) {
        String key = a.resource() + "\n" + who;
        AllowanceStore.ShareRow r = kept.get(key);
        if (r == null) {
            r = saved.readShare(a.resource(), who).orElse(null);
        }
        Instant now = clock.instant();
        if (r == null || r.resetsAt() == null || !now.isBefore(r.resetsAt())) {
            r = new AllowanceStore.ShareRow(0, a.perUser().period().next(now));
        }
        kept.put(key, r);
        return r;
    }

    /** What's left of this person's limit. */
    long left(StewardAllowance a, String who) {
        return Math.max(0, a.perUser().limit() - current(a, who).spent());
    }

    /** Adds what a call of theirs spent. */
    void add(StewardAllowance a, String who, long cost) {
        AllowanceStore.ShareRow r = current(a, who);
        AllowanceStore.ShareRow next = new AllowanceStore.ShareRow(r.spent() + cost, r.resetsAt());
        kept.put(a.resource() + "\n" + who, next);
        saved.writeShare(a.resource(), who, next);
    }

    /** Their share now, and what's available to them: the smaller of what's left of it and what the pool can give. */
    Steward.Share share(StewardAllowance a, String who, long poolAvailable) {
        if (!limited(a)) {
            throw new IllegalArgumentException(a.resource() + " has no per-user limit");
        }
        AllowanceStore.ShareRow r = current(a, who);
        long left = left(a, who);
        return new Steward.Share(who, a.perUser().limit(), r.spent(), left, r.resetsAt(), Math.min(left, poolAvailable));
    }

    /** Why a call of theirs is refused when it's their share that ran out: "Your share: 50 of 50 calls used today, resets 00:00 UTC". */
    String refusal(StewardAllowance a, String who) {
        AllowanceStore.ShareRow r = current(a, who);
        StewardAllowance.Period p = a.perUser().period();
        String when = p == StewardAllowance.Period.DAY ? "today, resets " + TIME.format(r.resetsAt()) + " UTC"
                : "this month, resets " + DAY.format(r.resetsAt());
        return "Your share: " + r.spent() + " of " + Units.of(a.perUser().limit(), a.unit()) + " used " + when;
    }
}
