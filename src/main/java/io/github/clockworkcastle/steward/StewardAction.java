package io.github.clockworkcastle.steward;

/**
 * Something the app does or notices, as a class of its own: usually a record whose fields say what it's about.
 * <pre>
 * public record GameFinished(String league, long game, List&lt;Long&gt; team) implements StewardAction {}   // costs nothing
 *
 * &#64;StewardApi("goal-api") &#64;Cost("2")
 * public record LiveRefresh(long game, String league) implements StewardAction {}                    // spends calls
 * </pre>
 * One that spends calls says which allowance ({@code @StewardApi}) and what it costs ({@code @Cost}, else learnt);
 * Steward prices, confirms and runs it ({@code steward.run(action, work)}). One that costs nothing is published
 * ({@code steward.publish(action)}, or as a Spring event). Either way, once it has happened, endpoints marked
 * {@code @StaleOn} it go stale, matched by field name. Its name is the class's in kebab case ("live-refresh").
 */
public interface StewardAction {
}
