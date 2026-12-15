package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URL;
import java.net.URLClassLoader;

import org.junit.jupiter.api.Test;

/**
 * What the docs say an app without Spring Boot needs for endpoints the Java HttpClient or Vendor SDK way: Steward,
 * spring-expression and spring-tx, not Spring Boot or Spring's web library. NoWebApp runs in a class loader that holds
 * only those (and what they need themselves): a web or Boot class used anywhere on the way fails this test.
 */
class NoWebTest {

    @Test
    void endpointsWorkWithoutSpringsWebLibrary() throws Exception {
        URL[] only = {
                where(Steward.class),                                                       // target/classes
                where(NoWebApp.class),                                                      // target/test-classes
                where(org.springframework.expression.ExpressionParser.class),               // spring-expression
                where(org.springframework.transaction.support.TransactionOperations.class),  // spring-tx
                where(org.springframework.core.SpringVersion.class),                        // spring-core, which both need
                where(org.springframework.beans.factory.BeanFactory.class),                 // spring-beans, which spring-tx needs
                where(org.apache.commons.logging.LogFactory.class),                         // its logging
        };
        try (URLClassLoader app = new URLClassLoader(only, ClassLoader.getPlatformClassLoader())) {
            assertThatThrownBy(() -> app.loadClass("org.springframework.web.client.RestClient"))
                    .isInstanceOf(ClassNotFoundException.class);                             // no web library here
            assertThatThrownBy(() -> app.loadClass("org.springframework.boot.SpringApplication"))
                    .isInstanceOf(ClassNotFoundException.class);                             // no Spring Boot

            Object result = app.loadClass(NoWebApp.class.getName()).getMethod("run").invoke(null);

            assertThat((long[]) result).containsExactly(999, 1, 1, 1);   // 1 spent, the SDK called once, PL saved, ELC due
        }
    }

    private static URL where(Class<?> c) throws Exception {
        return c.getProtectionDomain().getCodeSource().getLocation();
    }
}
