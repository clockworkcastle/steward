package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;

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
                    Steward.Balance n = steward.balance("scores-api");
                    assertThat(n.label()).isEqualTo("Football Scores API");
                    assertThat(n.limit()).isEqualTo(1000);
                    assertThat(steward.available("scores-api", Priority.NORMAL)).isEqualTo(950);
                    steward.answered("scores-api", Map.of("X-RateLimit-Remaining", "700")::get, 1);   // read from X-RateLimit
                    assertThat(steward.balance("scores-api").remaining()).isEqualTo(700);
                });
    }

    @Test
    void everyOption() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("steward.allowances.odds-api.unit", "credits")
                .withProperty("steward.allowances.odds-api.limit", "500")
                .withProperty("steward.allowances.odds-api.period", "month")
                .withProperty("steward.allowances.odds-api.optional-floor", "0.2")
                .withProperty("steward.allowances.odds-api.remaining-header", "x-requests-remaining")
                .withProperty("steward.allowances.odds-api.used-header", "x-requests-used")
                .withProperty("steward.allowances.odds-api.cost-header", "x-requests-last")
                .withProperty("steward.allowances.odds-api.charges", "not-for-errors")
                .withProperty("steward.allowances.odds-api.pace", "10/minute")
                .withProperty("steward.allowances.odds-api.recheck-after", "5m")
                .withProperty("steward.allowances.odds-api.ask-above", "0");

        List<StewardAllowance> all = ConfiguredAllowance.from(env);

        assertThat(all).hasSize(1);
        StewardAllowance odds = all.getFirst();
        assertThat(odds.resource()).isEqualTo("odds-api");
        assertThat(odds.label()).isEqualTo("odds-api");
        assertThat(odds.unit()).isEqualTo("credits");
        assertThat(odds.period()).isEqualTo(StewardAllowance.Period.MONTH);
        assertThat(odds.reserve()).isZero();
        assertThat(odds.optionalFloor()).isEqualTo(0.2);
        assertThat(odds.headers()).isEqualTo(Headers.remaining("x-requests-remaining").withUsed("x-requests-used").withCost("x-requests-last"));
        assertThat(odds.charges()).isEqualTo(Charges.NOT_FOR_ERRORS);
        assertThat(odds.pace()).isEqualTo(Pace.perMinute(10));
        assertThat(odds.recheckAfter()).isEqualTo(Duration.ofMinutes(5));
        assertThat(odds.askAbove()).isZero();                                   // ask the person every time
    }

    @Test
    void declaredTwiceStopsTheStart() {
        app.withPropertyValues("steward.allowances.scores-api.limit=1000", "steward.allowances.scores-api.period=day")
                .withBean(StewardAllowance.class, () -> Fixtures.SCORES)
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

    // yaml-parity: every option a bean has

    @Test
    void itsOwnResetHeader() {
        app.withPropertyValues("steward.allowances.scores-api.limit=1000", "steward.allowances.scores-api.period=day",
                        "steward.allowances.scores-api.remaining-header=x-calls-left",
                        "steward.allowances.scores-api.reset-header=x-calls-reset",
                        "steward.allowances.scores-api.reset-format=epoch-seconds")
                .run(context -> {
                    Steward steward = context.getBean(Steward.class);
                    // a reset far ahead: one already past (it was 8 December 2026) starts a new period, and the 412 is forgotten
                    steward.answered("scores-api", Map.of("x-calls-left", "412", "x-calls-reset", "4102444800")::get, 1);
                    Steward.Balance n = steward.balance("scores-api");
                    assertThat(n.remaining()).isEqualTo(412);
                    assertThat(n.resetsAt()).isEqualTo(Instant.parse("2100-01-01T00:00:00Z"));
                });
    }

    @Test
    void aResetHeaderReplacesANamedSetsOwn() {
        StewardAllowance a = one(env().withProperty("steward.allowances.scores-api.headers", "x-ratelimit")
                .withProperty("steward.allowances.scores-api.reset-header", "x-calls-reset")
                .withProperty("steward.allowances.scores-api.reset-format", "iso-8601"));
        assertThat(a.headers()).isEqualTo(Headers.X_RATELIMIT.withReset("x-calls-reset", Headers.Reset.ISO_8601));
    }

    @Test
    void aWrongResetFormatStopsTheStart() {
        app.withPropertyValues("steward.allowances.scores-api.limit=1000", "steward.allowances.scores-api.period=day",
                        "steward.allowances.scores-api.remaining-header=x-calls-left",
                        "steward.allowances.scores-api.reset-header=x-calls-reset",
                        "steward.allowances.scores-api.reset-format=unix")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause().hasMessage("steward.allowances.scores-api.reset-format "
                            + "is epoch-seconds, seconds-from-now or iso-8601, not unix");
                });
    }

    @Test
    void howLongACallWaitsForThePace() {
        StewardAllowance a = one(env().withProperty("steward.allowances.scores-api.pace", "10/minute")
                .withProperty("steward.allowances.scores-api.pace-wait", "5s"));
        assertThat(a.pace()).isEqualTo(Pace.perMinute(10).waitingAtMost(Duration.ofSeconds(5)));
    }

    @Test
    void aPaceWaitNeedsAPace() {
        assertThatThrownBy(() -> one(env().withProperty("steward.allowances.scores-api.pace-wait", "5s")))
                .hasMessage("steward.allowances.scores-api.pace-wait needs a pace");
    }

    @Test
    void aPooledAllowanceAsTheDocsShowIt() {                  // Pooled Allowances, In application.yaml
        StewardAllowance a = one(env().withProperty("steward.allowances.scores-api.mode", "pooled")
                .withProperty("steward.allowances.scores-api.per-user-limit", "50")
                .withProperty("steward.allowances.scores-api.per-user-period", "day"));
        assertThat(a.mode()).isEqualTo(StewardAllowance.Mode.POOLED);
        assertThat(a.perUser()).isEqualTo(new StewardAllowance.PerUser(50, StewardAllowance.Period.DAY));
    }

    @Test
    void whichResponsesCostAsTheDocsShowIt() {                // Which Responses Cost, In application.yaml
        assertThat(one(env().withProperty("steward.allowances.scores-api.charges", "not-for-empty")).charges())
                .isEqualTo(Charges.NOT_FOR_EMPTY);
    }

    @Test
    void itsOwnUsedUpRule() {
        StewardAllowance a = one(env().withProperty("steward.allowances.scores-api.used-up-status", "401")
                .withProperty("steward.allowances.scores-api.used-up-retry-after", "0s"));
        assertThat(a.usedUp(401, null)).isTrue();
        assertThat(a.usedUp(429, 3600L)).isFalse();
    }

    @Test
    void withoutAUsedUpRuleTheDefault() {
        StewardAllowance a = one(env());
        assertThat(a.usedUp(429, 3600L)).isTrue();                   // over a minute: used up
        assertThat(a.usedUp(429, 30L)).isFalse();                    // a speed limit's
        assertThat(a.usedUp(401, null)).isFalse();
    }

    @Test
    void aUsageEndpoint() throws Exception {
        AtomicInteger asked = new AtomicInteger();
        HttpServer api = usageEndpoint(asked, 200);
        try {
            app.withPropertyValues("steward.allowances.scores-api.limit=1000", "steward.allowances.scores-api.period=day",
                            "steward.allowances.scores-api.headers=x-ratelimit",
                            "steward.allowances.scores-api.usage-url=http://127.0.0.1:" + api.getAddress().getPort() + "/usage")
                    .run(context -> {
                        Steward steward = context.getBean(Steward.class);
                        steward.catchUp("scores-api");
                        assertThat(steward.balance("scores-api").remaining()).isEqualTo(587);   // the check itself isn't counted
                        assertThat(steward.balance("scores-api").limit()).isEqualTo(1000);
                        assertThat(asked).hasValue(1);
                    });
        } finally {
            api.stop(0);
        }
    }

    @Test
    void aUsageEndpointsCost() throws Exception {
        HttpServer api = usageEndpoint(new AtomicInteger(), 200);
        try {
            app.withPropertyValues("steward.allowances.scores-api.limit=1000", "steward.allowances.scores-api.period=day",
                            "steward.allowances.scores-api.headers=x-ratelimit", "steward.allowances.scores-api.usage-cost=1",
                            "steward.allowances.scores-api.usage-url=http://127.0.0.1:" + api.getAddress().getPort() + "/usage")
                    .run(context -> {
                        Steward steward = context.getBean(Steward.class);
                        steward.catchUp("scores-api");
                        assertThat(steward.balance("scores-api").remaining()).isEqualTo(586);   // 1 counted for the check
                    });
        } finally {
            api.stop(0);
        }
    }

    @Test
    void aFailingUsageEndpointSaysSo() throws Exception {
        HttpServer api = usageEndpoint(new AtomicInteger(), 500);
        try {
            StewardAllowance a = one(env().withProperty("steward.allowances.scores-api.headers", "x-ratelimit")
                    .withProperty("steward.allowances.scores-api.usage-url", "http://127.0.0.1:" + api.getAddress().getPort() + "/usage"));
            assertThatThrownBy(a::usage).hasMessage("scores-api's usage check answered 500");
            app.withPropertyValues("steward.allowances.scores-api.limit=1000", "steward.allowances.scores-api.period=day",
                            "steward.allowances.scores-api.headers=x-ratelimit",
                            "steward.allowances.scores-api.usage-url=http://127.0.0.1:" + api.getAddress().getPort() + "/usage")
                    .run(context -> {
                        Steward steward = context.getBean(Steward.class);
                        steward.catchUp("scores-api");                       // never thrown: warned
                        assertThat(steward.balance("scores-api").warnings()).extracting(Steward.Warning::text)
                                .anyMatch(t -> t.startsWith("Couldn't read the API's count"));
                    });
        } finally {
            api.stop(0);
        }
    }

    @Test
    void aUsageEndpointNeedsHeaders() {
        assertThatThrownBy(() -> one(env().withProperty("steward.allowances.scores-api.usage-url", "https://api.football-scores.example/usage")))
                .hasMessage("steward.allowances.scores-api.usage-url is read with the allowance's headers: set headers (or remaining-header) too");
    }

    /** The one allowance these properties declare. */
    private static StewardAllowance one(MockEnvironment env) {
        List<StewardAllowance> all = ConfiguredAllowance.from(env);
        assertThat(all).hasSize(1);
        return all.getFirst();
    }

    private static MockEnvironment env() {
        return new MockEnvironment()
                .withProperty("steward.allowances.scores-api.limit", "1000")
                .withProperty("steward.allowances.scores-api.period", "day");
    }

    /** A stand-in usage endpoint on this machine: 587 of 1,000 left. Never a real API. */
    private static HttpServer usageEndpoint(AtomicInteger asked, int status) throws Exception {
        HttpServer api = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        api.createContext("/usage", exchange -> {
            asked.incrementAndGet();
            exchange.getResponseHeaders().add("X-RateLimit-Remaining", "587");
            exchange.getResponseHeaders().add("X-RateLimit-Limit", "1000");
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        api.start();
        return api;
    }
}
