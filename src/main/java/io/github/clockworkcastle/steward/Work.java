package io.github.clockworkcastle.steward;

/** Work to pass to Steward: an action (once) or a job (an action so many times). */
public sealed interface Work permits Action, Job {

    /** This work as a job: an action on its own is once. */
    Job job();
}
