package io.github.clockworkcastle.steward.endpoint;

/** The value {@link With} gives a parameter for every call, read each time. */
@FunctionalInterface
public interface Value {
    Object value();
}
