package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Steward depends on nothing but the JDK and Spring: none of the apps or libraries that use it. And Spring is only for
 * Spring apps: its core uses nothing of Spring's or Micrometer's, and every Spring dependency is optional (NoSpringTest
 * runs the core without them).
 */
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

    /** The classes that are only for Spring apps: the rest is the core, which any Java app can use. */
    static final List<String> SPRING_ONLY = List.of("AllowanceInterceptor.java", "StewardGuard.java", "StewardWebController.java", "AllowanceRepository.java",
            "AllowanceProperties.java", "ConfiguredAllowance.java", "RefusedAdvice.java", "SpendsPostProcessor.java",
            "StewardAutoConfiguration.java", "StewardEndpoint.java", "StewardMetrics.java", "StewardUserFilter.java",
            "Endpoint.java", "Endpoints.java", "EndpointGroups.java", "Web.java");   // endpoints (0.12): SpEL and transactions; HTTP groups and Web: spring-web

    @Test
    void theCoreUsesNothingOfSpringOrMicrometer() throws IOException {
        Path dir = Path.of("src/main/java/io/github/clockworkcastle/steward");
        List<String> found;
        try (Stream<Path> files = Files.list(dir)) {
            found = files.filter(f -> f.toString().endsWith(".java") && !SPRING_ONLY.contains(f.getFileName().toString())).flatMap(f -> {
                try {
                    return Files.readAllLines(f).stream()
                            .filter(l -> l.contains("org.springframework.") || l.contains("io.micrometer."))
                            .map(l -> f.getFileName() + ": " + l.trim());
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
        }
        assertThat(found).as("core classes: no Spring or Micrometer (or add the class to SPRING_ONLY)").isEmpty();
    }

    @Test
    void everySpringDependencyIsOptional() throws IOException {
        String pom = Files.readString(Path.of("pom.xml"));
        List<String> required = Stream.of(pom.split("<dependency>")).skip(1)
                .map(d -> d.substring(0, d.indexOf("</dependency>")))
                .filter(d -> d.contains("org.springframework") || d.contains("io.micrometer"))
                .filter(d -> !d.contains("<optional>true</optional>") && !d.contains("<scope>test</scope>")
                        && !d.contains("<scope>import</scope>"))
                .map(d -> d.replaceAll("(?s).*<artifactId>([^<]+)</artifactId>.*", "$1"))
                .toList();
        assertThat(required).as("Spring or Micrometer dependencies that aren't optional").isEmpty();
    }
}
