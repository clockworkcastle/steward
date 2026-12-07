package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** @Spends guards any bean's method: checked before each call, counted after, as the HTTP guard does for requests. */
class SpendsTest {

    /** 3 reads a day. */
    static final Allowance READS = new Allowance() {
        public String resource() { return "football-db"; }
        public String label() { return "Hosted database"; }
        public String unit() { return "reads"; }
        public long limit() { return 3; }
        public Period period() { return Period.DAY; }
    };

    /** A repository-like bean: one guarded method, one not. */
    static class Departures {
        int queries;

        @Spends(resource = "football-db")
        List<String> board(String station) {
            queries++;
            return List.of("10:04 to " + station);
        }

        @Spends(resource = "football-db", cost = 2)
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

        @Spends(resource = "football-db", priority = Priority.OPTIONAL)
        List<String> prefetch() {
            return List.of();
        }

        @Spends(resource = "football-db")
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
            assertThat(steward.balance("football-db").spent()).isEqualTo(1);
            assertThatThrownBy(departures::prefetch).hasMessageContaining("for optional work");   // its own priority: optional

            departures.fullDay("York");                                                // costs 2: none left
            assertThatThrownBy(() -> departures.board("Leeds"))
                    .isInstanceOf(Steward.Refused.class)
                    .hasMessage("1 read needed, 0 remaining until it resets");
            assertThat(departures.queries()).isEqualTo(2);                               // refused before it ran
            assertThat(steward.refusals("football-db")).isEqualTo(2);                     // the optional one too
        });
    }
}
