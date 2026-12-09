package io.github.clockworkcastle.steward;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.server.PathContainer;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * What Endpoint reads from Spring's web annotations: an HTTP interface's paths and parameter names. Only loaded when
 * spring-web is there, so an interface the app implements itself (@StewardEndpoints) needs no web jar.
 */
final class Web {

    static final boolean PRESENT = present();

    private Web() {
    }

    private static boolean present() {
        try {
            Class.forName("org.springframework.web.service.annotation.HttpExchange", false, Web.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError absent) {
            return false;
        }
    }

    static boolean isExchange(Method m) {
        return AnnotatedElementUtils.hasAnnotation(m, HttpExchange.class);
    }

    /** A parameter's name as its @PathVariable or @RequestParam gives it (blank: none). */
    static String given(Parameter p) {
        PathVariable pv = p.getAnnotation(PathVariable.class);
        String given = pv == null ? "" : !pv.name().isBlank() ? pv.name() : pv.value();
        RequestParam rp = p.getAnnotation(RequestParam.class);
        return !given.isBlank() || rp == null ? given : !rp.name().isBlank() ? rp.name() : rp.value();
    }

    static String path(Class<?> api, Method method) {
        HttpExchange type = AnnotatedElementUtils.findMergedAnnotation(api, HttpExchange.class);
        HttpExchange call = AnnotatedElementUtils.findMergedAnnotation(method, HttpExchange.class);
        String base = type != null ? type.url() : "";
        String own = call != null ? call.url() : "";
        String joined = (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + (own.isEmpty() || own.startsWith("/") ? own : "/" + own);
        int q = joined.indexOf('?');
        return q >= 0 ? joined.substring(0, q) : joined;
    }

    static boolean matches(String pattern, String path) {
        return PathPatternParser.defaultInstance.parse(pattern).matches(PathContainer.parsePath(path));
    }
}
