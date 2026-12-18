package io.github.clockworkcastle.steward;

import java.util.List;
import java.util.Map;

/**
 * What actions really cost, learnt from their finished runs under the same settings: the average of the last 10 once
 * there are 3 (likely), and the highest (most); else the declared cost. A learnt cost far from the declared one is
 * noted as a possible warning. Steward's, used under its lock.
 */
final class Learnt {

    private static final int RUNS_KEPT = 10, RUNS_NEEDED = 3;

    private final AllowanceStore saved;

    Learnt(AllowanceStore saved) {
        this.saved = saved;
    }

    /** The settings as stored ("" for none). */
    static String key(String settings) {
        return settings == null ? "" : settings;
    }

    long likely(ActionInfo action, long units, String settings) {
        List<Long> runs = runs(action, settings);
        return runs.size() >= RUNS_NEEDED ? average(runs) : action.estimatedCost().total(units);
    }

    long most(ActionInfo action, long units, String settings) {
        List<Long> runs = runs(action, settings);
        return runs.size() >= RUNS_NEEDED ? runs.stream().mapToLong(Long::longValue).max().orElse(0) : action.estimatedCost().total(units);
    }

    /** Whether a step-by-step action's cost is learnt here (3 runs or more under these settings). */
    boolean learnt(ActionInfo action, String settings) {
        return action.mode() == ActionInfo.Mode.STEP_BY_STEP && runs(action, settings).size() >= RUNS_NEEDED;
    }

    /** Notes (as a possible warning) a learnt cost more than a third away from the declared one, or forgets the note. */
    void compareWithDeclared(ActionInfo action, long units, String settings, String unit, Map<String, String> notes) {
        List<Long> runs = runs(action, settings);
        String note = action.name() + "\n" + key(settings);
        long declared = action.estimatedCost().total(units);
        if (runs.size() < RUNS_NEEDED || declared <= 0) {
            return;
        }
        long learnt = average(runs);
        if (Math.abs(learnt - declared) * 3 > declared) {
            String under = key(settings).isEmpty() ? "" : " under \"" + settings + "\"";
            notes.put(note, "Possibly \"" + action.name() + "\" costs about " + learnt + " " + unit + under + ", not "
                    + declared + " as estimated.");
        } else {
            notes.remove(note);
        }
    }

    private List<Long> runs(ActionInfo action, String settings) {
        return saved.recentRuns(action.resource(), action.name(), key(settings), RUNS_KEPT);
    }

    private static long average(List<Long> runs) {
        return Math.round(runs.stream().mapToLong(Long::longValue).average().orElse(0));
    }
}
