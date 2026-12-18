package io.github.clockworkcastle.steward;

/** Work to pass to Steward: an action (once), a job (an action so many times) or an action's calls (Calls). */
public sealed interface Work permits Action, ActionInfo, Job, Calls {

    /** This work as a job: an action on its own is once. */
    Job job();
}
