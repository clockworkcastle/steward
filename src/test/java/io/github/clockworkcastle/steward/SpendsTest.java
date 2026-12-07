package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** @Spends guards any bean's method: checked before each call, counted after, as the HTTP guard does for requests. */
class SpendsTest {

    /** 3 calls a day, through a vendor SDK. */
    static final Allowance READS = new Allowance() {
        public String resource() { return "trains-api"; }
        public String label() { return "Trains API"; }
        public String unit() { return "calls"; }
        public long limit() { return 3; }
        public Period period() { return Period.DAY; }
    };

    /** A bean calling an API through its SDK: one guarded method, one not. */
    static class Departures {
        int queries;

        @Spends(resource = "trains-api")
        List<String> board(String station) {
            queries++;
            return List.of("10:04 to " + station);
        }

        @Spends(resource = "trains-api", cost = 2)
        List<String> fullDay(String station) {
            queries++;
            return List.of();
        }

        int queries() {                                         // (read through the proxy, as the app would)
            return queries;
        }

        List<String> free() {
            return List.of();
        }

        @Spends(resource = "trains-api", priority = Priority.OPTIONAL)
        List<String> prefetch() {
            return List.of();
        }

        @Spends(resource = "trains-api")
        List<String> broken() {
            throw new IllegalArgumentException("no such station");
        }
    }

    ApplicationContextRunner app = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
            .withBean(Allowance.class, () -> READS)
            .withBean(Departures.class, Departures::new);

    @Test
    void aGuardedMethodIsCheckedAndCounted() {
        app.run(context -> {
            Departures departures = context.getBean(Departures.class);
            Steward steward = context.getBean(Steward.class);

            assertThat(departures.board("Leeds")).containsExactly("10:04 to Leeds");
            departures.free();                                                         // not guarded: free
            assertThatThrownBy(departures::broken).isInstanceOf(IllegalArgumentException.class);   // threw: spends nothing
            assertThat(steward.balance("trains-api").spent()).isEqualTo(1);
            assertThatThrownBy(departures::prefetch).hasMessageContaining("for optional work");   // its own priority: optional

            departures.fullDay("York");                                                // costs 2: none left
            assertThatThrownBy(() -> departures.board("Leeds"))
                    .isInstanceOf(Steward.Refused.class)
                    .hasMessage("1 call needed, 0 remaining until it resets");
            assertThat(departures.queries()).isEqualTo(2);                               // refused before it ran
            assertThat(steward.refusals("trains-api")).isEqualTo(2);                     // the optional one too
        });
    }
}
