package io.github.clockworkcastle.steward;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;


/**
 * Keeps the app within each outside API's allowance (D22): refuses a call before it would overspend, records what
 * each call spent, takes the API's own count when it gives one (it wins over ours), and starts again each period.
 * Kept in the database, so it survives restarts; a failed or empty answer (nothing said) never wipes it.
 * <p>Made by StewardAutoConfiguration from the app's Allowance beans; needs only the JDK and Spring's JdbcClient.
 */
public class Steward {

    /** An allowance now: what a period gives, what's spent and left, what's kept spare, and when it starts again. */
    public record Now(String api, String label, String unit, long limit, long spent, long left, long reserve,
                      Instant resetsAt, Instant checkedAt) {

        /** What ordinary calls may still spend: left less the reserve (never below 0). */
        public long available() {
            return Math.max(0, left - reserve);
        }
    }

    /** An answer's usage: what it spent, what's left, when it starts again. */
    public record Usage(long spent, long left, Instant resetsAt) {
    }

    /** Whether a planned action fits, and its cost line, e.g. "12 calls · 488 left". */
    public record Estimate(boolean fits, long cost, long left, String text) {
    }

    private final Map<String, Allowance> allowances = new LinkedHashMap<>();
    private final AllowanceRepository saved;
    private final Clock clock;

    /** These allowances, kept here (the app's Allowance beans, through StewardAutoConfiguration). */
    public Steward(List<Allowance> allowances, AllowanceRepository saved) {
        this(allowances, saved, Clock.systemUTC());
    }

    /** At this clock's time (tests). */
    public Steward(List<Allowance> allowances, AllowanceRepository saved, Clock clock) {
        allowances.forEach(a -> this.allowances.put(a.api(), a));
        this.saved = saved;
        this.clock = clock;
    }

    /** Every declared allowance now, in declared order. */
    public synchronized List<Now> all() {
        return allowances.keySet().stream().map(this::now).toList();
    }

    /** One allowance now (a new period starts it again). IllegalArgumentException for one not declared. */
    public synchronized Now now(String api) {
        Allowance a = allowance(api);
        AllowanceRepository.Row r = current(a);
        long limit = r.limit() != null ? r.limit() : a.limit();
        long left = r.left() != null ? r.left() : Math.max(0, limit - r.spent());
        return new Now(api, a.label(), a.unit(), limit, r.spent(), left, a.reserve(), r.resetsAt(), r.checkedAt());
    }

    /** Refuses (IllegalStateException: a 503 saying why) an action the allowance can't take now. */
    public synchronized void check(String api, long cost) {
        Now n = now(api);
        if (cost > n.available()) {
            throw new IllegalStateException(cost + " " + n.unit() + " needed, " + n.available() + " left"
                    + (n.reserve() > 0 ? " (" + n.reserve() + " kept spare)" : "") + " until it resets");
        }
    }

    /** Runs a call only if the allowance can take it, then records what it spent. A call that throws spends nothing. */
    public <T> T spend(String api, long cost, Supplier<T> call) {
        check(api, cost);
        T answer = call.get();
        spent(api, cost);
        return answer;
    }

    /** Records what a call spent (for calls whose cost is known only once they've answered). */
    public synchronized void spent(String api, long cost) {
        Allowance a = allowance(api);
        AllowanceRepository.Row r = current(a);
        saved.write(api, new AllowanceRepository.Row(r.limit(), r.left() == null ? null : Math.max(0, r.left() - cost),
                r.resetsAt(), r.checkedAt(), r.spent() + cost));
    }

    /**
     * What the API itself said in an answer (null: it didn't say that): its count wins over ours. An answer that
     * says nothing changes nothing.
     */
    public synchronized void said(String api, Long left, Long limit, Instant resetsAt) {
        if (left == null && limit == null && resetsAt == null) {
            return;
        }
        Allowance a = allowance(api);
        AllowanceRepository.Row r = current(a);
        saved.write(api, new AllowanceRepository.Row(limit != null ? limit : r.limit(), left != null ? left : r.left(),
                resetsAt != null ? resetsAt : r.resetsAt(), clock.instant(), r.spent()));
    }

    /** An answer's usage: what it spent and the allowance now. */
    public Usage usage(String api, long spent) {
        Now n = now(api);
        return new Usage(spent, n.left(), n.resetsAt());
    }

    /** Whether an action costing this fits now, and its cost line (number first). */
    public Estimate estimate(String api, long cost) {
        Now n = now(api);
        boolean fits = cost <= n.available();
        String text = fits ? cost + " " + n.unit() + " · " + n.available() + " left"
                : cost + " " + n.unit() + " needed, " + n.available() + " left until it resets";
        return new Estimate(fits, cost, n.available(), text);
    }

    private Allowance allowance(String api) {
        Allowance a = allowances.get(api);
        if (a == null) {
            throw new IllegalArgumentException("No allowance declared for " + api);
        }
        return a;
    }

    /** The saved row, started again if its period is over (or a new one if there's none). */
    private AllowanceRepository.Row current(Allowance a) {
        Instant now = clock.instant();
        AllowanceRepository.Row r = saved.read(a.api()).orElse(null);
        if (r == null || r.resetsAt() == null || !now.isBefore(r.resetsAt())) {
            r = new AllowanceRepository.Row(r == null ? null : r.limit(), null, a.period().next(now),
                    r == null ? null : r.checkedAt(), 0);
            saved.write(a.api(), r);
        }
        return r;
    }
}
