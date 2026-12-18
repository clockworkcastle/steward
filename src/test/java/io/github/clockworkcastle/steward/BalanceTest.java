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

    static final StewardAllowance DB = new StewardAllowance() {
        public String resource() { return "trains-api"; }
        public String unit() { return "credits"; }
        public long limit() { return 50_000; }
        public Period period() { return Period.DAY; }
    };

    private static Steward steward(StewardAllowance... allowances) {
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
        assertThat(s.all()).extracting(Steward.Balance::resource).containsExactly("scores-api", "trains-api");
    }

    @Test
    void aCostLineSaysRemaining() {
        Steward s = steward(Fixtures.QUIET_SCORES);
        s.spent("scores-api", 462);                       // 538 remaining, 488 to spend above the reserve
        assertThat(s.estimate("scores-api", 12).text()).isEqualTo("12 calls · 488 remaining · fits 40 times");
    }

    @Test
    void itsOwnRemainingHeader() {
        StewardAllowance a = ConfiguredAllowance.from(new MockEnvironment()
                .withProperty("steward.allowances.scores-api.limit", "1000")
                .withProperty("steward.allowances.scores-api.period", "day")
                .withProperty("steward.allowances.scores-api.remaining-header", "x-calls-remaining")).getFirst();
        Steward s = steward(a);
        s.answered("scores-api", Map.of("x-calls-remaining", "412")::get, 1);
        assertThat(s.balance("scores-api").remaining()).isEqualTo(412);
    }
}
