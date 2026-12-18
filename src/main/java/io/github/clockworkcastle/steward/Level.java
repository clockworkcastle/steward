package io.github.clockworkcastle.steward;

/**
 * How heavy a piece of work is on an allowance: how many runs of it a period's allowance covers, against the app's own
 * bands. Data only: the words and colours ("High Usage", red) are the app's. From an estimate's level(bands).
 *
 * @param howMany how many runs a period's allowance covers (Long.MAX_VALUE: it costs nothing)
 * @param each  what one run costs
 * @param text  e.g. "about 21 a month at 23 credits each"
 * @param left  how many more runs fit in what's left now, the reserve kept (Long.MAX_VALUE: it costs nothing)
 */
public record Level(Kind kind, long howMany, long each, String text, long left) {

    /** Without what's left now (0). */
    public Level(Kind kind, long howMany, long each, String text) {
        this(kind, howMany, each, text, 0);
    }

    /**
     * What a level is worked out from: one run's cost, the period's allowance (the person's, inside Steward.as), its
     * unit, and what can be spent now with the reserve kept. Carried by an Estimate, so it can give its level for the
     * app's bands.
     */
    public record Basis(long each, long allowance, StewardAllowance.Period period, String unit, long available) {
    }

    /** The level of a run with this basis against these bands. */
    public static Level of(Basis b, Bands bands) {
        if (b.each() <= 0) {
            return new Level(Kind.NONE, Long.MAX_VALUE, 0, "costs nothing", Long.MAX_VALUE);
        }
        long times = b.allowance() / b.each();
        Kind kind = times >= bands.lowAtLeast() ? Kind.LOW : times >= bands.mediumAtLeast() ? Kind.MEDIUM : Kind.HIGH;
        return new Level(kind, times, b.each(), "about " + times + (b.period() == StewardAllowance.Period.DAY ? " a day" : " a month")
                + " at " + Units.of(b.each(), b.unit()) + " each", Math.max(0, b.available()) / b.each());
    }

    /** None: it costs nothing; low: plenty of runs; medium; high: few. */
    public enum Kind { NONE, LOW, MEDIUM, HIGH }

    /**
     * The app's lines, in runs per period: {@code lowAtLeast} or more is LOW, {@code mediumAtLeast} or more MEDIUM,
     * fewer HIGH. E.g. {@code Bands.of(60, 25)} for followed matches on a monthly allowance.
     */
    public record Bands(long lowAtLeast, long mediumAtLeast) {

        public Bands {
            if (mediumAtLeast < 0 || lowAtLeast < mediumAtLeast) {
                throw new IllegalArgumentException("Bands: low at least " + lowAtLeast + " must be at least medium's " + mediumAtLeast);
            }
        }

        public static Bands of(long lowAtLeast, long mediumAtLeast) {
            return new Bands(lowAtLeast, mediumAtLeast);
        }
    }
}
