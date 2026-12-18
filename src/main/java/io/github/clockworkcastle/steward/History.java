package io.github.clockworkcastle.steward;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Each period as it ended (0.6): what was spent, what was refused (asked for but not allowed) and when it first ran out;
 * and the warning when an allowance keeps running out, with how much a period would cover what was asked for.
 * Called under Steward's lock.
 */
final class History {

    static final int KEPT = 31;
    private static final int LOOK_BACK = 7, RAN_OUT_IN = 3;

    private final AllowanceStore saved;
    private final Map<String, long[]> refused = new ConcurrentHashMap<>();
    private final Map<String, Instant> ranOut = new ConcurrentHashMap<>();
    private final Map<String, List<Steward.Warning>> warning = new ConcurrentHashMap<>();   // until the next period

    History(AllowanceStore saved) {
        this.saved = saved;
    }

    /**
     * A call refused for want of calls (not a person's share): counted, and the first one's time kept. Optional work
     * isn't: it stops while calls are still left, so it says nothing about running out.
     */
    void refused(String resource, long cost, Priority priority, Instant now) {
        if (priority == Priority.OPTIONAL) {
            return;
        }
        refused.computeIfAbsent(resource, k -> new long[1])[0] += cost;
        ranOut.putIfAbsent(resource, now);
    }

    /** A period ended: records it, and starts counting again. */
    void closed(StewardAllowance a, AllowanceStore.Row old) {
        long used = Math.max(0, Steward.limitOf(a, old) - Steward.leftOf(a, old));
        long[] r = refused.remove(a.resource());
        saved.recordPeriod(a.resource(), new AllowanceStore.PeriodRow(Levels.start(a.period(), old.resetsAt()), used,
                r == null ? 0 : r[0], ranOut.remove(a.resource())));
        warning.remove(a.resource());
    }

    /** The allowance's warnings, with "keeps running out" added when it ran out in 3 or more of the last 7 periods. */
    List<Steward.Warning> withRunningOut(StewardAllowance a, List<Steward.Warning> warnings) {
        List<Steward.Warning> more = warning.computeIfAbsent(a.resource(), k -> runningOut(a));
        if (more.isEmpty()) {
            return warnings;
        }
        List<Steward.Warning> out = new ArrayList<>(warnings);
        out.addAll(more);
        return out;
    }

    private List<Steward.Warning> runningOut(StewardAllowance a) {
        List<AllowanceStore.PeriodRow> last = saved.recentPeriods(a.resource(), LOOK_BACK);
        List<AllowanceStore.PeriodRow> out = last.stream().filter(p -> p.ranOutAt() != null).toList();
        if (out.size() < RAN_OUT_IN) {
            return List.of();
        }
        long asked = Math.round(out.stream().mapToLong(p -> p.spent() + p.refused()).average().orElse(0));
        long step = asked < 1000 ? 10 : 100;
        long cover = (asked + step - 1) / step * step;
        boolean daily = a.period() == StewardAllowance.Period.DAY;
        List<Integer> marks = out.stream().map(p -> daily ? LocalTime.ofInstant(p.ranOutAt(), ZoneOffset.UTC).toSecondOfDay()
                : p.ranOutAt().atZone(ZoneOffset.UTC).getDayOfMonth()).sorted().toList();
        int middle = marks.get(marks.size() / 2);
        String around = daily ? LocalTime.ofSecondOfDay(middle).toString().substring(0, 5) : "the " + ordinal(middle);
        String per = daily ? "day" : "month";
        return List.of(new Steward.Warning("Ran out on " + out.size() + " of the last " + last.size() + " " + per + "s (around "
                + around + "): about " + String.format(Locale.UK, "%,d", cover) + " " + a.unit() + " a " + per
                + " would cover what was asked for.", false));
    }

    private static String ordinal(int d) {
        String s = d % 100 >= 11 && d % 100 <= 13 ? "th" : switch (d % 10) { case 1 -> "st"; case 2 -> "nd"; case 3 -> "rd"; default -> "th"; };
        return d + s;
    }
}
