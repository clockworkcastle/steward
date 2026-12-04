package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** Steward depends on nothing but the JDK and Spring: none of the apps or libraries that use it. */
class StewardBoundaryTest {

    @Test
    void stewardImportsOnlyTheJdkAndSpring() throws IOException {
        Path dir = Path.of("src/main/java/io/github/clockworkcastle/steward");
        Path tests = Path.of("src/test/java/io/github/clockworkcastle/steward");   // its tests too
        List<String> found;
        try (Stream<Path> files = Stream.concat(Files.list(dir), Files.list(tests))) {
            found = files.filter(f -> f.toString().endsWith(".java")).flatMap(f -> {
                try {
                    return Files.readAllLines(f).stream()
                            .filter(l -> l.startsWith("import io.github.") && !l.startsWith("import io.github.clockworkcastle.steward."))
                            .map(l -> f.getFileName() + ": " + l);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
        }
        assertThat(found).as("Steward and its tests import nothing of ours but Steward").isEmpty();
        assertThat(dir.resolve("Steward.java")).exists();
    }
}
