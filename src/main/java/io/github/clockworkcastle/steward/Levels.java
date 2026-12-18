package io.github.clockworkcastle.steward;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The usage level and the runs-out-early forecast (0.6), worked out under Steward's lock from what it knows now. */
final class Levels {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.UK).withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.UK).withZone(ZoneOffset.UTC);

    private final Steward steward;

    Levels(Steward steward) {
        this.steward = steward;
    }

    /** How many runs costing {@code each} the period's allowance covers (inside Steward.as: the person's limit). */
    Level level(String resource, long each, Level.Bands bands) {
        StewardAllowance a = steward.allowance(resource);
        boolean person = Steward.user() != null && Shares.limited(a);
        long allowance = person ? a.perUser().limit() : steward.balance(resource).limit();
        StewardAllowance.Period period = person ? a.perUser().period() : a.period();
        if (each <= 0) {
            return new Level(Level.Kind.NONE, Long.MAX_VALUE, 0, "costs nothing", Long.MAX_VALUE);
        }
        long times = allowance / each;
        Level.Kind kind = times >= bands.lowAtLeast() ? Level.Kind.LOW : times >= bands.mediumAtLeast() ? Level.Kind.MEDIUM
                : Level.Kind.HIGH;
        return new Level(kind, times, each, "about " + times + (period == StewardAllowance.Period.DAY ? " a day" : " a month")
                + " at " + Units.of(each, a.unit()) + " each", Math.max(0, steward.available(resource, Priority.NORMAL)) / each);
    }

    /** When the period started, from its reset. */
    static Instant start(StewardAllowance.Period period, Instant resetsAt) {
        return period == StewardAllowance.Period.DAY ? resetsAt.minus(Duration.ofDays(1))
                : resetsAt.atZone(ZoneOffset.UTC).minusMonths(1).toInstant();
    }

    Forecast forecast(StewardAllowance a, AllowanceStore.Row r, Instant now) {
        long limit = Steward.limitOf(a, r), left = Steward.leftOf(a, r), used = Math.max(0, limit - left);
        Instant end = r.resetsAt(), start = start(a.period(), end);
        long total = Duration.between(start, end).toSeconds(), gone = Duration.between(start, now).toSeconds();
        if (gone * 10 < total || used == 0 || gone <= 0) {
            return new Forecast(null, used, limit);                // too early to tell, or nothing spent
        }
        double rate = used / (double) gone;
        Instant out = now.plusSeconds((long) (left / rate));
        return new Forecast(out.isBefore(end) ? out : null, Math.round(rate * total), limit);
    }

    /** The allowance's warnings, with "runs out early" added when it does. */
    List<Steward.Warning> withForecast(StewardAllowance a, AllowanceStore.Row r, Instant now, List<Steward.Warning> warnings) {
        Forecast f = forecast(a, r, now);
        if (f.runsOutAt() == null) {
            return warnings;
        }
        Duration before = Duration.between(f.runsOutAt(), r.resetsAt());
        String when = a.period() == StewardAllowance.Period.DAY
                ? TIME.format(f.runsOutAt()) + ", " + plural(before.toHours(), "hour")
                : DAY.format(f.runsOutAt()) + ", " + plural(before.toDays(), "day");
        List<Steward.Warning> out = new ArrayList<>(warnings);
        out.add(new Steward.Warning("At this rate it runs out around " + when + " before it resets.", false));
        return out;
    }

    private static String plural(long n, String unit) {
        return n + " " + unit + (n == 1 ? "" : "s");
    }
}
