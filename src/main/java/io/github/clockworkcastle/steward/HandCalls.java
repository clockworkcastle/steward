package io.github.clockworkcastle.steward;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * A call defined by hand's calls, as plan work ({@link HandCall#calls()}): one for each for-each value (or the items
 * given), each {@code times} times, the due ones counted; "up to" its most while the values aren't known yet, or its
 * pages aren't learnt, or it's step by step. A plan can also make them ({@code plan.run()}).
 */
public final class HandCalls<A, R> implements Calls, FetchWork {

    private final HandCall<A, R> call;
    private final Collection<? extends A> items;
    private final int times;

    HandCalls(HandCall<A, R> call, Collection<? extends A> items, int times) {
        this.call = call;
        this.items = items;
        this.times = times;
    }

    /** These items instead of its for-each values: {@code calls().forEach(List.of("PL"))}. */
    public HandCalls<A, R> forEach(Collection<? extends A> items) {
        return new HandCalls<>(call, items, times);
    }

    /** Each call this many times (a bet window's odds, 3 times before kick-off). */
    public HandCalls<A, R> times(int n) {
        if (n < 0) {
            throw new IllegalArgumentException(call.name + ": times can't be negative (" + n + ")");
        }
        return new HandCalls<>(call, items, n);
    }

    @Override
    public Action action() {
        List<A> all = args();
        A first = all.isEmpty() ? null : all.get(0);
        Action a = Action.of(call.resource, call.name, Cost.each(call.cost(first))).at(call.priority());
        boolean unknown = all.isEmpty() && call.upTo != null;
        boolean pagesGuessed = call.paged && all.stream().anyMatch(x -> !call.pagesLearnt(x));
        return unknown || pagesGuessed || call.stepByStep ? a.ranged() : a;
    }

    @Override
    public List<Call> calls() {
        List<A> all = args();
        List<Call> out = new ArrayList<>();
        if (all.isEmpty() && call.upTo != null) {
            long most = call.upTo.getAsLong();
            String why = call.after != null ? "list known after " + call.after.name : "list not known yet";
            for (long i = 1; i <= most; i++) {
                out.add(new Call(call.name + " (up to " + most + ", " + why + ")", null, null, true));
            }
            return out;
        }
        for (A a : all) {
            java.time.Duration age = Fetches.age(call.steward, call.resource, call.key(a));
            String why = call.why(a, age, null);
            long pages = call.pages(a);
            for (long p = 1; p <= pages; p++) {
                out.add(new Call(call.key(a) + (pages > 1 ? " page " + p : ""), null, null, why != null,
                        why != null ? null : "fetched " + Fetches.words(age)));
            }
        }
        return out;
    }

    @Override
    public List<Endpoints.Call> due() {
        return dueArgs().stream().map(a -> new Endpoints.Call(call.name, Collections.singletonMap("arg", (Object) a))).toList();
    }

    @Override
    public List<A> dueArgs() {
        return args().stream().filter(a -> call.due(a, Fetches.age(call.steward, call.resource, call.key(a)), null)).toList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public void fetch(Object arg) {
        call.fetchNow((A) arg);
    }

    @Override
    public boolean stepByStep() {
        return call.stepByStep;
    }

    @Override
    public boolean waitsFor(FetchWork other) {
        return call.after != null && other instanceof HandCalls<?, ?> o
                && o.call.resource.equals(call.after.resource) && o.call.name.equals(call.after.name);
    }

    /** Each call's argument: one per value (or item), each {@code times} times; none while the values aren't known. */
    private List<A> args() {
        Collection<? extends A> values = items != null ? items
                : call.values != null ? call.values.get() : Collections.singletonList(null);
        List<A> out = new ArrayList<>();
        for (A v : values == null ? List.<A>of() : values) {
            for (int t = 0; t < times; t++) {
                out.add(v);
            }
        }
        return out;
    }
}
