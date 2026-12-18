package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

/** Reservations (0.5): a reserved run holds its likely cost while it runs. */
class HoldsTest {

    static final StewardAllowance ODDS = new StewardAllowance() {
        public String resource() { return "odds-api"; }
        public String unit() { return "credits"; }
        public long limit() { return 100; }
        public Period period() { return Period.MONTH; }
    };

    /** A followed game: up to 100 credits, a credit at a time; held while it runs. */
    static final ActionInfo GAME = ActionInfo.of("odds-api", "followed game", Cost.each(1)).stepByStep().holding();

    final Steward steward = new Steward(List.of(ODDS), new MemoryAllowanceStore());

    /** What another person sees while it runs (on another thread: not inside the run). */
    <T> T meanwhile(java.util.function.Supplier<T> ask) throws InterruptedException {
        AtomicReference<T> seen = new AtomicReference<>();
        Thread t = Thread.ofVirtual().start(() -> seen.set(ask.get()));
        t.join();
        return seen.get();
    }

    @Test
    void twoGamesCreditsForOne() {
        AtomicReference<Long> available = new AtomicReference<>();
        AtomicReference<Estimate> second = new AtomicReference<>();
        steward.run(new Job(GAME, 100, null), () -> {
            steward.spend("odds-api").cost(20).run(() -> "HT");
            try {
                available.set(meanwhile(() -> steward.available("odds-api", Priority.NORMAL)));
                second.set(meanwhile(() -> steward.plan().add(new Job(GAME, 100, null)).estimate()));
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            assertThat(steward.available("odds-api", Priority.NORMAL)).as("the game itself can spend its hold").isEqualTo(80);
            steward.spend("odds-api").cost(60).run(() -> "60, 80");
            return null;
        });
        assertThat(available.get()).as("game 1 holds its 80 still to come").isZero();
        assertThat(second.get().choices()).extracting(Estimate.Choice::kind).doesNotContain(Estimate.Kind.ALL);
        assertThat(steward.available("odds-api", Priority.NORMAL)).as("spent 80: the other 20 released").isEqualTo(20);
    }

    @Test
    void aFailedRunReleasesItsHold() {
        assertThatThrownBy(() -> steward.run(new Job(GAME, 100, null), () -> { throw new IllegalStateException("feed down"); }))
                .hasMessage("feed down");
        assertThat(steward.available("odds-api", Priority.NORMAL)).isEqualTo(100);
    }

    @Test
    void anUnreservedRunHoldsNothing() {
        ActionInfo plain = ActionInfo.of("odds-api", "refresh", Cost.each(1)).stepByStep();
        steward.run(new Job(plain, 100, null), () -> {
            try {
                assertThat(meanwhile(() -> steward.available("odds-api", Priority.NORMAL))).isEqualTo(100);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return null;
        });
    }
}
