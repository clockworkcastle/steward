package io.github.clockworkcastle.steward;

/** A number and its unit, as a person writes them: "1 call", "2 calls", "1 credit", "50,000 credits" (no grouping). */
final class Units {

    private Units() {
    }

    /** n and the unit (declared plural, as StewardAllowance.unit() is): singular for exactly 1. */
    static String of(long n, String unit) {
        if (n == 1 && unit.endsWith("s") && unit.length() > 1) {
            return n + " " + unit.substring(0, unit.length() - 1);
        }
        return n + " " + unit;
    }
}
