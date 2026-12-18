package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** Jobs (an action so many times) and plans of them: estimate, how many more fit, confirmation; the old forms. */
class JobsTest {

    static final Instant TEN_AM = Instant.parse("2026-12-04T10:00:00Z");
    static final ActionInfo FIXTURES = ActionInfo.of("scores-api", "fixtures", Cost.each(1));
    static final ActionInfo LIVE_MATCH = ActionInfo.of("scores-api", "live match", Cost.each(2));
    static final ActionInfo FEED = ActionInfo.of("scores-api", "live feed", Cost.each(3)).stepByStep();
    static final ActionInfo DAILY_SYNC = ActionInfo.of("scores-api", "daily sync", Cost.fixed(3));
    static final ActionInfo ODDS = ActionInfo.of("odds-api", "odds", Cost.each(1));

    @TempDir
    Path tmp;
    Steward steward;

    @BeforeEach
    void open() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("t.db"));
        JdbcAllowanceStore saved = new JdbcAllowanceStore(ds);
        saved.createTable();
        steward = new Steward(List.of(Fixtures.QUIET_SCORES), saved, Clock.fixed(TEN_AM, ZoneOffset.UTC));
        steward.spent("scores-api", 48);                                                   // 902 to spend
    }

    @Test
    void aJobIsAnActionSoManyTimes() {
        assertThat(FIXTURES.times(5)).isEqualTo(new Job(FIXTURES, 5, ""));
        assertThat(FIXTURES.job().count()).as("on its own: once").isEqualTo(1);
        Job match = LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2));
        assertThat(match.count()).isEqualTo(60);
        assertThat(match.key()).isEqualTo("every 120 s");
        assertThat(LIVE_MATCH.every(Duration.ofSeconds(50)).over(Duration.ofMinutes(2)).count()).as("rounded down").isEqualTo(2);
        assertThat(LIVE_MATCH.every(Duration.ofHours(3)).over(Duration.ofHours(2)).count()).as("at least 1").isEqualTo(1);
    }

    @Test
    void notAJob() {
        assertThatThrownBy(() -> FIXTURES.times(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FIXTURES.every(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FIXTURES.every(Duration.ofSeconds(1)).over(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aPlanOfOneJobReadsAsThatJob() {
        Estimate five = steward.plan().add(FIXTURES.times(5)).estimate();
        assertThat(five.text()).isEqualTo("5 calls · 902 remaining · fits 180 times");
        assertThat(five.cost()).isEqualTo(5);
        assertThat(five.remaining()).isEqualTo(902);
        assertThat(five.affordable()).isTrue();
        assertThat(five.howMany()).isEqualTo(180);
        assertThat(steward.plan().add(DAILY_SYNC).estimate().text()).as("once").isEqualTo("3 calls · 902 remaining · fits 300 times");
        assertThat(steward.plan().add(FIXTURES.times(500)).estimate().text()).isEqualTo("500 calls · 902 remaining · fits once");
    }

    @Test
    void aPlanOfSeveralJobs() {
        Estimate day = steward.plan()
                .add(FIXTURES.times(5))
                .add(LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
                .estimate();
        assertThat(day.text()).isEqualTo("125 calls · fits · 777 to spare");
        assertThat(day.howMany()).isEqualTo(7);
        assertThat(steward.plan().add(FIXTURES.times(5)).afterTheReset(FIXTURES.times(40)).estimate().text())
                .isEqualTo("5 calls · fits · 897 to spare · 40 after the reset");
    }

    @Test
    void howManyMoreFitIsLearntPerFrequency() {
        Job match = FEED.every(Duration.ofSeconds(120)).over(Duration.ofHours(1));        // 30 refreshes, declared 90
        for (long cost : new long[] {78, 84, 81}) {
            steward.run(match, () -> {
                steward.spent("scores-api", cost);
                return null;
            });
        }
        Estimate t = steward.plan().add(match).estimate();
        assertThat(t.text()).isEqualTo("about 81 calls · 659 remaining · fits 8 times");
        assertThat(t.howMany()).isEqualTo(8);
        assertThat(steward.plan().add(FEED.every(Duration.ofSeconds(60)).over(Duration.ofMinutes(30))).estimate().text())
                .as("another frequency: as declared").isEqualTo("90 calls · 659 remaining · fits 7 times");
    }

    @Test
    void doesntFit() {
        Estimate t = steward.plan().add(FIXTURES.times(1000)).estimate();
        assertThat(t.affordable()).isFalse();
        assertThat(t.howMany()).isZero();
        assertThat(t.text()).isEqualTo("1000 calls needed, 902 remaining until it resets");
    }

    @Test
    void oneAllowancePerPlan() {
        assertThatThrownBy(() -> steward.plan().add(FIXTURES.times(5)).add(ODDS.times(1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("odds-api");
        assertThatThrownBy(() -> steward.plan().estimate()).isInstanceOf(IllegalStateException.class);
    }
}
