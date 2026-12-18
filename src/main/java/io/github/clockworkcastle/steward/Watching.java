package io.github.clockworkcastle.steward;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What Steward has noticed about each API's answers since the app started, and the warnings that follow: certain when
 * the API said it, possible when inferred from a repeated pattern. Not kept: patterns are re-learnt after a restart.
 * Steward's, used under its lock.
 */
final class Watching {

    private static final int HEADERS_MISSED = 20, DRIFT_RUNS = 5, DRIFT_SEEN = 3;

    /** One API's answers lately. */
    static final class Watch {
        int answersWithoutHeaders;
        final Deque<long[]> costs = new ArrayDeque<>();       // [declared, real], newest last
        final Deque<long[]> drops = new ArrayDeque<>();       // [expected left, the API's left]
        Long saidLimit;
        final Map<String, String> actionCosts = new ConcurrentHashMap<>();    // per action and settings: learnt far from declared
        Instant shortReset;                                   // the last reset seen within the hour
        int shortWindows;                                     // times it came round again since
        long countedSince;                                    // what Steward counted since the API last said what's left
        String jump;                                          // the last unexplained fall in the API's count
        Instant usedUpUntil;                                  // the API refused a call as used up: none sent till then

        /** Whether the API said it's used up, and that time hasn't come. */
        boolean usedUp(Instant now) {
            return usedUpUntil != null && now.isBefore(usedUpUntil);
        }
    }

    private final Map<String, Watch> apis = new ConcurrentHashMap<>();

    Watch of(String resource) {
        return apis.computeIfAbsent(resource, k -> new Watch());
    }

    /** Its watch, or null when nothing's been noticed yet. */
    Watch peek(String resource) {
        return apis.get(resource);
    }

    /** A new period: what was noticed about this one's falls no longer counts. */
    void newPeriod(String resource) {
        Watch w = apis.get(resource);
        if (w != null) {
            w.drops.clear();
            w.jump = null;
            w.countedSince = 0;
        }
    }

    static void remember(Deque<long[]> recent, long[] seen) {
        recent.addLast(seen);
        while (recent.size() > DRIFT_RUNS) {
            recent.removeFirst();
        }
    }

    /**
     * A reset within the hour that keeps moving on (a minute's window rolling over) means the headers are a rate
     * limit's; a reset further off (a day's) starts the count again.
     */
    void noteReset(String resource, Instant reset, Instant now) {
        if (reset == null) {
            return;
        }
        Watch w = of(resource);
        if (Duration.between(now, reset).compareTo(Duration.ofHours(1)) > 0) {
            w.shortReset = null;
            w.shortWindows = 0;
            return;
        }
        if (w.shortReset != null && reset.isAfter(w.shortReset.plusSeconds(30))) {
            w.shortWindows++;
        }
        w.shortReset = reset;
    }

    /**
     * Whether the API's count fell well beyond what Steward counted since it last said (more than 10, or 5% of the
     * limit): then warns, and logs it (the resource and counts only), that another app may be using the key.
     */
    boolean jumped(StewardAllowance a, Watch w, long leftBefore, Long limitBefore, long left, Long limit, long thisCall) {
        long unexplained = leftBefore - left - thisCall;
        long lim = limit != null ? limit : limitBefore != null ? limitBefore : a.limit();
        if (unexplained <= Math.max(10, lim / 20)) {
            return false;
        }
        long calls = w.countedSince + thisCall;
        String fell = "the API's count fell " + unexplained + " more than our " + calls + " " + unit(a, calls)
                + " since its last response: is another app using this key?";
        w.jump = "The API's count fell" + fell.substring("the API's count fell".length());
        System.getLogger(Steward.class.getName()).log(System.Logger.Level.WARNING, a.resource() + ": " + fell);
        return true;
    }

    /** "1 call", "2 calls". */
    private static String unit(StewardAllowance a, long n) {
        String u = a.unit();
        return n == 1 && u.endsWith("s") ? u.substring(0, u.length() - 1) : u;
    }

    /** What doesn't add up for an API now. */
    List<Steward.Warning> warnings(StewardAllowance a, boolean unsure, boolean checkFailed, Instant now) {
        Watch w = apis.get(a.resource());
        List<Steward.Warning> out = new ArrayList<>();
        if (unsure) {
            out.add(new Steward.Warning("Not checked since the restart: optional work waits until the API says its count.", true));
        }
        if (checkFailed) {
            out.add(new Steward.Warning("Couldn't read the API's count: its usage check failed, so this is Steward's own count.", true));
        }
        if (w == null) {
            return out;
        }
        if (w.usedUp(now)) {
            out.add(new Steward.Warning("The API refused a call as its allowance is used up: nothing is sent until "
                    + w.usedUpUntil + ".", true));
        }
        if (w.jump != null) {
            out.add(new Steward.Warning(w.jump, false));
        }
        if (w.saidLimit != null && w.saidLimit != a.limit()) {
            out.add(new Steward.Warning("The API says its limit is " + w.saidLimit + "; declared " + a.limit() + ".", true));
        }
        if (w.answersWithoutHeaders >= HEADERS_MISSED) {
            out.add(new Steward.Warning("No usage headers read in the last " + w.answersWithoutHeaders
                    + " responses: possibly the wrong header names.", false));
        }
        long off = w.costs.stream().filter(c -> c[0] != c[1]).count();
        if (w.costs.size() >= DRIFT_SEEN && off >= DRIFT_SEEN) {
            long real = Math.round(w.costs.stream().mapToLong(c -> c[1]).average().orElse(0));
            long declared = Math.round(w.costs.stream().mapToLong(c -> c[0]).average().orElse(0));
            out.add(new Steward.Warning("Possibly calls cost about " + Units.of(real, a.unit()) + " each lately, not " + declared
                    + " as estimated.", false));
        }
        w.actionCosts.values().stream().sorted().forEach(text -> out.add(new Steward.Warning(text, false)));
        if (w.shortWindows >= DRIFT_SEEN) {
            out.add(new Steward.Warning("Possibly these headers are a rate limit's, not the allowance: their reset keeps "
                    + "coming round within the hour.", false));
        }
        long faster = w.drops.stream().filter(d -> d[1] < d[0]).count();
        if (w.drops.size() >= DRIFT_SEEN && faster >= DRIFT_SEEN) {
            long gap = w.drops.stream().mapToLong(d -> Math.max(0, d[0] - d[1])).sum();
            out.add(new Steward.Warning("Possibly something else is using this key: the API's count fell " + gap
                    + " more than our calls lately.", false));
        }
        return out;
    }
}
