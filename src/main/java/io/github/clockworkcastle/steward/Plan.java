package io.github.clockworkcastle.steward;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;

/**
 * The work an app is about to do, job by job, read before it runs: what it costs and how many more times it fits
 * and the choices to put to the person, in one {@link Estimate}.
 * <pre>
 * steward.plan()
 *        .add(FIXTURES.times(5))
 *        .add(LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
 *        .afterTheReset(BACKFILL.times(40))
 *        .estimate().text();   // "125 calls · fits · 777 to spare · 40 after the reset"
 * </pre>
 * All-or-nothing actions count at their most, step-by-step ones at their likely cost (learnt once there are runs);
 * optional actions must also fit what optional work may spend; jobs after the reset count against the next period.
 * Every job must be on the same allowance. Made by steward.plan(). Reading it spends nothing.
 */
public final class Plan {

    /**
     * What a plan adds up to, and its line, number first: "249 calls · fits · 653 to spare", or for one job "about 81
     * calls · 707 remaining · fits 8 times".
     *
     * @param available what can be spent now at the plan's priority (the same as remaining())
     * @param howMany   how many times the plan fits in that (0: it doesn't; Long.MAX_VALUE: it costs nothing)
     */
    record Total(long cost, long available, boolean fits, long afterTheReset, long optional, long howMany, String text) {

        /** What can be spent now at the plan's priority, as Balance says remaining. */
        public long remaining() {
            return available;
        }
    }

    /** One action in the plan, as added: run it with these units and settings (after the reset, if so). */
    public record Item(ActionInfo action, long units, String settings, boolean afterTheReset) {
    }

    private final Steward steward;
    private final Estimates estimates;
    /** What was added: for a list of calls, its due and total counts, read when it was added. */
    private record Entry(ActionInfo action, long due, long all, String settings, boolean afterTheReset, List<Calls.Entry> calls) {
    }

    private final List<Entry> entries = new ArrayList<>();
    private final List<EndpointCalls> endpointWork = new ArrayList<>();       // what run() makes: endpoints' or calls defined by hand
    private String other;                                                 // a piece of work run() can't make (null: none)
    private String resource;
    private boolean all;

    Plan(Steward steward, Estimates estimates) {
        this.steward = steward;
        this.estimates = estimates;
    }

    /** Work to do now: a job, an action (once), or an action's calls (the due ones, or all after all()). */
    public Plan add(Work work) {
        return put(work, false);
    }

    /** An action class: its own cost (if it has one) and the calls it sets off straight away (@Stale(on, now)). */
    public Plan add(StewardAction action) {
        TypedActions.work(steward, action).forEach(this::add);
        return this;
    }

    /** Work to do after the reset: it counts against the next period. */
    public Plan afterTheReset(Work work) {
        return put(work, true);
    }

    /** The API this plan is for (null: nothing added yet). */
    String api() {
        return resource;
    }

    /** Counts every listed call, due or not: what the work costs from fresh. Jobs count the same either way. */
    public Plan all() {
        all = true;
        return this;
    }

    private Plan put(Work work, boolean afterTheReset) {
        if (work instanceof EndpointCalls fw && !afterTheReset) {
            endpointWork.add(fw);
        } else if (other == null) {
            other = work instanceof Calls c ? c.action().name() : work.job().action().name();
        }
        if (work instanceof Calls c) {
            List<Calls.Entry> calls = c.calls();             // read once: an estimate and a confirmation count the same
            if (calls.stream().anyMatch(x -> x.cost() != null)) {
                // calls with their own costs (12 competitions at 2 credits): counted in the API's units, so the offer
                // prices each call at its own cost rather than the action's per unit
                ActionInfo a = c.action();
                long each = a.estimatedCost().total(1);
                ToLongFunction<Calls.Entry> cost = x -> x.cost() != null ? x.cost() : each;
                return entry(new ActionInfo(a.resource(), a.name(), Cost.each(1), a.mode(), a.priority(), a.upTo(), a.held()),
                        calls.stream().filter(Calls.Entry::due).mapToLong(cost).sum(), calls.stream().mapToLong(cost).sum(),
                        "", afterTheReset, List.copyOf(calls));
            }
            return entry(c.action(), calls.stream().filter(Calls.Entry::due).count(), calls.size(), "", afterTheReset,
                    List.copyOf(calls));
        }
        Job j = work.job();
        return entry(j.action(), j.count(), j.count(), j.key(), afterTheReset, null);
    }

    private Plan entry(ActionInfo action, long due, long all, String settings, boolean afterTheReset, List<Calls.Entry> calls) {
        if (resource == null) {
            resource = action.resource();
            steward.recheckIfOld(resource);
        }
        if (!action.resource().equals(resource)) {
            throw new IllegalArgumentException(action.name() + " is on " + action.resource() + ", not " + resource);
        }
        entries.add(new Entry(action, due, all, settings, afterTheReset, calls));
        return this;
    }

    /** The endpoint calls due now, as handles, for an app that makes them itself: {@code for (EndpointCall c : plan.due()) c.fetchIfDue();}. */
    public List<EndpointCall> due() {
        return endpointWork.stream().flatMap(ec -> ec.due().stream()).toList();
    }

    /**
     * Makes the plan's due endpoint calls (StewardEndpoints), each saved by its @SaveWith and logged: checked first as
     * estimate() is; all or none, unless every endpoint is @StepByStep, which stops where the allowance can't take the
     * next call and says so. A call whose @ForEach waits on another (after) is listed once that one has run.
     * Gives how many calls it made, what they spent, and why it stopped (null: it didn't).
     */
    public Steward.Ran<Integer> run() {
        if (other != null) {
            throw new IllegalStateException("run() makes endpoint calls only; " + other + " isn't one (run it with steward.run)");
        }
        Total t = sum();
        boolean cut = !endpointWork.isEmpty() && endpointWork.stream().allMatch(EndpointCalls::stepByStep);
        if (!t.fits() && !cut) {
            return new Steward.Ran<>(0, 0, "Not run: " + t.text());
        }
        List<EndpointCalls> ordered = new ArrayList<>(endpointWork.stream().filter(ec -> !waits(ec)).toList());
        ordered.addAll(endpointWork.stream().filter(this::waits).toList());
        long before = steward.balance(resource()).spent();
        int made = 0;
        String stopped = null;
        work:
        for (EndpointCalls ec : ordered) {
            for (Object[] args : ec.dueArgs()) {
                try {
                    ec.fetch(args);
                    made++;
                } catch (Steward.Refused low) {
                    stopped = "Stopped: " + low.getMessage();
                    break work;
                }
            }
        }
        return new Steward.Ran<>(made, Math.max(0, steward.balance(resource()).spent() - before), stopped);
    }

    /** Whether an endpoint's calls wait on another endpoint in this plan (its @ForEach after). */
    private boolean waits(EndpointCalls ec) {
        return endpointWork.stream().anyMatch(ec::waitsFor);
    }

    /** The plan's work, in the order added, each with the count it's read at (due, or all after all()). */
    public List<Item> items() {
        return entries.stream().map(e -> new Item(e.action(), all ? e.all() : e.due(), e.settings(), e.afterTheReset())).toList();
    }

    /**
     * Whether the plan is affordable now, what it costs (against what's remaining less the reserve, and the next period
     * for work after the reset), how many more times it fits, its line, and whether to ask the person and their choices.
     * A plan of one job reads as that job: "6 calls · 902 remaining", "up to 75 calls · …", "about 81 calls · 707
     * remaining · fits 8 times", "1000 calls needed, 902 remaining until it resets". Spends nothing; holds nothing.
     */
    public Estimate estimate() {
        Item one = one();
        String resource = resource();
        synchronized (steward) {
            Total t = sum();
            Offer o = one != null ? Offer.of(steward, one.action(), one.units(), one.settings()) : Offer.of(steward, this, resource);
            long likely = 0, most = 0;
            boolean upTo = false;
            for (Item i : items()) {
                if (!i.afterTheReset()) {
                    likely += steward.likely(i.action(), i.units(), i.settings());
                    most += steward.most(i.action(), i.units(), i.settings());
                    upTo |= i.action().upTo() || i.action().mode() == ActionInfo.Mode.STEP_BY_STEP;
                }
            }
            List<Estimate.Choice> choices = o.choices().stream().map(c -> new Estimate.Choice(c.kind(), c.units(), c.cost(),
                    c.fits(), c.text(), c.items().stream().map(i -> new Estimate.Part(i.action().name(), i.units())).toList())).toList();
            return new Estimate(t.fits(), t.cost(), upTo, likely, most, t.available(), t.howMany(), t.text(), o.ask(), o.why(),
                    choices, t.fits() && estimates.useItOrLoseIt(resource), t.afterTheReset(), t.optional(),
                    steward.balance(resource), steward.levelBasis(resource, one != null ? likely : t.cost()));
        }
    }

    /** What estimate() reads its numbers from: the plan of one job as that job, else every piece added up. */
    Total sum() {
        Item one = one();
        if (one == null) {
            return total();
        }
        synchronized (steward) {
            Estimates.Fit e = estimates.estimate(one.action(), one.units(), one.settings());
            long howMany = e.fits() ? estimates.howMany(one.action(), one.units(), one.settings()) : 0;
            String text = e.text() + (!e.fits() || howMany == Long.MAX_VALUE ? "" : howMany == 1 ? " · fits once" : " · fits " + howMany + " times");
            return new Total(e.cost(), e.remaining(), e.fits(), 0, one.action().priority() == Priority.OPTIONAL ? e.cost() : 0,
                    howMany, text);
        }
    }

    /**
     * The plan piece by piece, in the order added: for a list of calls, every call, the due ones numbered and the others
     * with why not (all of them after all()); for a job or an action, its count and cost, with no calls (none is known in
     * advance). Work after the reset ends its cost line with " after the reset". Makes no calls and holds nothing.
     */
    public List<Calls.Breakdown> breakdown() {
        resource();
        List<Calls.Breakdown> out = new ArrayList<>();
        for (Entry e : entries) {
            Calls.Breakdown a;
            if (e.calls() != null) {
                List<Calls.Entry> calls = !all ? e.calls() : e.calls().stream()
                        .map(c -> new Calls.Entry(c.label(), c.why(), c.group(), true, null, c.cost())).toList();
                a = Calls.of(e.action(), () -> calls).breakdown(steward);
            } else {
                ActionInfo x = e.action();
                long n = all ? e.all() : e.due();
                a = new Calls.Breakdown(x.resource(), x.name(), x.priority(), steward.balance(x.resource()).unit(), (int) n, (int) n,
                        estimates.amount(x, n, e.settings()), x.estimatedCost().total(n), List.of());
            }
            out.add(e.afterTheReset() ? new Calls.Breakdown(a.api(), a.action(), a.priority(), a.unit(), a.due(), a.total(),
                    a.cost() + " after the reset", a.amount(), a.calls()) : a);
        }
        return out;
    }

    /** Every piece added up: the plan as a whole (what estimate() reads for more than one piece; Offer's too). */
    Total total() {
        String resource = resource();
        Steward.Balance n = steward.balance(resource);
        long now = 0, later = 0, optional = 0;
        for (Item i : items()) {
            long cost = steward.planned(i.action(), i.units(), i.settings());
            if (i.afterTheReset()) {
                later += cost;
            } else {
                now += cost;
                optional += i.action().priority() == Priority.OPTIONAL ? cost : 0;
            }
        }
        long can = steward.available(resource, Priority.NORMAL);
        long nextPeriod = Math.max(0, n.limit() - n.reserve());
        long canOptional = steward.available(resource, Priority.OPTIONAL);
        boolean optionalFits = optional <= canOptional;
        boolean fits = now <= can && later <= nextPeriod && optionalFits;
        String text = Units.of(now, n.unit()) + " · " + (now <= can ? "fits · " + (can - now) + " to spare" : (now - can) + " short");
        if (!optionalFits) {
            text += " · " + optional + " of it optional, " + canOptional + " remaining for optional work";
        }
        if (later > 0) {
            text += " · " + later + " after the reset" + (later <= nextPeriod ? "" : ", more than a period gives");
        }
        return new Total(now, can, fits, later, optional, fits ? times(can, now, optional, canOptional) : 0, text);
    }

    /** How many times a plan costing this fits (its optional part also within what optional work may spend). */
    private static long times(long can, long cost, long optional, long canOptional) {
        if (cost <= 0) {
            return Long.MAX_VALUE;
        }
        long times = can / cost;
        return optional > 0 ? Math.min(times, canOptional / optional) : times;
    }

    /** The plan's one job, if it has only one and it's for now (it then reads as that job). */
    private Item one() {
        List<Item> items = items();
        return items.size() == 1 && !items.get(0).afterTheReset() ? items.get(0) : null;
    }

    private String resource() {
        if (resource == null) {
            throw new IllegalStateException("The plan has no jobs: add one before reading it");
        }
        return resource;
    }
}
