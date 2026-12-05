package com.smss.chassis;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

/** Test helper: the public types of the chassis main classes and their signatures. */
final class PublicApi {

    private PublicApi() {
    }

    /** Every public top-level or nested type in com.smss.chassis.*, internal package included. */
    static List<Class<?>> allPublicTypes() {
        try {
            Path root = Path.of(Api.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            List<Class<?>> types = new ArrayList<>();
            try (Stream<Path> files = Files.walk(root)) {
                for (Path f : files.filter(p -> p.toString().endsWith(".class")).sorted().toList()) {
                    String name = root.relativize(f).toString().replace('/', '.').replaceAll("\\.class$", "");
                    if (name.endsWith("package-info")) {
                        continue;
                    }
                    Class<?> c = Class.forName(name);
                    if (Modifier.isPublic(c.getModifiers()) && !c.isAnonymousClass() && !c.isSynthetic()) {
                        types.add(c);
                    }
                }
            }
            return types;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (URISyntaxException | ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Public API types: everything outside com.smss.chassis.internal. */
    static List<Class<?>> apiTypes() {
        return allPublicTypes().stream().filter(c -> !c.getPackageName().startsWith("com.smss.chassis.internal")).toList();
    }

    /** One line per public type and public/protected member, sorted: the API baseline format. */
    static TreeSet<String> signatures() {
        TreeSet<String> lines = new TreeSet<>();
        for (Class<?> c : apiTypes()) {
            // Stability is deliberately not part of the baseline: UNIMPLEMENTED -> STABLE is a MINOR change.
            lines.add(c.getName() + " :: type " + kind(c));
            if (c.getSuperclass() != null && c.getSuperclass() != Object.class && !c.isEnum() && !c.isRecord()) {
                lines.add(c.getName() + " :: extends " + c.getSuperclass().getName());
            }
            for (Class<?> i : c.getInterfaces()) {
                lines.add(c.getName() + " :: implements " + i.getName());
            }
            for (Constructor<?> k : c.getDeclaredConstructors()) {
                if (visible(k.getModifiers()) && !k.isSynthetic()) {
                    lines.add(c.getName() + " :: " + k.toGenericString());
                }
            }
            for (Method m : c.getDeclaredMethods()) {
                if (visible(m.getModifiers()) && !m.isSynthetic() && !m.isBridge()) {
                    lines.add(c.getName() + " :: " + m.toGenericString());
                }
            }
            for (Field f : c.getDeclaredFields()) {
                if (visible(f.getModifiers()) && !f.isSynthetic()) {
                    lines.add(c.getName() + " :: " + f.toGenericString());
                }
            }
        }
        return lines;
    }

    private static boolean visible(int modifiers) {
        return Modifier.isPublic(modifiers) || Modifier.isProtected(modifiers);
    }

    private static String kind(Class<?> c) {
        if (c.isAnnotation()) {
            return "annotation";
        }
        if (c.isInterface()) {
            return "interface";
        }
        if (c.isEnum()) {
            return "enum";
        }
        if (c.isRecord()) {
            return "record";
        }
        return "class";
    }
}
