package io.github.clockworkcastle.steward;

/**
 * How heavy a piece of work is on an allowance: how many runs of it a period's allowance covers, against the app's own
 * bands. Data only: the words and colours ("High Usage", red) are the app's. From Steward.level.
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

    /** @deprecated use howMany() (until 1.0) */
    @Deprecated public long times() { return howMany; }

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
