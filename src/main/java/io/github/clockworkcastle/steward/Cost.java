package io.github.clockworkcastle.steward;

/**
 * What an action costs: a base plus so much per unit (a city, a match, a page...), e.g. 1 per city, or 2 plus 1 per
 * market. The app says how many units; Steward does the sum.
 */
public record Cost(long base, long perUnit) {

    /** A fixed cost, e.g. 3 calls whatever the units. */
    public static Cost fixed(long base) {
        return new Cost(base, 0);
    }

    /** So much per unit, e.g. 1 per city. */
    public static Cost each(long perUnit) {
        return new Cost(0, perUnit);
    }

    /** And a base on top, e.g. each(1).plus(2): 2 plus 1 per unit. */
    public Cost plus(long more) {
        return new Cost(base + more, perUnit);
    }

    /** What it costs for so many units. */
    public long total(long units) {
        return base + perUnit * units;
    }
}
