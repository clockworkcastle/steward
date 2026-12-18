package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Steward's public API, listed (src/test/resources/public-api.txt): a type or method made public, or taken away, fails
 * here until the list is changed too, so the surface apps see only grows on purpose.
 */
class PublicApiTest {

    static final Path LIST = Path.of("src/test/resources/public-api.txt");

    static List<String> api() throws IOException, ClassNotFoundException {
        TreeSet<String> out = new TreeSet<>();
        Path main = Path.of("src/main/java");
        List<Path> sources;
        try (Stream<Path> files = Files.walk(main.resolve("io/github/clockworkcastle/steward"))) {
            sources = files.filter(f -> f.toString().endsWith(".java") && !f.getFileName().toString().equals("package-info.java")).toList();
        }
        for (Path f : sources) {
            String name = main.relativize(f).toString().replace('/', '.').replace('\\', '.').replaceAll("\\.java$", "");
            add(Class.forName(name), out);
        }
        return new ArrayList<>(out);
    }

    static void add(Class<?> c, TreeSet<String> out) {
        if (!Modifier.isPublic(c.getModifiers())) {
            return;
        }
        String type = c.getName().replace("io.github.clockworkcastle.steward.", "");
        out.add(type);
        for (Constructor<?> k : c.getDeclaredConstructors()) {
            if (Modifier.isPublic(k.getModifiers())) {
                out.add(type + "(" + params(k.getParameterTypes()) + ")");
            }
        }
        for (Method m : c.getDeclaredMethods()) {
            if (Modifier.isPublic(m.getModifiers()) && !m.isSynthetic() && !m.isBridge()) {
                out.add(type + "." + m.getName() + "(" + params(m.getParameterTypes()) + ")");
            }
        }
        for (Class<?> nested : c.getDeclaredClasses()) {
            add(nested, out);
        }
    }

    static String params(Class<?>[] types) {
        return Arrays.stream(types).map(Class::getSimpleName).collect(Collectors.joining(", "));
    }

    @Test
    void thePublicApiIsTheListedOne() throws Exception {
        List<String> now = api();
        List<String> listed = Files.exists(LIST) ? Files.readAllLines(LIST).stream().filter(l -> !l.isBlank() && !l.startsWith("#")).toList()
                : List.of();
        List<String> added = now.stream().filter(l -> !listed.contains(l)).toList();
        List<String> gone = listed.stream().filter(l -> !now.contains(l)).toList();
        assertThat(added).as("public now but not in " + LIST + " (add them if meant)").isEmpty();
        assertThat(gone).as("in " + LIST + " but no longer public (remove them if meant)").isEmpty();
    }
}
