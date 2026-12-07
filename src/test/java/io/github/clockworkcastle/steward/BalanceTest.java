package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** An allowance's balance, in "remaining"; the old names keep working until 1.0. */
class BalanceTest {

    static final Allowance DB = new Allowance() {
        public String resource() { return "football-db"; }
        public String unit() { return "reads"; }
        public long limit() { return 50_000; }
        public Period period() { return Period.DAY; }
    };

    private static Steward steward(Allowance... allowances) {
        return new Steward(List.of(allowances), new MemoryAllowanceStore(), Clock.fixed(Fixtures.TEN_AM, ZoneOffset.UTC));
    }

    @Test
    void aBalance() {
        Steward s = steward(Fixtures.QUIET_SCORES);
        s.spent("scores-api", 48);

        Steward.Balance b = s.balance("scores-api");

        assertThat(b.remaining()).isEqualTo(952);
        assertThat(b.spent()).isEqualTo(48);
        assertThat(b.available()).isEqualTo(902);         // remaining less the 50 kept spare
        assertThat(b.limit()).isEqualTo(1000);
    }

    @Test
    void everyBalanceInDeclaredOrder() {
        Steward s = steward(Fixtures.QUIET_SCORES, DB);
        assertThat(s.balances()).extracting(Steward.Balance::resource).containsExactly("scores-api", "football-db");
    }

    @Test
    void aCostLineSaysRemaining() {
        Steward s = steward(Fixtures.QUIET_SCORES);
        s.spent("scores-api", 462);                       // 538 remaining, 488 to spend above the reserve
        assertThat(s.estimate("scores-api", 12).text()).isEqualTo("12 calls · 488 remaining");
    }

    @Test
    void itsOwnRemainingHeader() {
        Allowance a = ConfiguredAllowance.from(new MockEnvironment()
                .withProperty("steward.allowances.scores-api.limit", "1000")
                .withProperty("steward.allowances.scores-api.period", "day")
                .withProperty("steward.allowances.scores-api.remaining-header", "x-calls-remaining")).getFirst();
        Steward s = steward(a);
        s.answered("scores-api", Map.of("x-calls-remaining", "412")::get, 1);
        assertThat(s.balance("scores-api").remaining()).isEqualTo(412);
    }

    @Test
    void bothHeaderNamesStopTheStart() {
        assertThatThrownBy(() -> ConfiguredAllowance.from(new MockEnvironment()
                .withProperty("steward.allowances.scores-api.limit", "1000")
                .withProperty("steward.allowances.scores-api.period", "day")
                .withProperty("steward.allowances.scores-api.remaining-header", "x-calls-remaining")
                .withProperty("steward.allowances.scores-api.left-header", "x-calls-left")))
                .hasMessageContaining("keep remaining-header");
    }

    @Test
    @SuppressWarnings("deprecation")
    void theOldNamesUntilOnePointOh() {
        Steward s = steward(Fixtures.QUIET_SCORES);
        s.spent("scores-api", 48);
        assertThat(s.now("scores-api").left()).isEqualTo(952);
        assertThat(s.all()).hasSize(1);
        assertThat(s.estimate("scores-api", 12).left()).isEqualTo(902);
        assertThat(Headers.left("x-calls-left")).isEqualTo(Headers.remaining("x-calls-left"));
        assertThat(new Allowance.Count(412L, 1000L, null).left()).isEqualTo(412);

        Allowance old = ConfiguredAllowance.from(new MockEnvironment()
                .withProperty("steward.allowances.scores-api.limit", "1000")
                .withProperty("steward.allowances.scores-api.period", "day")
                .withProperty("steward.allowances.scores-api.left-header", "x-calls-left")).getFirst();
        Steward t = steward(old);
        t.answered("scores-api", Map.of("x-calls-left", "412")::get, 1);
        assertThat(t.balance("scores-api").remaining()).isEqualTo(412);
    }
}
