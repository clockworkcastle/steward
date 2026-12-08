package io.github.clockworkcastle.steward;

import java.util.List;

/**
 * Calls a plan can make itself (Plan.due, Plan.run): an endpoint's ({@link EndpointCalls}) or a call defined by hand's
 * ({@link HandCalls}). Each due call is listed now, so a call that waits on another sees what that one saved.
 */
interface FetchWork {

    /** The due calls now, by name and arguments: for an app that makes them itself. */
    List<Endpoints.Call> due();

    /** Each due call's argument, as {@link #fetch} takes it. */
    List<?> dueArgs();

    /** Makes one due call as a read would: pages looped, saved, noted. */
    void fetch(Object arg);

    /** Whether a plan may make some of these calls and stop, rather than all or none. */
    boolean stepByStep();

    /** Whether these calls' values come from another's, so that one runs first. */
    boolean waitsFor(FetchWork other);
}
