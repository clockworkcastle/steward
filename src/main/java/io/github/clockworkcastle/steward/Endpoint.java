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


import io.github.clockworkcastle.steward.endpoint.Cost;
import io.github.clockworkcastle.steward.endpoint.CostEach;
import io.github.clockworkcastle.steward.endpoint.CountFrom;
import io.github.clockworkcastle.steward.endpoint.Describe;
import io.github.clockworkcastle.steward.endpoint.ForEach;
import io.github.clockworkcastle.steward.endpoint.LastPage;
import io.github.clockworkcastle.steward.endpoint.Pages;
import io.github.clockworkcastle.steward.endpoint.Remaining;
import io.github.clockworkcastle.steward.endpoint.SaveWith;
import io.github.clockworkcastle.steward.endpoint.Saver;
import io.github.clockworkcastle.steward.endpoint.Stale;
import io.github.clockworkcastle.steward.endpoint.StaleAfter;
import io.github.clockworkcastle.steward.endpoint.StaleOn;
import io.github.clockworkcastle.steward.endpoint.StepByStep;
import io.github.clockworkcastle.steward.endpoint.Value;
import io.github.clockworkcastle.steward.endpoint.Values;
import io.github.clockworkcastle.steward.endpoint.With;
import io.github.clockworkcastle.steward.endpoint.ExpectedPages;
import java.util.stream.IntStream;
import java.util.regex.Matcher;
import java.lang.reflect.Modifier;
import java.util.regex.Pattern;

/**
 * One method of an API's HTTP service interface, as Steward reads it: its path, its parameters' names, where their
 * values come from, its cost, its saver and how a plan runs it. Its rules name classes, checked at the start.
 * StewardEndpoints' own.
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
    final Priority priority;         // @Priority (null: the caller's)
    final boolean stepByStep;
    final String after;
    final Long fixedCost;            // @Cost on the method, else on the interface (null: learnt)
    final int[] costEach;            // @CostEach parameters
    final Duration staleAfter;         // @Stale(after) (null: none)
    final Class<? extends Values> values;
    @SuppressWarnings("rawtypes") final Class<? extends LastPage> until;
    @SuppressWarnings("rawtypes") final Class<? extends ExpectedPages> expect;   // null: none
    @SuppressWarnings("rawtypes") final Class<? extends Saver> save;
    @SuppressWarnings("rawtypes") final Class<? extends Remaining> countFrom;
    final int forEachIndex, pageIndex, pagesAtMost, pageSize;
    final boolean forEachFields;     // @ForEach with no param: a record's fields fill the parameters by name, a plain value forEachIndex
    final Map<Integer, Class<? extends Value>> with = new LinkedHashMap<>();
    final List<Listen> listens = new ArrayList<>();             // @Stale(on)
    final String what, why, group, notDue;                      // @Describe ("": not said)

    /** An action this endpoint goes stale on, and whether it's then fetched straight away. */
    record Listen(Class<? extends StewardAction> action, boolean now) {
    }

    Endpoint(Class<?> api, Method method, String resource) {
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
        io.github.clockworkcastle.steward.endpoint.Priority importance =
                method.getAnnotation(io.github.clockworkcastle.steward.endpoint.Priority.class);
        this.priority = importance != null ? importance.value() : null;
        this.stepByStep = method.isAnnotationPresent(StepByStep.class);
        for (With w : method.getAnnotationsByType(With.class)) {
            with.put(index(w.param(), "@With"), w.value());
        }
        Pages pages = method.getAnnotation(Pages.class);
        this.pageIndex = pages != null ? index(pages.param(), "@Pages") : -1;
        this.pagesAtMost = pages != null ? Math.max(1, pages.atMost()) : 1;
        this.pageSize = pages != null ? pages.size() : 0;
        this.until = pages != null ? pages.until() : null;
        this.expect = pages != null && pages.expect() != ExpectedPages.None.class
                ? pages.expect() : null;
        ForEach each = method.getAnnotation(ForEach.class);
        this.forEachFields = each != null && each.param().isBlank();
        this.forEachIndex = each == null ? -1 : !each.param().isBlank() ? index(each.param(), "@ForEach") : left();
        this.values = each != null ? each.value() : null;
        this.after = each != null && !each.after().isBlank() ? each.after() : null;
        Cost c = method.isAnnotationPresent(Cost.class) ? method.getAnnotation(Cost.class) : api.getAnnotation(Cost.class);
        this.costEach = IntStream.range(0, ps.length).filter(i -> ps[i].isAnnotationPresent(CostEach.class)).toArray();
        this.fixedCost = c != null ? Long.valueOf(c.value()) : costEach.length > 0 ? Long.valueOf(1) : null;
        Stale stale = method.getAnnotation(Stale.class);
        StaleAfter f = method.getAnnotation(StaleAfter.class);
        StaleOn on = method.getAnnotation(StaleOn.class);
        if (stale != null && (f != null || on != null)) {
            throw new IllegalStateException(name + ": has @Stale and " + (f != null ? "@StaleAfter" : "@StaleOn")
                    + ": keep @Stale only (@Stale(after = ..., on = ...))");
        }
        this.staleAfter = stale != null && !stale.after().isBlank() ? duration(stale.after(), "@Stale(after)")
                : f != null ? duration(f.value(), "@StaleAfter") : null;
        SaveWith s = method.getAnnotation(SaveWith.class);
        this.save = s != null ? s.value() : null;
        CountFrom cf = method.getAnnotation(CountFrom.class);
        this.countFrom = cf != null ? cf.value() : null;
        if (stale != null) {
            for (Class<? extends StewardAction> a : stale.on()) {
                listens.add(new Listen(a, stale.now()));
            }
        } else if (on != null) {
            for (Class<? extends StewardAction> a : on.value()) {
                listens.add(new Listen(a, on.now()));
            }
        }
        Describe d = method.getAnnotation(Describe.class);
        this.what = d != null ? d.what() : "";
        this.why = d != null ? d.why() : "";
        this.notDue = d != null ? d.notDue() : "";
        this.group = d != null && !d.group().isBlank() ? params[index(d.group(), "@Describe group")] : "";
    }

    /**
     * Whether a method of an interface is an endpoint: every method of one the app implements (@Spends), or one
     * with @HttpExchange (or @GetExchange and the like) on an HTTP interface.
     */
    static boolean isEndpoint(Class<?> api, Method m) {
        if (m.isDefault() || Modifier.isStatic(m.getModifiers()) || m.getDeclaringClass() == Object.class) {
            return false;
        }
        return api.isAnnotationPresent(Spends.class) || Web.PRESENT && Web.isExchange(m);
    }

    /** Whether an interface has endpoints. */
    static boolean isApi(Class<?> type) {
        if (!type.isInterface()) {
            return false;
        }
        for (Method m : type.getMethods()) {
            if (isEndpoint(type, m)) {
                return true;
            }
        }
        return false;
    }

    /** The priority its calls run at: its @Priority, else the caller's (Steward.at), else NORMAL. */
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
    Duration staleAfter(StewardAllowance a) {
        if (path == null) {                                         // one the app implements: its rule by name
            Duration byName = a.staleAfter().get(StewardAllowance.CALL_RULE + name);
            return byName != null ? byName : staleAfter;
        }
        for (Map.Entry<String, Duration> rule : a.staleAfter().entrySet()) {
            if (!rule.getKey().startsWith(StewardAllowance.CALL_RULE) && Web.matches(rule.getKey(), path)) {
                return rule.getValue();
            }
        }
        return staleAfter;
    }

    /**
     * A @Stale(after) value: "forever", ISO-8601 ("PT6H"), or a number and a unit (ms, s, m, h, d), as in application.yaml.
     * Our own, as Spring's DurationFormatterUtils needs spring-context, which endpoints don't otherwise (switch to it if
     * they ever do).
     */
    private Duration duration(String text, String mark) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        try {
            if (t.equals("forever")) {
                return StalenessPolicy.FOREVER;
            }
            if (t.startsWith("p")) {
                return Duration.parse(t.toUpperCase(Locale.ROOT));
            }
            Matcher m = Pattern.compile("(\\d+)\\s*(ms|s|m|h|d)").matcher(t);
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
        throw new IllegalStateException(name + ": " + mark + " is a duration (6h, 30m, 1d) or forever, not " + text);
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

    /** The one parameter nothing else fills (a page, a @With), for a plain @ForEach value; -1 if not exactly one. */
    private int left() {
        int found = -1;
        for (int i = 0; i < params.length; i++) {
            if (i != pageIndex && !with.containsKey(i)) {
                if (found >= 0) {
                    return -1;
                }
                found = i;
            }
        }
        return found;
    }

    /** Whether its cost is declared (@Cost or @CostEach), not learnt. */
    boolean declared() {
        return fixedCost != null;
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
        String given = Web.PRESENT ? Web.given(p) : "";
        return !given.isBlank() ? given : p.getName();   // the Java name: the app compiles with -parameters
    }

    /** An HTTP interface's path; null for an interface the app implements itself. */
    private static String path(Class<?> api, Method method) {
        return api.isAnnotationPresent(Spends.class) || !Web.PRESENT ? null : Web.path(api, method);
    }
}
