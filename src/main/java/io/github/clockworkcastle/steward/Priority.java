package io.github.clockworkcastle.steward;

/**
 * How much a call matters, which decides how far into the allowance it may go: running low, optional work stops
 * first, then normal work at the reserve; essential work may spend the reserve.
 */
public enum Priority {
    /** Always allowed while anything's left, the reserve included (e.g. what a decision depends on now). */
    ESSENTIAL,
    /** Allowed down to the reserve (the usual: what someone just asked for). */
    NORMAL,
    /** Allowed only while plenty is left (StewardAllowance.optionalFloor: 30% by default), e.g. refreshing a cache. */
    OPTIONAL
}
