package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** Every class under 600 lines, as in the rest of Clockwork Castle: past that, it's doing more than one job. */
class ClassSizeTest {

    @Test
    void everyClassIsUnder600Lines() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<String> tooLong = files.filter(f -> f.toString().endsWith(".java"))
                    .filter(f -> lines(f) > 600)
                    .map(f -> f.getFileName() + " (" + lines(f) + ")").toList();
            assertThat(tooLong).isEmpty();
        }
    }

    private static long lines(Path f) {
        try (Stream<String> l = Files.lines(f)) {
            return l.count();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
