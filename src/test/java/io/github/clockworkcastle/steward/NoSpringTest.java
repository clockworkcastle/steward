package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Steward works in any Java app, without Spring: its core runs in a class loader that holds only Steward's classes,
 * the app (PlainJavaApp) and SQLite's driver. No Spring, no Micrometer: a class of theirs used anywhere on the way
 * fails this test.
 */
class NoSpringTest {

    @TempDir
    Path tmp;

    @Test
    void aPlainJavaAppKeepsItsCountInADatabase() throws Exception {
        URL[] only = {
                where(Steward.class),            // target/classes
                where(PlainJavaApp.class),       // target/test-classes
                where(org.sqlite.JDBC.class),    // SQLite's driver
        };
        try (URLClassLoader app = new URLClassLoader(only, ClassLoader.getPlatformClassLoader())) {
            assertThatThrownBy(() -> app.loadClass("org.springframework.jdbc.core.simple.JdbcClient"))
                    .isInstanceOf(ClassNotFoundException.class);                     // no Spring here
            assertThatThrownBy(() -> app.loadClass("io.micrometer.core.instrument.MeterRegistry"))
                    .isInstanceOf(ClassNotFoundException.class);

            Object left = app.loadClass(PlainJavaApp.class.getName()).getMethod("run", String.class)
                    .invoke(null, tmp.resolve("app.db").toString());

            assertThat((long[]) left).containsExactly(997, 997);   // 3 spent, and still 997 after a restart

            Object line = app.loadClass(PlainJavaApp.class.getName()).getMethod("confirm").invoke(null);
            assertThat(line).isEqualTo("12 calls · 1000 remaining");   // StewardActions, as the web API answers it, with no Spring

            Object sdk = app.loadClass(PlainJavaApp.class.getName()).getMethod("sdk").invoke(null);
            assertThat((long[]) sdk).as("a vendor SDK's endpoint, read twice: called once, 1 spent").containsExactly(1, 999);
            assertThatThrownBy(() -> app.loadClass("org.springframework.transaction.support.TransactionOperations"))
                    .isInstanceOf(ClassNotFoundException.class);                     // endpoints need no spring-tx either
        }
    }

    private static URL where(Class<?> c) throws Exception {
        return c.getProtectionDomain().getCodeSource().getLocation();
    }
}
