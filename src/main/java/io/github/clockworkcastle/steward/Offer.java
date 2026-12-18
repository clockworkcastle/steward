package io.github.clockworkcastle.steward;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Before work that costs: whether to ask the person first, why, and their choices, each with its cost and whether it
 * fits. Made by a plan's confirmation(). Drawing the question is the app's job; an offer
 * holds nothing, so the chosen work is checked again when it runs.
 * <pre>
 * Offer offer = steward.plan().add(LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2))).confirmation();
 * offer.ask();       // true
 * offer.why();       // "about 132 calls is 15% of the 902 left"
 * offer.choices();   // "about 132 calls · 902 left", "Not now: starts again at 00:00 UTC"
 * </pre>
 * It asks when the work doesn't fit at its priority, when it would cross a priority's line (spend the reserve, or take
 * what's left below where optional work stops), or when it costs more than the allowance's askAbove() share of what's
 * left. Otherwise ask() is false and the one choice is all of it.
 */
public record Offer(boolean ask, String why, List<Choice> choices) {

    /** All of it; what fits (an "up to" or step-by-step action); only the important parts (a plan); not now. */
    public enum Kind {
        ALL, WHAT_FITS, IMPORTANT_ONLY, NOT_NOW
    }

    /**
     * One choice: how many units (an action's) or which items (a plan's) to run, what that costs, whether it fits now,
     * and its line, number first.
     */
    public record Choice(Kind kind, long units, long cost, boolean fits, String text, List<Plan.Item> items) {
    }

    public Offer {
        choices = List.copyOf(choices);
    }

    /** The choice of this kind, or null if it isn't offered. */
    public Choice choice(Kind kind) {
        return choices.stream().filter(c -> c.kind() == kind).findFirst().orElse(null);
    }

    static Offer of(Steward steward, ActionInfo action, long units, String settings) {
        String resource = action.resource();
        steward.recheckIfOld(resource);
        synchronized (steward) {
            Steward.Balance n = steward.balance(resource);
            Steward.Estimate all = steward.estimates.estimate(action, units, settings);
            String amount = prefix(all.text()) + Units.of(all.cost(), n.unit());
            List<Choice> choices = new ArrayList<>();
            if (all.fits()) {
                choices.add(new Choice(Kind.ALL, units, all.cost(), true, all.text(), List.of()));
            } else if (action.upTo() || action.mode() == ActionInfo.Mode.STEP_BY_STEP) {
                long fit = mostThatFit(steward, action, units, settings, all.remaining());
                if (fit > 0) {
                    long cost = steward.planned(action, fit, settings);
                    choices.add(new Choice(Kind.WHAT_FITS, fit, cost, true,
                            fit + " of the " + units + " · " + Units.of(cost, n.unit()), List.of()));
                }
            }
            choices.add(notNow(n, steward.allowance(resource).period()));
            String why = why(steward, n, action.priority(), all.fits(), all.cost(), all.remaining(), amount, resource);
            return new Offer(why != null, why, why != null ? choices : choices.subList(0, 1));
        }
    }

    static Offer of(Steward steward, Plan plan, String resource) {
        steward.recheckIfOld(resource);
        synchronized (steward) {
            Steward.Balance n = steward.balance(resource);
            Plan.Total total = plan.total();
            List<Choice> choices = new ArrayList<>();
            if (total.fits()) {
                choices.add(new Choice(Kind.ALL, 0, total.cost(), true, total.text(), plan.items()));
            } else if (total.optional() > 0 && total.cost() - total.optional() <= total.available()) {
                long cost = total.cost() - total.optional();
                List<Plan.Item> important = plan.items().stream().filter(i -> i.action().priority() != Priority.OPTIONAL).toList();
                choices.add(new Choice(Kind.IMPORTANT_ONLY, 0, cost, true,
                        "Only the important parts: " + Units.of(cost, n.unit()), important));
            }
            if (!total.fits()) {
                Choice fit = whatFits(steward, plan, n, resource);
                long important = choices.isEmpty() ? 0 : choices.get(0).cost();
                if (fit != null && fit.cost() > important) {   // more than Important Only gives
                    choices.add(fit);
                }
            }
            choices.add(notNow(n, steward.allowance(resource).period()));
            String why = total.fits()
                    ? why(steward, n, Priority.NORMAL, true, total.cost(), total.available(), Units.of(total.cost(), n.unit()), resource)
                    : total.text();
            return new Offer(why != null, why, why != null ? choices : choices.subList(0, 1));
        }
    }

    /** Why to ask, or null not to: it doesn't fit, it crosses a priority's line, or it's a big share of what's left. */
    private static String why(Steward steward, Steward.Balance n, Priority priority, boolean fits, long cost, long can,
                              String amount, String resource) {
        if (!fits) {
            return amount + " needed, " + can + " remaining" + (priority == Priority.OPTIONAL ? " for optional work" : "");
        }
        if (priority == Priority.ESSENTIAL && cost > n.remaining() - n.reserve()) {
            return amount + " would use some of the " + n.reserve() + " kept spare";
        }
        long optionalCan = steward.available(resource, Priority.OPTIONAL);
        if (priority != Priority.OPTIONAL && optionalCan > 0 && cost > optionalCan) {
            long line = n.remaining() - optionalCan;
            return amount + " would leave " + (n.remaining() - cost) + ", below the " + line + " optional work stops at";
        }
        if (cost > steward.allowance(resource).askAbove() * can) {
            return amount + " is " + Math.round(cost * 100.0 / can) + "% of the " + can + " remaining";
        }
        return null;
    }

    /** The most units whose cost fits in what's left (0 if none): costs only grow with units. */
    private static long mostThatFit(Steward steward, ActionInfo action, long units, String settings, long can) {
        long low = 0, high = units - 1;
        while (low < high) {
            long mid = (low + high + 1) / 2;
            if (steward.planned(action, mid, settings) <= can) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    /**
     * As much of a plan as fits now: its parts in order (optional ones last), each whole while it fits, and one that
     * can be cut down ("up to" or step-by-step) to as many units as still fit; an all-or-nothing part that doesn't
     * fit is left out and the next tried. Optional parts only spend down to where optional work stops; parts after
     * the reset aren't in it. Null if nothing fits.
     */
    private static Choice whatFits(Steward steward, Plan plan, Steward.Balance n, String resource) {
        long can = steward.available(resource, Priority.NORMAL);
        long canOptional = steward.available(resource, Priority.OPTIONAL);
        List<Plan.Item> now = plan.items().stream().filter(i -> !i.afterTheReset()).toList();
        List<Plan.Item> ordered = new ArrayList<>(now.stream().filter(i -> i.action().priority() != Priority.OPTIONAL).toList());
        ordered.addAll(now.stream().filter(i -> i.action().priority() == Priority.OPTIONAL).toList());
        List<Plan.Item> taken = new ArrayList<>();
        List<String> cut = new ArrayList<>();
        long spent = 0;
        for (Plan.Item i : ordered) {
            long budget = (i.action().priority() == Priority.OPTIONAL ? Math.min(can, canOptional) : can) - spent;
            if (budget <= 0) {
                continue;
            }
            long whole = steward.planned(i.action(), i.units(), i.settings());
            if (whole <= budget) {
                taken.add(i);
                spent += whole;
            } else if (i.action().upTo() || i.action().mode() == ActionInfo.Mode.STEP_BY_STEP) {
                long units = mostThatFit(steward, i.action(), i.units(), i.settings(), budget);
                if (units > 0) {
                    taken.add(new Plan.Item(i.action(), units, i.settings(), false));
                    spent += steward.planned(i.action(), units, i.settings());
                    cut.add(i.action().name() + " " + units + " of the " + i.units());
                }
            }
        }
        if (taken.isEmpty()) {
            return null;
        }
        return new Choice(Kind.WHAT_FITS, 0, spent, true,
                Units.of(spent, n.unit()) + (cut.isEmpty() ? "" : " · " + String.join(", ", cut)), taken);
    }

    /** Not now, with when the limit starts again: "00:00 UTC" for a day's, "1 Jan 00:00 UTC" for a month's. */
    private static Choice notNow(Steward.Balance n, StewardAllowance.Period period) {
        Instant reset = n.resetsAt();
        String when = reset == null ? null
                : DateTimeFormatter.ofPattern(period == StewardAllowance.Period.DAY ? "HH:mm" : "d MMM HH:mm").withZone(ZoneOffset.UTC).format(reset) + " UTC";
        return new Choice(Kind.NOT_NOW, 0, 0, true, when == null ? "Not now" : "Not now: starts again at " + when, List.of());
    }

    /** "about " or "up to " from an estimate's line, or nothing. */
    private static String prefix(String text) {
        return text.startsWith("about ") ? "about " : text.startsWith("up to ") ? "up to " : "";
    }
}
