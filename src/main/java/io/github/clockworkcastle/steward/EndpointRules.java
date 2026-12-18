package io.github.clockworkcastle.steward;

import java.lang.reflect.Constructor;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.lang.reflect.Array;
import io.github.clockworkcastle.steward.endpoint.ExpectedPages;
import io.github.clockworkcastle.steward.endpoint.LastPage;
import java.util.OptionalLong;
import io.github.clockworkcastle.steward.endpoint.Remaining;
import io.github.clockworkcastle.steward.endpoint.Saver;

/**
 * The classes endpoint rules name ({@code @ForEach(Leagues.class)}, {@code @SaveWith(FixtureSaver.class)}...): found
 * among the instances the app registered, else through {@code finder} (Spring Boot: a bean of that type, else one built
 * with its dependencies), else made with its no-argument constructor. Each found once. Also fills the records a saver
 * or last-page check takes, from the call's arguments by name.
 */
final class EndpointRules {

    private final List<Object> registered = new CopyOnWriteArrayList<>();
    private final Map<Class<?>, Object> found = new ConcurrentHashMap<>();
    private final Function<Class<?>, Object> finder;     // null outside Spring

    EndpointRules(Function<Class<?>, Object> finder) {
        this.finder = finder;
    }

    void use(Object... rules) {
        for (Object r : rules) {
            registered.add(r);
            found.keySet().removeIf(type -> type.isInstance(r));
        }
    }

    @SuppressWarnings("unchecked")
    <T> T get(Class<T> type) {
        return (T) found.computeIfAbsent(type, this::find);
    }

    private Object find(Class<?> type) {
        for (Object r : registered) {
            if (type.isInstance(r)) {
                return r;
            }
        }
        if (finder != null) {
            Object bean = finder.apply(type);
            if (bean != null) {
                return bean;
            }
        }
        try {
            Constructor<?> c = type.getDeclaredConstructor();
            c.setAccessible(true);
            return c.newInstance();
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(missing(type));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Couldn't make " + type.getSimpleName() + ": " + e.getMessage(), e);
        }
    }

    /** Whether a rule class can be had: registered, in Spring, or with a no-argument constructor. */
    boolean available(Class<?> type) {
        if (finder != null || registered.stream().anyMatch(type::isInstance)) {
            return true;
        }
        try {
            type.getDeclaredConstructor();
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    static String missing(Class<?> type) {
        return type.getSimpleName() + ", which isn't registered with endpoints.use(...) and has no no-argument constructor";
    }

    /** The type argument {@code index} that {@code impl} gives {@code generic} (Saver&lt;R, A&gt;: 1 is A); Void if none. */
    static Class<?> typeArg(Class<?> impl, Class<?> generic, int index) {
        for (Class<?> c = impl; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Type t : c.getGenericInterfaces()) {
                if (t instanceof ParameterizedType p && p.getRawType() == generic) {
                    Type a = p.getActualTypeArguments()[index];
                    return a instanceof Class<?> k ? k : a instanceof ParameterizedType pa ? (Class<?>) pa.getRawType() : Object.class;
                }
            }
        }
        return Void.class;
    }

    /** Start-up: each field of an arguments record names a parameter. */
    static void checkArgs(Endpoint e, Class<?> record, String where) {
        if (!record.isRecord() || record == StewardEndpoints.Call.class) {
            return;
        }
        for (RecordComponent rc : record.getRecordComponents()) {
            if (!List.of(e.params).contains(rc.getName())) {
                throw new IllegalStateException(e.name + ": " + where + " " + record.getSimpleName() + "." + rc.getName()
                        + " names no parameter (it has: " + String.join(", ", e.params) + ")");
            }
        }
    }

    /** The arguments record a rule takes, filled from the call's arguments by name (null for Void). */
    static Object args(Endpoint e, Class<?> record, Object[] args) {
        if (record == StewardEndpoints.Call.class) {
            return new StewardEndpoints.Call(e.name, e.argMap(args));
        }
        if (!record.isRecord()) {
            return null;
        }
        RecordComponent[] rcs = record.getRecordComponents();
        Object[] values = new Object[rcs.length];
        Class<?>[] types = new Class<?>[rcs.length];
        for (int i = 0; i < rcs.length; i++) {
            types[i] = rcs[i].getType();
            int at = List.of(e.params).indexOf(rcs[i].getName());
            values[i] = at >= 0 && at < args.length ? args[at] : null;
            if (values[i] == null && types[i].isPrimitive()) {
                values[i] = types[i] == boolean.class ? Boolean.FALSE : EndpointRefs.defaultNumber(types[i]);
            }
        }
        try {
            Constructor<?> c = record.getDeclaredConstructor(types);
            c.setAccessible(true);
            return c.newInstance(values);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(e.name + ": couldn't fill " + record.getSimpleName() + ": " + ex.getMessage(), ex);
        }
    }

    /** Start-up: each rule class can be had, and each arguments record names parameters. */
    void check(Endpoint e) {
        List<Class<?>> named = new ArrayList<>(e.with.values());
        if (e.values != null) {
            named.add(e.values);
        }
        if (e.until == LastPage.WhenShort.class && e.pageSize <= 0) {
            throw new IllegalStateException(e.name + ": @Pages until LastPage.WhenShort needs size: how many items a full page holds");
        }
        if (e.until != null) {
            named.add(e.until);
            EndpointRules.checkArgs(e, EndpointRules.typeArg(e.until, LastPage.class, 1), "@Pages until");
        }
        if (e.expect != null) {
            named.add(e.expect);
            EndpointRules.checkArgs(e, EndpointRules.typeArg(e.expect, ExpectedPages.class, 0), "@Pages expect");
        }
        if (e.save != null) {
            named.add(e.save);
            EndpointRules.checkArgs(e, EndpointRules.typeArg(e.save, Saver.class, 1), "@SaveWith");
        }
        if (e.countFrom != null) {
            named.add(e.countFrom);
        }
        for (Class<?> c : named) {
            if (!available(c)) {
                throw new IllegalStateException(e.name + ": names " + EndpointRules.missing(c));
            }
        }
        if (e.values != null && !e.forEachFields && e.forEachIndex < 0) {
            throw new IllegalStateException(e.name + ": @ForEach needs param: more than one parameter is left to fill");
        }
    }

    @SuppressWarnings("unchecked")
    boolean has(Endpoint e, Object[] args) {
        @SuppressWarnings("rawtypes") Saver saver = get(e.save);
        return saver.has(EndpointRules.args(e, EndpointRules.typeArg(e.save, Saver.class, 1), args));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    void save(Endpoint e, Object[] args, Object response) {
        Saver saver = get(e.save);
        saver.save(response, EndpointRules.args(e, EndpointRules.typeArg(e.save, Saver.class, 1), args));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    boolean last(Endpoint e, Object[] args, Object response) {
        if (e.until == LastPage.WhenShort.class) {
            return LastPage.items(response) < e.pageSize;
        }
        LastPage until = get(e.until);
        return until.last(response, EndpointRules.args(e, EndpointRules.typeArg(e.until, LastPage.class, 1), args));
    }

    /** The pages the app expects this call to take (empty: not known, or no expect rule). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    OptionalLong expectedPages(Endpoint e, Object[] args) {
        if (e.expect == null) {
            return OptionalLong.empty();
        }
        ExpectedPages expect = get(e.expect);
        OptionalLong n = expect.pages(EndpointRules.args(e,
                EndpointRules.typeArg(e.expect, ExpectedPages.class, 0), args));
        return n == null ? OptionalLong.empty() : n;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    Long remaining(Endpoint e, Object response) {
        return ((Remaining) get(e.countFrom)).remaining(response);
    }

    /** How many items a @CostEach argument has: a collection's, an array's, a comma-separated text's, a number's value. */
    static long items(Object v) {
        if (v == null) {
            return 0;
        }
        if (v instanceof Collection<?> c) {
            return c.size();
        }
        if (v.getClass().isArray()) {
            return Array.getLength(v);
        }
        if (v instanceof Number n) {
            return n.longValue();
        }
        return Arrays.stream(v.toString().split(",")).filter(x -> !x.isBlank()).count();
    }
}
