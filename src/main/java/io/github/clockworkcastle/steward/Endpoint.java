package io.github.clockworkcastle.steward;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.http.server.PathContainer;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.util.pattern.PathPatternParser;

import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.Importance;
import io.github.clockworkcastle.steward.endpoint.Pages;
import io.github.clockworkcastle.steward.endpoint.SaveWith;
import io.github.clockworkcastle.steward.endpoint.StaleAfter;
import io.github.clockworkcastle.steward.endpoint.StepByStep;
import io.github.clockworkcastle.steward.endpoint.With;

/**
 * One method of an API's HTTP service interface, as Steward reads it: its path, its parameters' names, where their
 * values come from, its cost, its saver and how a plan runs it. Its expressions are parsed when it's read, so a
 * badly written one stops the start. Endpoints' own.
 */
final class Endpoint {

    /** Parameters whose values are never written down (the fetch log, breakdowns): an API key in the query. */
    private static final Set<String> SECRET = Set.of("key", "apikey", "api_key", "token", "access_token");

    final Class<?> api;
    final Method method;
    final String resource;
    final String name;               // "ScoresApi.fixtures"
    final String path;               // "/fixtures/{league}"
    final String[] params;
    final Priority priority;         // @Importance (null: the caller's)
    final boolean stepByStep;
    final String after;
    final Long fixedCost;
    final Duration staleAfter;         // @StaleAfter (null: none)
    final Expression cost, values, atMost, until, save, has;
    final int forEachIndex, pageIndex, pagesAtMost;
    final Map<Integer, Expression> with = new LinkedHashMap<>();
    final Map<String, String> source = new LinkedHashMap<>();   // what each expression was written as: start-up checks

    Endpoint(Class<?> api, Method method, String resource, ExpressionParser parser) {
        this.api = api;
        this.method = method;
        this.resource = resource;
        this.name = api.getSimpleName() + "." + method.getName();
        this.path = path(api, method);
        Parameter[] ps = method.getParameters();
        this.params = new String[ps.length];
        for (int i = 0; i < ps.length; i++) {
            params[i] = paramName(ps[i]);
        }
        Importance importance = method.getAnnotation(Importance.class);
        this.priority = importance != null ? importance.value() : null;
        this.stepByStep = method.isAnnotationPresent(StepByStep.class);
        ForEach each = method.getAnnotation(ForEach.class);
        this.forEachIndex = each != null ? index(each.param(), "@ForEach") : -1;
        this.values = each != null ? parse(parser, "@ForEach values", each.values()) : null;
        this.atMost = each != null && !each.atMost().isBlank() ? parse(parser, "@ForEach atMost", each.atMost()) : null;
        this.after = each != null && !each.after().isBlank() ? each.after() : null;
        for (With w : method.getAnnotationsByType(With.class)) {
            with.put(index(w.param(), "@With"), parse(parser, "@With " + w.param(), w.value()));
        }
        Cost c = method.getAnnotation(Cost.class);
        Long fixed = null;
        Expression byArgs = null;
        if (c != null) {
            try {
                fixed = Long.parseLong(c.value().trim());
            } catch (NumberFormatException e) {
                byArgs = parse(parser, "@Cost", c.value());
            }
        }
        this.fixedCost = fixed;
        this.cost = byArgs;
        Pages pages = method.getAnnotation(Pages.class);
        this.pageIndex = pages != null ? index(pages.param(), "@Pages") : -1;
        this.pagesAtMost = pages != null ? Math.max(1, pages.atMost()) : 1;
        this.until = pages != null ? parse(parser, "@Pages until", pages.until()) : null;
        StaleAfter f = method.getAnnotation(StaleAfter.class);
        this.staleAfter = f != null ? duration(f.value()) : null;
        SaveWith s = method.getAnnotation(SaveWith.class);
        this.save = s != null ? parse(parser, "@SaveWith", s.value()) : null;
        this.has = s != null && !s.has().isBlank() ? parse(parser, "@SaveWith has", s.has()) : null;
    }

    /** Whether a method is an endpoint: it has @HttpExchange (or @GetExchange and the like). */
    static boolean isEndpoint(Method m) {
        return !m.isDefault() && AnnotatedElementUtils.hasAnnotation(m, HttpExchange.class);
    }

    /** Whether an interface has endpoints. */
    static boolean isApi(Class<?> type) {
        if (!type.isInterface()) {
            return false;
        }
        for (Method m : type.getMethods()) {
            if (isEndpoint(m)) {
                return true;
            }
        }
        return false;
    }

    /** The priority its calls run at: its @Importance, else the caller's (Steward.at), else NORMAL. */
    Priority priority() {
        return priority != null ? priority : Steward.priority();
    }

    boolean pages() {
        return pageIndex >= 0;
    }

    /** "fixtures" of ScoresApi.fixtures: what @ForEach after names. */
    String method() {
        return method.getName();
    }

    /** The call as the fetch log and breakdowns write it: "ScoresApi.fixtures(PL)", without the page or any key. */
    String key(Object[] args) {
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < params.length; i++) {
            if (i != pageIndex && !secret(params[i]) && i < args.length) {
                shown.add(text(args[i]));
            }
        }
        return name + "(" + String.join(", ", shown) + ")";
    }

    /** The call's arguments by name, without any key. */
    Map<String, Object> argMap(Object[] args) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < params.length && i < args.length; i++) {
            if (!secret(params[i])) {
                out.put(params[i], args[i]);
            }
        }
        return out;
    }

    /**
     * When this endpoint's data goes stale: the first of the allowance's stale-after rules whose path pattern matches
     * its path (configuration overrides code), else its @StaleAfter (null: neither).
     */
    Duration staleAfter(Allowance a) {
        for (Map.Entry<String, Duration> rule : a.staleAfter().entrySet()) {
            if (!rule.getKey().startsWith(Allowance.CALL_RULE) && PathPatternParser.defaultInstance.parse(rule.getKey()).matches(PathContainer.parsePath(path))) {
                return rule.getValue();
            }
        }
        return staleAfter;
    }

    /**
     * A @StaleAfter value: "forever", ISO-8601 ("PT6H"), or a number and a unit (ms, s, m, h, d), as in application.yaml.
     * Our own, as Spring's DurationFormatterUtils needs spring-context, which endpoints don't otherwise (switch to it if
     * they ever do).
     */
    private Duration duration(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        try {
            if (t.equals("forever")) {
                return StalenessPolicy.FOREVER;
            }
            if (t.startsWith("p")) {
                return Duration.parse(t.toUpperCase(Locale.ROOT));
            }
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*(ms|s|m|h|d)").matcher(t);
            if (m.matches()) {
                long n = Long.parseLong(m.group(1));
                return switch (m.group(2)) {
                    case "ms" -> Duration.ofMillis(n);
                    case "s" -> Duration.ofSeconds(n);
                    case "m" -> Duration.ofMinutes(n);
                    case "h" -> Duration.ofHours(n);
                    default -> Duration.ofDays(n);
                };
            }
        } catch (RuntimeException ignored) {
            // falls through to the message below
        }
        throw new IllegalStateException(name + ": @StaleAfter is a duration (6h, 30m, 1d) or forever, not " + text);
    }

    /** A parameter's index by name, or the start stops. */
    int index(String param, String where) {
        for (int i = 0; i < params.length; i++) {
            if (params[i].equals(param)) {
                return i;
            }
        }
        throw new IllegalStateException(name + ": " + where + " names a parameter it doesn't have: " + param
                + " (it has " + String.join(", ", params) + ")");
    }

    private Expression parse(ExpressionParser parser, String where, String text) {
        try {
            source.put(where, text);
            return parser.parseExpression(text);
        } catch (RuntimeException e) {
            throw new IllegalStateException(name + ": " + where + " isn't a valid expression: " + text + " (" + e.getMessage() + ")");
        }
    }

    private static boolean secret(String param) {
        return SECRET.contains(param.toLowerCase(Locale.ROOT));
    }

    private static String text(Object v) {
        if (v instanceof Collection<?> c) {
            return String.join("+", c.stream().map(String::valueOf).toList());
        }
        return String.valueOf(v);
    }

    private static String paramName(Parameter p) {
        PathVariable pv = p.getAnnotation(PathVariable.class);
        String given = pv == null ? "" : !pv.name().isBlank() ? pv.name() : pv.value();
        RequestParam rp = p.getAnnotation(RequestParam.class);
        given = !given.isBlank() || rp == null ? given : !rp.name().isBlank() ? rp.name() : rp.value();
        if (!given.isBlank()) {
            return given;
        }
        return p.getName();     // the Java name: the app compiles with -parameters, as Spring's HTTP interfaces need
    }

    private static String path(Class<?> api, Method method) {
        HttpExchange type = AnnotatedElementUtils.findMergedAnnotation(api, HttpExchange.class);
        HttpExchange call = AnnotatedElementUtils.findMergedAnnotation(method, HttpExchange.class);
        String base = type != null ? type.url() : "";
        String own = call != null ? call.url() : "";
        String joined = (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + (own.isEmpty() || own.startsWith("/") ? own : "/" + own);
        int q = joined.indexOf('?');
        return q >= 0 ? joined.substring(0, q) : joined;
    }
}
