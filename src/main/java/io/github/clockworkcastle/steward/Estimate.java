package io.github.clockworkcastle.steward;

import java.util.List;
import java.util.Objects;

/**
 * Whether work is affordable now, and everything else a page needs before it runs: one answer, from
 * {@code steward.estimate(work)}, {@code steward.estimate(resource, cost)} or {@code plan.estimate()}. It spends nothing
 * and holds nothing, so the chosen work is checked again when it runs.
 * <pre>
 * Estimate e = steward.estimate(new Squads().times(12));
 * e.affordable();   // true: it fits now at its priority
 * e.text();         // "12 calls · 850 remaining · fits 70 times"
 * e.ask();          // whether to ask the person first; e.why(), e.choices() for the pop-up
 * e.level(Level.Bands.of(60, 25));   // Low / Medium / High / No Usage
 * </pre>
 *
 * The answer: {@code affordable}, {@code text} (number first), {@code howMany} more fit (0: none; Long.MAX_VALUE: it
 * costs nothing). The numbers: {@code cost} (all-or-nothing work at its most, step-by-step at its likely cost),
 * {@code upTo} (an "at most" count), {@code likely} and {@code most} (learnt from runs, else declared),
 * {@code remaining} (what can be spent now at its priority), {@code afterTheReset} and {@code optional} (a plan's work
 * after the reset, and its optional part). The pop-up: {@code ask}, {@code why} (null: no need to ask),
 * {@code choices}. The hints: {@code useItOrLoseIt} (lots unused and the reset near), {@code usage} (the allowance now),
 * {@code perRun} (what {@link #level} works from).
 */
public final class Estimate {

    private final boolean affordable;
    private final long cost;
    private final boolean upTo;
    private final long likely;
    private final long most;
    private final long remaining;
    private final long howMany;
    private final String text;
    private final boolean ask;
    private final String why;
    private final List<Choice> choices;
    private final boolean useItOrLoseIt;
    private final long afterTheReset;
    private final long optional;
    private final Steward.Balance usage;
    private final Level.Basis perRun;

    Estimate(boolean affordable, long cost, boolean upTo, long likely, long most, long remaining, long howMany, String text, boolean ask, String why, List<Choice> choices, boolean useItOrLoseIt, long afterTheReset, long optional, Steward.Balance usage, Level.Basis perRun) {
        this.affordable = affordable;
        this.cost = cost;
        this.upTo = upTo;
        this.likely = likely;
        this.most = most;
        this.remaining = remaining;
        this.howMany = howMany;
        this.text = text;
        this.ask = ask;
        this.why = why;
        this.choices = List.copyOf(choices);
        this.useItOrLoseIt = useItOrLoseIt;
        this.afterTheReset = afterTheReset;
        this.optional = optional;
        this.usage = usage;
        this.perRun = perRun;
    }

    public boolean affordable() {
        return affordable;
    }

    public long cost() {
        return cost;
    }

    public boolean upTo() {
        return upTo;
    }

    public long likely() {
        return likely;
    }

    public long most() {
        return most;
    }

    public long remaining() {
        return remaining;
    }

    public long howMany() {
        return howMany;
    }

    public String text() {
        return text;
    }

    public boolean ask() {
        return ask;
    }

    public String why() {
        return why;
    }

    public List<Choice> choices() {
        return choices;
    }

    public boolean useItOrLoseIt() {
        return useItOrLoseIt;
    }

    public long afterTheReset() {
        return afterTheReset;
    }

    public long optional() {
        return optional;
    }

    public Steward.Balance usage() {
        return usage;
    }

    public Level.Basis perRun() {
        return perRun;
    }

    /** All of it; what fits (an "at most" or step-by-step action); only the important parts (a plan); not now. */
    public enum Kind {
        ALL, WHAT_FITS, IMPORTANT_ONLY, NOT_NOW
    }

    /** One choice: how many units (an action's) or which parts (a plan's), what that costs, whether it's affordable, and its line. */
    public record Choice(Kind kind, long units, long cost, boolean affordable, String text, List<Part> parts) {

        public Choice {
            parts = List.copyOf(parts);
        }
    }

    /** One part of a plan's choice: an action by name and its units. */
    public record Part(String action, long units) {
    }


    /** The choice of this kind, or null if it isn't offered. */
    public Choice choice(Kind kind) {
        return choices.stream().filter(c -> c.kind() == kind).findFirst().orElse(null);
    }

    /** How heavy one run of this work is against the app's bands: Low, Medium, High, or None when it costs nothing. */
    public Level level(Level.Bands bands) {
        return Level.of(perRun, bands);
    }

    /** As JSON (Steward's web API): the same fields. */
    AnswersJson.Estimate json() {
        return new AnswersJson.Estimate(affordable, cost, upTo, likely, most, remaining, howMany, text, ask, why, choices,
                useItOrLoseIt, afterTheReset, optional, usage, perRun);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Estimate o && affordable == o.affordable && cost == o.cost && upTo == o.upTo && likely == o.likely && most == o.most && remaining == o.remaining && howMany == o.howMany && Objects.equals(text, o.text) && ask == o.ask && Objects.equals(why, o.why) && Objects.equals(choices, o.choices) && useItOrLoseIt == o.useItOrLoseIt && afterTheReset == o.afterTheReset && optional == o.optional && Objects.equals(usage, o.usage) && Objects.equals(perRun, o.perRun);
    }

    @Override
    public int hashCode() {
        return Objects.hash(affordable, cost, upTo, likely, most, remaining, howMany, text, ask, why, choices, useItOrLoseIt, afterTheReset, optional, usage, perRun);
    }

    @Override
    public String toString() {
        return "Estimate[affordable=" + affordable + ", cost=" + cost + ", upTo=" + upTo + ", likely=" + likely + ", most=" + most + ", remaining=" + remaining + ", howMany=" + howMany + ", text=" + text + ", ask=" + ask + ", why=" + why + ", choices=" + choices + ", useItOrLoseIt=" + useItOrLoseIt + ", afterTheReset=" + afterTheReset + ", optional=" + optional + ", usage=" + usage + ", perRun=" + perRun + "]";
    }
}
