package io.github.clockworkcastle.steward;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

/** An Allowance from the app's configuration (AllowanceProperties), checked when the app starts. */
final class ConfiguredAllowance implements Allowance {

    private final String resource;
    private final AllowanceProperties p;
    private final Headers headers;
    private final Pace pace;
    private final URI usageUrl;
    private final Map<String, Duration> staleAfter;
    private HttpClient usageClient;   // made on the first usage check

    /** Every allowance under steward.allowances, in name order. */
    static List<Allowance> from(Environment env) {
        Map<String, AllowanceProperties> all = Binder.get(env)
                .bind("steward.allowances", Bindable.mapOf(String.class, AllowanceProperties.class)).orElse(Map.of());
        return all.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> (Allowance) new ConfiguredAllowance(e.getKey(), e.getValue())).toList();
    }

    ConfiguredAllowance(String resource, AllowanceProperties p) {
        this.resource = resource;
        this.p = p;
        if (p.limit() == null || p.period() == null) {
            throw new IllegalStateException("steward.allowances." + resource + " needs a limit and a period (day or month)");
        }
        if (p.perUserLimit() != null && p.mode() != Mode.POOLED) {
            throw new IllegalStateException("steward.allowances." + resource + ".per-user-limit needs mode: pooled");
        }
        this.headers = headers(resource, p);
        this.pace = pace(resource, p.pace(), p.paceWait());
        this.usageUrl = usageUrl(resource, p.usageUrl(), headers);
        this.staleAfter = staleAfter(resource, p.fetch());
    }

    private static Map<String, Duration> staleAfter(String resource, List<AllowanceProperties.FetchRule> rules) {
        Map<String, Duration> out = new LinkedHashMap<>();
        for (AllowanceProperties.FetchRule r : rules == null ? List.<AllowanceProperties.FetchRule>of() : rules) {
            if ((r.path() == null) == (r.call() == null) || r.staleAfter() == null) {
                throw new IllegalStateException("steward.allowances." + resource + ".fetch: each rule needs a path or a call, and a stale-after");
            }
            String key = r.call() != null ? Allowance.CALL_RULE + r.call() : r.path();
            try {
                out.put(key, r.staleAfter().trim().equalsIgnoreCase("forever") ? StalenessPolicy.FOREVER
                        : org.springframework.boot.convert.DurationStyle.detectAndParse(r.staleAfter().trim()));
            } catch (RuntimeException e) {
                throw new IllegalStateException("steward.allowances." + resource + ".fetch " + key
                        + ": stale-after is a duration (6h, 30m, 1d) or forever, not " + r.staleAfter());
            }
        }
        return out;
    }

    private static Headers headers(String resource, AllowanceProperties p) {
        Headers h = namedHeaders(resource, p);
        if (p.resetHeader() != null) {
            h = h.withReset(p.resetHeader(), resetFormat(resource, p.resetFormat()));
        } else if (p.resetFormat() != null) {
            throw new IllegalStateException("steward.allowances." + resource + ".reset-format needs a reset-header");
        }
        return h;
    }

    private static Headers namedHeaders(String resource, AllowanceProperties p) {
        if (p.leftHeader() != null && p.remainingHeader() != null) {
            throw new IllegalStateException("steward.allowances." + resource
                    + " has both remaining-header and left-header (left-header is its old name): keep remaining-header");
        }
        String remaining = p.remainingHeader() != null ? p.remainingHeader() : p.leftHeader();   // left-header: until 1.0
        if (remaining != null) {
            Headers h = Headers.remaining(remaining);
            h = p.limitHeader() == null ? h : h.withLimit(p.limitHeader());
            h = p.usedHeader() == null ? h : h.withUsed(p.usedHeader());
            return p.costHeader() == null ? h : h.withCost(p.costHeader());
        }
        String named = p.headers() == null ? "none" : p.headers().trim().toLowerCase();
        return switch (named) {
            case "x-ratelimit" -> Headers.X_RATELIMIT;
            case "ietf" -> Headers.IETF;
            case "ietf-structured" -> Headers.IETF_STRUCTURED;
            case "none" -> Headers.NONE;
            default -> throw new IllegalStateException("steward.allowances." + resource
                    + ".headers is x-ratelimit, ietf, ietf-structured or none, not " + p.headers());
        };
    }

    /** epoch-seconds (the default), seconds-from-now or iso-8601. */
    private static Headers.Reset resetFormat(String resource, String text) {
        String f = text == null ? "epoch-seconds" : text.trim().toLowerCase();
        return switch (f) {
            case "epoch-seconds" -> Headers.Reset.EPOCH_SECONDS;
            case "seconds-from-now" -> Headers.Reset.SECONDS_FROM_NOW;
            case "iso-8601" -> Headers.Reset.ISO_8601;
            default -> throw new IllegalStateException("steward.allowances." + resource
                    + ".reset-format is epoch-seconds, seconds-from-now or iso-8601, not " + text);
        };
    }

    /** "10/minute" or "2/second", waiting at most {@code wait} for a slot if given. */
    private static Pace pace(String resource, String text, Duration wait) {
        if (text == null || text.isBlank()) {
            if (wait != null) {
                throw new IllegalStateException("steward.allowances." + resource + ".pace-wait needs a pace");
            }
            return Pace.NONE;
        }
        Pace pace = pace(resource, text);
        return wait == null ? pace : pace.waitingAtMost(wait);
    }

    /** "10/minute" or "2/second". */
    private static Pace pace(String resource, String text) {
        String[] parts = text.trim().split("/");
        try {
            int calls = Integer.parseInt(parts[0].trim());
            String per = parts.length == 2 ? parts[1].trim() : "";
            if (per.equals("minute")) {
                return Pace.perMinute(calls);
            }
            if (per.equals("second")) {
                return Pace.perSecond(calls);
            }
        } catch (NumberFormatException e) {
            // said below
        }
        throw new IllegalStateException("steward.allowances." + resource + ".pace is like 10/minute or 2/second, not " + text);
    }

    /** An http(s) address, read with the allowance's own headers (so it needs some). */
    private static URI usageUrl(String resource, String text, Headers headers) {
        if (text == null || text.isBlank()) {
            return null;
        }
        URI uri;
        try {
            uri = URI.create(text.trim());
        } catch (IllegalArgumentException e) {
            uri = null;
        }
        if (uri == null || uri.getHost() == null || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) {
            throw new IllegalStateException("steward.allowances." + resource + ".usage-url is an http or https address, not " + text);
        }
        if (!headers.any()) {
            throw new IllegalStateException("steward.allowances." + resource
                    + ".usage-url is read with the allowance's headers: set headers (or remaining-header) too");
        }
        return uri;
    }

    /**
     * The API's count from its usage endpoint: a GET, outside the guard (so not counted as a call), read with the
     * allowance's headers. Throws if it doesn't answer 2xx or doesn't say what's left (Steward warns).
     */
    @Override
    public Count usage() {
        if (usageUrl == null) {
            return null;
        }
        HttpResponse<Void> r;
        try {
            r = client().send(HttpRequest.newBuilder(usageUrl).timeout(Duration.ofSeconds(10)).GET().build(),
                    HttpResponse.BodyHandlers.discarding());
        } catch (IOException e) {
            throw new IllegalStateException(resource + "'s usage check failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(resource + "'s usage check was interrupted", e);
        }
        if (r.statusCode() / 100 != 2) {
            throw new IllegalStateException(resource + "'s usage check answered " + r.statusCode());
        }
        java.util.function.Function<String, String> header = name -> r.headers().firstValue(name).orElse(null);
        Long left = Headers.number(Headers.value(header, headers.remaining()));
        if (left == null) {
            throw new IllegalStateException(resource + "'s usage check didn't say what's remaining");
        }
        Long limit = Headers.number(Headers.value(header, headers.limit()));
        Long used = Headers.number(Headers.value(header, headers.used()));
        if (limit == null && used != null) {
            limit = left + used;                           // what's left and used, not the limit
        }
        Instant resets = Headers.resetOf(Headers.value(header, headers.reset()), headers.resetIs(), Instant.now());
        return new Count(left, limit, resets);
    }

    private synchronized HttpClient client() {
        if (usageClient == null) {
            usageClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        }
        return usageClient;
    }

    public String resource() { return resource; }
    public String label() { return p.label() != null ? p.label() : resource; }
    public String unit() { return p.unit() != null ? p.unit() : Allowance.super.unit(); }
    public long limit() { return p.limit(); }
    public Period period() { return p.period(); }
    public long reserve() { return p.reserve() != null ? p.reserve() : Allowance.super.reserve(); }
    public double optionalFloor() { return p.optionalFloor() != null ? p.optionalFloor() : Allowance.super.optionalFloor(); }
    @Override
    public double askAbove() { return p.askAbove() != null ? p.askAbove() : Allowance.super.askAbove(); }
    public Headers headers() { return headers; }
    public Pace pace() { return pace; }
    public Charges charges() { return p.charges() != null ? p.charges() : Allowance.super.charges(); }
    public Mode mode() { return p.mode() != null ? p.mode() : Allowance.super.mode(); }
    public PerUser perUser() {
        return p.perUserLimit() == null ? null : new PerUser(p.perUserLimit(), p.perUserPeriod() != null ? p.perUserPeriod() : p.period());
    }
    public Duration recheckAfter() { return p.recheckAfter() != null ? p.recheckAfter() : Allowance.super.recheckAfter(); }
    public long usageCost() { return p.usageCost() != null ? p.usageCost() : Allowance.super.usageCost(); }
    public Map<String, Duration> staleAfter() { return staleAfter; }
    public Duration staleIfLow() { return p.staleIfLow(); }

    /** used-up-status and used-up-retry-after; with neither, the interface's own rule. */
    public boolean usedUp(int status, Long retryAfterSeconds) {
        if (p.usedUpStatus() == null && p.usedUpRetryAfter() == null) {
            return Allowance.super.usedUp(status, retryAfterSeconds);
        }
        int usedUp = p.usedUpStatus() != null ? p.usedUpStatus() : 429;
        long over = p.usedUpRetryAfter() != null ? p.usedUpRetryAfter().toSeconds() : 60;
        return status == usedUp && (over == 0 || retryAfterSeconds != null && retryAfterSeconds > over);
    }
}
