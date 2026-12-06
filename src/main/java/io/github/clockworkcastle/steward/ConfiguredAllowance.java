package io.github.clockworkcastle.steward;

import java.time.Duration;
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
        this.pace = pace(resource, p.pace());
    }

    private static Headers headers(String resource, AllowanceProperties p) {
        if (p.leftHeader() != null) {
            Headers h = Headers.left(p.leftHeader());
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

    /** "10/minute" or "2/second". */
    private static Pace pace(String resource, String text) {
        if (text == null || text.isBlank()) {
            return Pace.NONE;
        }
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
}
