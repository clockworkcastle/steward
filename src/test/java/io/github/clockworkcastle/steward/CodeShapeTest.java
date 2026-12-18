package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** Steward's code stays readable: no class over 600 lines, and types imported rather than written out in full. */
class CodeShapeTest {

    static final Path MAIN = Path.of("src/main/java/io/github/clockworkcastle/steward");
    static final Pattern INLINE = Pattern.compile("(?<![\\w.\"])(org\\.springframework|io\\.github\\.clockworkcastle|io\\.micrometer|java|jakarta)(\\.[a-z]\\w*)+\\.[A-Z]");

    static List<Path> sources() throws IOException {
        try (Stream<Path> files = Files.walk(MAIN)) {
            return files.filter(f -> f.toString().endsWith(".java")).toList();
        }
    }

    @Test
    void noClassOver600Lines() throws IOException {
        List<String> big = new ArrayList<>();
        for (Path f : sources()) {
            long lines = Files.readAllLines(f).size();
            if (lines > 600) {
                big.add(f.getFileName() + ": " + lines + " lines");
            }
        }
        assertThat(big).as("split these").isEmpty();
    }

    @Test
    void typesAreImportedNotWrittenOutInFull() throws IOException {
        List<String> inline = new ArrayList<>();
        for (Path f : sources()) {
            for (String l : Files.readAllLines(f)) {
                String code = l.trim();
                if (code.startsWith("import ") || code.startsWith("package ") || code.startsWith("*") || code.startsWith("/**")
                        || code.contains("steward.endpoint.Cost") || code.contains("steward.endpoint.Priority")
                        || code.contains("steward.Priority value()")) {   // @Cost / @Priority beside the Cost value and Priority enum: one must be in full
                    continue;
                }
                if (INLINE.matcher(code).find()) {
                    inline.add(f.getFileName() + ": " + code);
                }
            }
        }
        assertThat(inline).as("import these (core classes keep Spring types out altogether)").isEmpty();
    }
}
