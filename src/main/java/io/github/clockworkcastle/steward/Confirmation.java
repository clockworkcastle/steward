package io.github.clockworkcastle.steward;

import java.util.List;

/**
 * A plan's confirmation as plain values, for a page or a web answer: whether to ask the person first, why, the choices
 * (all, what fits, only the important parts, not now) with their cost and line, and the API's balance now. From
 * {@link StewardActions}; asking spends and holds nothing.
 */
public record Confirmation(boolean ask, String why, List<Choice> choices, Steward.Balance usage) {

    /** One choice: ALL, WHAT_FITS, IMPORTANT_ONLY or NOT_NOW, its units (one action's), cost, whether it fits, its line and its parts. */
    public record Choice(String kind, long units, long cost, boolean fits, String text, List<Part> parts) {
    }

    /** A part of a plan: a declared action's name and how many units. */
    public record Part(String action, long units) {
    }

    /**
     * A part of a plan as asked for: an action and either its units, or its own calls list priced call by call
     * ({@code calls} "due": the calls due now, the default when no units are given; "all": every call, as from fresh).
     */
    public record Ask(String action, Long units, String calls) {
    }

    /** Steward's offer and the API's balance, as values. */
    static Confirmation of(Offer offer, Steward.Balance usage) {
        List<Choice> choices = offer.choices().stream().map(c -> new Choice(c.kind().name(), c.units(), c.cost(), c.fits(),
                c.text(), c.items().stream().map(i -> new Part(i.action().name(), i.units())).toList())).toList();
        return new Confirmation(offer.ask(), offer.why(), choices, usage);
    }
}
