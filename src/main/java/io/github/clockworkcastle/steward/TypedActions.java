package io.github.clockworkcastle.steward;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import io.github.clockworkcastle.steward.endpoint.StepByStep;
import java.util.Collections;
import io.github.clockworkcastle.steward.endpoint.CostEach;
import java.lang.reflect.Method;
import io.github.clockworkcastle.steward.endpoint.Held;
import io.github.clockworkcastle.steward.endpoint.AtMost;

/**
 * ActionInfo classes ({@link StewardAction}) as Steward reads them: the {@link ActionInfo} a costed one is (its @Spends,
 * @Cost, @Priority, @StepByStep, @Held), its name, its fields by name, and one built from text (the web API). Core: no Spring.
 */
final class TypedActions {

    private TypedActions() {
    }

    /** "LiveRefresh" → "live-refresh". */
    static String name(Class<?> type) {
        return type.getSimpleName().replaceAll("([a-z0-9])([A-Z])", "$1-$2").toLowerCase(Locale.ROOT);
    }

    /** Whether it spends calls: it names an allowance. */
    static boolean costed(Class<?> type) {
        return spends(type) != null;
    }

    /** A class's or interface's @Spends (null: none); a method's cost or priority on it stops the start, naming it. */
    static Spends spends(Class<?> type) {
        Spends s = type.getAnnotation(Spends.class);
        if (s != null && (s.cost() != 1 || s.priority().length > 0)) {
            throw new IllegalStateException(type.getSimpleName() + ": @Spends cost is for methods; use @Cost"
                    + " (and @Priority for a priority)");
        }
        return s;
    }

    /** The ActionInfo a costed class is, at its @Cost; IllegalArgumentException for one that costs nothing. */
    static ActionInfo action(Class<?> type) {
        io.github.clockworkcastle.steward.endpoint.Cost cost = type.getAnnotation(io.github.clockworkcastle.steward.endpoint.Cost.class);
        return action(type, cost == null ? 1 : cost.value());
    }

    /** The same at this cost a run. */
    static ActionInfo action(Class<?> type, long each) {
        Spends api = spends(type);
        if (api == null) {
            throw new IllegalArgumentException(type.getSimpleName()
                    + " costs nothing (it has no @Spends): publish it, or mark it @Spends(\"…\") with its @Cost to run it");
        }
        ActionInfo a = ActionInfo.of(api.value(), name(type), Cost.each(each));
        io.github.clockworkcastle.steward.endpoint.Priority importance =
                type.getAnnotation(io.github.clockworkcastle.steward.endpoint.Priority.class);
        a = importance != null ? a.at(importance.value()) : a;
        a = type.isAnnotationPresent(AtMost.class) ? a.ranged() : a;
        a = type.isAnnotationPresent(Held.class) ? a.holding() : a;
        return type.isAnnotationPresent(StepByStep.class) ? a.stepByStep() : a;
    }

    /** One run's cost: @Cost (else 1) times the items of each @CostEach field. */
    static long cost(StewardAction action) {
        Class<?> type = action.getClass();
        io.github.clockworkcastle.steward.endpoint.Cost c = type.getAnnotation(io.github.clockworkcastle.steward.endpoint.Cost.class);
        long cost = c == null ? 1 : c.value();
        if (type.isRecord()) {
            for (RecordComponent rc : type.getRecordComponents()) {
                if (rc.isAnnotationPresent(CostEach.class)) {
                    try {
                        Method m = rc.getAccessor();
                        m.setAccessible(true);
                        cost *= EndpointRules.items(m.invoke(action));
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(type.getSimpleName() + "." + rc.getName() + ": " + e.getMessage(), e);
                    }
                }
            }
        }
        return cost;
    }

    /** One run of it, its learnt cost kept apart for these settings. */
    static Job job(StewardAction action, String settings) {
        return new Job(action(action.getClass(), action.cost()), 1, settings == null ? "" : settings);
    }

    /** Runs it; once it finishes, it has happened. */
    static <T> Steward.Ran<T> run(Steward steward, StewardAction action, String settings, Supplier<T> work) {
        Steward.Ran<T> ran = steward.run(job(action, settings), work);
        if (ran.stopped() == null) {
            steward.publish(action);
        }
        return ran;
    }

    /** Its own cost (if it has one) and the calls it sets off straight away (@StaleOn now). */
    static List<Work> work(Steward steward, StewardAction action) {
        List<Work> out = new ArrayList<>();
        if (costed(action.getClass())) {
            out.add(job(action, ""));
        }
        ActionRules rules = steward.rules;
        if (rules != null) {
            out.addAll(rules.setsOff(action));
        }
        return out;
    }

    /** Its fields' names: a record's components, else its public fields. */
    static List<String> fieldNames(Class<?> type) {
        if (type.isRecord()) {
            return Arrays.stream(type.getRecordComponents()).map(RecordComponent::getName).toList();
        }
        return publicFields(type).stream().map(Field::getName).toList();
    }

    /** Its fields by name, as they are (a @ForEach item's: they fill the parameters of the same names). */
    static Map<String, Object> fields(Object item) {
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            if (item.getClass().isRecord()) {
                for (RecordComponent c : item.getClass().getRecordComponents()) {
                    c.getAccessor().setAccessible(true);
                    out.put(c.getName(), c.getAccessor().invoke(item));
                }
            } else {
                for (Field f : publicFields(item.getClass())) {
                    out.put(f.getName(), f.get(item));
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Steward couldn't read " + item.getClass().getSimpleName() + "'s fields", e);
        }
        return out;
    }

    /** Its fields by name, each as a list of values (a collection: each of its values). */
    static Map<String, List<Object>> values(Object action) {
        Map<String, List<Object>> out = new LinkedHashMap<>();
        try {
            if (action.getClass().isRecord()) {
                for (RecordComponent c : action.getClass().getRecordComponents()) {
                    c.getAccessor().setAccessible(true);
                    out.put(c.getName(), each(c.getAccessor().invoke(action)));
                }
            } else {
                for (Field f : publicFields(action.getClass())) {
                    out.put(f.getName(), each(f.get(action)));
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Steward couldn't read " + action.getClass().getSimpleName() + "'s fields", e);
        }
        return out;
    }

    /** A record built from text values by field name (the web API's query): numbers, true/false, names, comma lists. */
    static StewardAction build(Class<? extends StewardAction> type, Map<String, String> text) {
        if (!type.isRecord()) {
            throw new IllegalArgumentException(type.getSimpleName() + " isn't a record, so it can't be built from a request");
        }
        RecordComponent[] cs = type.getRecordComponents();
        Object[] args = new Object[cs.length];
        Class<?>[] types = new Class<?>[cs.length];
        for (int i = 0; i < cs.length; i++) {
            types[i] = cs[i].getType();
            String v = text.get(cs[i].getName());
            if (v == null) {
                throw new IllegalArgumentException(name(type) + " needs " + cs[i].getName());
            }
            Class<?> element = element(cs[i].getGenericType());
            args[i] = Collection.class.isAssignableFrom(types[i])
                    ? Arrays.stream(v.split(",")).map(String::trim).map(x -> convert(element, x)).toList()
                    : convert(types[i], v);
        }
        try {
            var ctor = type.getDeclaredConstructor(types);
            ctor.setAccessible(true);
            return ctor.newInstance(args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException(name(type) + " couldn't be built from " + text.keySet() + ": " + e.getMessage());
        }
    }

    private static List<Object> each(Object v) {
        return v instanceof Collection<?> c ? new ArrayList<>(c) : Collections.singletonList(v);
    }

    private static List<Field> publicFields(Class<?> type) {
        return Arrays.stream(type.getFields()).filter(f -> !Modifier.isStatic(f.getModifiers())).toList();
    }

    private static Class<?> element(Type generic) {
        if (generic instanceof ParameterizedType p && p.getActualTypeArguments()[0] instanceof Class<?> c) {
            return c;
        }
        return String.class;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object convert(Class<?> type, String v) {
        try {
            if (type == String.class) return v;
            if (type == long.class || type == Long.class) return Long.parseLong(v);
            if (type == int.class || type == Integer.class) return Integer.parseInt(v);
            if (type == double.class || type == Double.class) return Double.parseDouble(v);
            if (type == boolean.class || type == Boolean.class) return Boolean.parseBoolean(v);
            if (type.isEnum()) return Enum.valueOf((Class<? extends Enum>) type, v);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Not a " + type.getSimpleName() + ": " + v);
        }
        throw new IllegalArgumentException("A " + type.getSimpleName() + " can't be given as text");
    }
}
