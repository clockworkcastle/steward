package io.github.clockworkcastle.steward;

import java.time.Duration;

/**
 * Something the app does or notices, as a class of its own: usually a record whose fields say what it's about.
 * <pre>
 * public record GameFinished(String league, long game, List&lt;Long&gt; team) implements StewardAction {}   // costs nothing
 *
 * &#64;Spends("goal-api") &#64;Cost(2)
 * public record LiveRefresh(long game, String league) implements StewardAction {}                    // spends calls
 * </pre>
 * One that spends calls says which allowance ({@code @Spends}) and what it costs ({@code @Cost}, else learnt);
 * Steward prices, confirms and runs it ({@code steward.run(action, work)}). One that costs nothing is published
 * ({@code steward.publish(action)}, or as a Spring event). Either way, once it has happened, endpoints marked
 * {@code @Stale(on)} it go stale, matched by field name. Its name is the class's in kebab case ("live-refresh").
 */
public non-sealed interface StewardAction extends Work {

    /**
     * What one run costs: its {@code @Cost} (else 1) times the items of each {@code @CostEach} field. Override it for a
     * cost its fields work out ({@code games * (commentary ? 3 : 2)}).
     */
    default long cost() {
        return TypedActions.cost(this);
    }

    /** This many runs (up to that many with {@code @AtMost}): {@code steward.run(new Squads().times(40), work)}. */
    default Job times(long units) {
        return times(units, "");
    }

    /** The same, its learnt cost kept apart for these settings ("every 2 min, commentary, 1 game"). */
    default Job times(long units, String settings) {
        return new Job(TypedActions.action(getClass(), cost()), units, settings == null ? "" : settings);
    }

    /**
     * This action repeated at this frequency, waiting for how long it goes on:
     * {@code new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2))} is 60 runs.
     */
    default ActionInfo.Every every(Duration frequency) {
        return TypedActions.action(getClass(), cost()).every(frequency);
    }

    /** Once: an action on its own is work a plan takes. */
    @Override
    default Job job() {
        return times(1);
    }
}
