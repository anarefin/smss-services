package com.smss.chassis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * smss-chassis#01 AC 2: the public API documentation lists each capability, its entry points and its
 * stability level, and unimplemented parts fail loudly rather than silently doing nothing.
 */
class PublicApiDocumentationTest {

    private static final List<String> CAPABILITIES = List.of(
            "tenant context", "outbox", "inbox", "idempotency", "problem+json", "money", "clock",
            "field encryption", "masking", "event envelope", "audit outbox", "exception events",
            "usage reporting", "service-to-service auth");

    private static String doc() throws IOException {
        return Files.readString(Contracts.DIR.resolve("public-api.md"));
    }

    @Test
    void CH01_everyPublicTypeDeclaresItsStability() {
        List<String> missing = PublicApi.apiTypes().stream()
                .filter(c -> c.getAnnotation(Api.class) == null && c.getEnclosingClass() == null)
                .map(Class::getName).toList();
        assertEquals(List.of(), missing, "public types without @Api");
    }

    @Test
    void CH01_documentationListsEveryCapability() throws IOException {
        String doc = doc().toLowerCase(Locale.ROOT);
        List<String> missing = CAPABILITIES.stream().filter(c -> !doc.contains("| " + c + " |")).toList();
        assertEquals(List.of(), missing, "capabilities without a row in public-api.md");
    }

    @Test
    void CH01_documentationListsEveryEntryPointWithItsStability() throws IOException {
        List<String> rows = doc().lines().filter(l -> l.startsWith("|")).toList();
        List<String> problems = new ArrayList<>();
        for (Class<?> c : PublicApi.apiTypes()) {
            Api api = c.getAnnotation(Api.class);
            if (api == null) {
                continue;
            }
            String name = "`" + c.getName() + "`";
            List<String> matching = rows.stream().filter(r -> r.contains(name)).toList();
            if (matching.size() != 1) {
                problems.add(name + " appears in " + matching.size() + " table rows");
            } else if (!matching.getFirst().contains("| " + api.stability() + " |")) {
                problems.add(name + " row does not say " + api.stability());
            } else if (!api.ticket().isEmpty() && api.stability() != Stability.STABLE
                    && !matching.getFirst().contains(api.ticket())) {
                problems.add(name + " row does not name " + api.ticket());
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void CH01_unimplementedTypesNameTheirTicket() {
        List<String> missing = PublicApi.apiTypes().stream()
                .filter(c -> c.getAnnotation(Api.class) != null)
                .filter(c -> c.getAnnotation(Api.class).stability() == Stability.UNIMPLEMENTED)
                .filter(c -> !c.getAnnotation(Api.class).ticket().matches("smss-chassis#\\d{2}"))
                .map(Class::getName).toList();
        assertEquals(List.of(), missing);
    }

    @Test
    void CH01_everyUnimplementedEntryPointFailsLoudly() throws Exception {
        List<Class<?>> unimplemented = PublicApi.apiTypes().stream()
                .filter(c -> c.getAnnotation(Api.class) != null)
                .filter(c -> c.getAnnotation(Api.class).stability() == Stability.UNIMPLEMENTED)
                .toList();
        // Shrinks as delivering tickets ship (smss-chassis#02 TenantDataSource, #04 OutboxPublisher, ...).
        assertFalse(unimplemented.isEmpty(), "expected the unimplemented capabilities, got " + unimplemented);
        int calls = 0;
        for (Class<?> type : unimplemented) {
            String ticket = type.getAnnotation(Api.class).ticket();
            if (type.isInterface()) {
                Object placeholder = type.getMethod("unimplemented").invoke(null);
                for (Method m : type.getMethods()) {
                    if (Modifier.isAbstract(m.getModifiers())) {
                        expectNotYetImplemented(type, m, placeholder, ticket);
                        calls++;
                    }
                }
                assertTrue(placeholder.toString().contains(ticket), placeholder.toString());
            } else {
                for (Method m : type.getDeclaredMethods()) {
                    if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())) {
                        expectNotYetImplemented(type, m, null, ticket);
                        calls++;
                    }
                }
            }
        }
        assertTrue(calls >= unimplemented.size(), "only " + calls + " entry points exercised");
    }

    private static void expectNotYetImplemented(Class<?> type, Method m, Object target, String ticket) throws Exception {
        Object[] args = new Object[m.getParameterCount()];
        Class<?>[] params = m.getParameterTypes();
        for (int i = 0; i < args.length; i++) {
            args[i] = params[i] == long.class ? 1L : params[i] == int.class ? 1 : params[i] == boolean.class ? false : null;
        }
        try {
            m.invoke(target, args);
            fail(type.getSimpleName() + "." + m.getName() + " returned silently");
        } catch (InvocationTargetException e) {
            NotYetImplementedException nyi = assertInstanceOf(NotYetImplementedException.class, e.getCause(),
                    type.getSimpleName() + "." + m.getName());
            assertEquals(ticket, nyi.ticket());
            assertTrue(nyi.getMessage().contains(ticket) && nyi.getMessage().contains(ChassisInfo.version()),
                    nyi.getMessage());
        }
    }
}
