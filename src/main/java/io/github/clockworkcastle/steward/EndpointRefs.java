package io.github.clockworkcastle.steward;

import java.io.Serializable;
import java.lang.invoke.MethodType;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.reflect.UndeclaredThrowableException;
import java.util.function.Consumer;

/**
 * How StewardEndpoints finds the method a call names: from a method reference ({@code ScoresApi::fixtures}), or, for any number
 * of parameters, from a call written on a stand-in that only records it; and calling a method on the app's client.
 */
final class EndpointRefs {

    /** A call written on a stand-in: its method and the values it was given. */
    record Recorded(Method method, Object[] args) {
    }

    private EndpointRefs() {
    }

    /** Records the one call {@code call} makes on a stand-in for {@code api} (nothing is called). */
    static <A> Recorded record(Class<A> api, Consumer<A> call) {
        Recorded[] seen = new Recorded[1];
        A standIn = api.cast(Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[] {api}, (proxy, m, args) -> {
            if (m.getDeclaringClass() == Object.class) {
                return m.getName().equals("hashCode") ? 0 : m.getName().equals("equals") ? Boolean.FALSE : api.getSimpleName();
            }
            seen[0] = new Recorded(m, args == null ? new Object[0] : args);
            Class<?> type = m.getReturnType();
            return type == boolean.class ? Boolean.FALSE : type.isPrimitive() && type != void.class ? defaultNumber(type) : null;
        }));
        call.accept(standIn);
        if (seen[0] == null) {
            throw new IllegalArgumentException("Write one call of " + api.getSimpleName() + ", such as api -> api.fixtures(\"PL\")");
        }
        return seen[0];
    }

    static Object invoke(Method m, Object target, Object[] args) {
        try {
            return m.invoke(target, args);
        } catch (InvocationTargetException failed) {
            Throwable cause = failed.getCause();
            if (cause instanceof RuntimeException r) {
                throw r;
            }
            if (cause instanceof Error err) {
                throw err;
            }
            throw new UndeclaredThrowableException(cause);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Steward couldn't call " + m, e);
        }
    }

    static Method method(Serializable ref) {
        try {
            Method replace = ref.getClass().getDeclaredMethod("writeReplace");
            replace.setAccessible(true);
            SerializedLambda l = (SerializedLambda) replace.invoke(ref);
            Class<?> owner = Class.forName(l.getImplClass().replace('/', '.'), false, ref.getClass().getClassLoader());
            for (Method m : owner.getMethods()) {
                if (m.getName().equals(l.getImplMethodName())
                        && MethodType.methodType(m.getReturnType(), m.getParameterTypes()).toMethodDescriptorString().equals(l.getImplMethodSignature())) {
                    return m;
                }
            }
            throw new IllegalArgumentException("Not a method of an API's interface: " + l.getImplMethodName());
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Pass an endpoint as a method reference, such as ScoresApi::fixtures", e);
        }
    }

    static Object defaultNumber(Class<?> type) {
        // each branch an Object: mixed in one ?: they'd all be widened to a double (0.0 for a long)
        return type == long.class ? (Object) 0L : type == double.class ? (Object) 0.0 : type == float.class ? (Object) 0f
                : type == char.class ? (Object) '\0' : type == short.class ? (Object) (short) 0 : type == byte.class ? (Object) (byte) 0 : (Object) 0;
    }
}
