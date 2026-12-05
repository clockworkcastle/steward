package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;

/** Allowances in the app's configuration (steward.allowances), no class needed. */
class ConfiguredAllowancesTest {

    final ApplicationContextRunner app = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
            .withPropertyValues("steward.store=memory", "steward.catch-up-on-start=false");

    @Test
    void anAllowanceInConfiguration() {
        app.withPropertyValues("steward.allowances.scores-api.label=Football Scores API",
                        "steward.allowances.scores-api.limit=1000", "steward.allowances.scores-api.period=day",
                        "steward.allowances.scores-api.reserve=50", "steward.allowances.scores-api.headers=x-ratelimit")
                .run(context -> {
                    Steward steward = context.getBean(Steward.class);
                    Steward.Now n = steward.now("scores-api");
                    assertThat(n.label()).isEqualTo("Football Scores API");
                    assertThat(n.limit()).isEqualTo(1000);
                    assertThat(steward.available("scores-api", Priority.NORMAL)).isEqualTo(950);
                    steward.answered("scores-api", Map.of("X-RateLimit-Remaining", "700")::get, 1);   // read from X-RateLimit
                    assertThat(steward.now("scores-api").left()).isEqualTo(700);
                });
    }

    @Test
    void everyOption() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("steward.allowances.odds-api.unit", "credits")
                .withProperty("steward.allowances.odds-api.limit", "500")
                .withProperty("steward.allowances.odds-api.period", "month")
                .withProperty("steward.allowances.odds-api.optional-floor", "0.2")
                .withProperty("steward.allowances.odds-api.left-header", "x-requests-remaining")
                .withProperty("steward.allowances.odds-api.used-header", "x-requests-used")
                .withProperty("steward.allowances.odds-api.cost-header", "x-requests-last")
                .withProperty("steward.allowances.odds-api.charges", "not-for-errors")
                .withProperty("steward.allowances.odds-api.pace", "10/minute")
                .withProperty("steward.allowances.odds-api.recheck-after", "5m")
                .withProperty("steward.allowances.odds-api.ask-above", "0");

        List<Allowance> all = ConfiguredAllowance.from(env);

        assertThat(all).hasSize(1);
        Allowance odds = all.getFirst();
        assertThat(odds.resource()).isEqualTo("odds-api");
        assertThat(odds.label()).isEqualTo("odds-api");
        assertThat(odds.unit()).isEqualTo("credits");
        assertThat(odds.period()).isEqualTo(Allowance.Period.MONTH);
        assertThat(odds.reserve()).isZero();
        assertThat(odds.optionalFloor()).isEqualTo(0.2);
        assertThat(odds.headers()).isEqualTo(Headers.left("x-requests-remaining").withUsed("x-requests-used").withCost("x-requests-last"));
        assertThat(odds.charges()).isEqualTo(Charges.NOT_FOR_ERRORS);
        assertThat(odds.pace()).isEqualTo(Pace.perMinute(10));
        assertThat(odds.recheckAfter()).isEqualTo(Duration.ofMinutes(5));
        assertThat(odds.askAbove()).isZero();                                   // ask the person every time
    }

    @Test
    void declaredTwiceStopsTheStart() {
        app.withPropertyValues("steward.allowances.scores-api.limit=1000", "steward.allowances.scores-api.period=day")
                .withBean(Allowance.class, () -> Fixtures.SCORES)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("scores-api");
                });
    }

    @Test
    void aLimitAndAPeriodAreNeeded() {
        app.withPropertyValues("steward.allowances.scores-api.reserve=50")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause()
                            .hasMessage("steward.allowances.scores-api needs a limit and a period (day or month)");
                });
    }
}
