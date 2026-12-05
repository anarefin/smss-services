package com.smss.chassis.internal;

import com.smss.chassis.NotYetImplementedException;
import java.lang.reflect.Proxy;

/**
 * Not public API. Builds the placeholder behind each {@code unimplemented()} factory: every
 * interface method throws {@link NotYetImplementedException}.
 */
public final class Unimplemented {

    private Unimplemented() {
    }

    public static <T> T of(Class<T> type, String capability, String ticket) {
        String label = "Unimplemented[" + type.getSimpleName() + ", " + ticket + "]";
        Object proxy = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) ->
                switch (method.getName()) {
                    case "toString" -> label;
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    default -> throw new NotYetImplementedException(capability, ticket,
                            type.getSimpleName() + "." + method.getName());
                });
        return type.cast(proxy);
    }
}
