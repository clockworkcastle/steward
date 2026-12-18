package io.github.clockworkcastle.steward;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps each API's pace (StewardAllowance.pace): a sliding window of the last calls' times. Steward's, not public. */
final class Pacer {

    /** Waits between paced calls (tests replace it, to move their clock instead). */
    interface Waiting {
        void sleep(Duration d) throws InterruptedException;
    }

    private final Clock clock;
    private final Map<String, Deque<Instant>> recent = new ConcurrentHashMap<>();
    Waiting waiting = Thread::sleep;

    Pacer(Clock clock) {
        this.clock = clock;
    }

    /** Returns once a call may go, waiting for a free slot; refuses one that would wait longer than the pace allows. */
    void keep(String resource, Pace pace) {
        if (!pace.any()) {
            return;
        }
        Deque<Instant> calls = recent.computeIfAbsent(resource, k -> new ArrayDeque<>());
        synchronized (calls) {                                    // waiters queue here, one slot each
            while (true) {
                Instant now = clock.instant();
                while (!calls.isEmpty() && !calls.peekFirst().isAfter(now.minus(pace.per()))) {
                    calls.removeFirst();
                }
                if (calls.size() < pace.calls()) {
                    calls.addLast(now);
                    return;
                }
                Duration wait = Duration.between(now, calls.peekFirst().plus(pace.per()));
                if (wait.compareTo(pace.longestWait()) > 0) {
                    throw new Steward.Refused("Too fast: " + pace.text() + ", the next can go in " + wait.toSeconds() + " s", wait);
                }
                try {
                    waiting.sleep(wait);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new Steward.Refused("Stopped while waiting to keep " + pace.text());
                }
            }
        }
    }
}
