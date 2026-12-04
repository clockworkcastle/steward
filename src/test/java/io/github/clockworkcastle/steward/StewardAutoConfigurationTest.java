package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.sqlite.SQLiteDataSource;

/** A Spring Boot app gets a Steward by adding the jar: its Allowance beans kept in its database. */
class StewardAutoConfigurationTest {

    @TempDir
    Path tmp;

    @Test
    void anAppWithADatabaseAndAnAllowanceGetsASteward() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("app.db"));
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withBean(DataSource.class, () -> ds)
                .withBean(Allowance.class, () -> StewardTest.WEATHER)
                .run(context -> {
                    Steward steward = context.getBean(Steward.class);
                    assertThat(steward.all()).extracting(Steward.Now::api).containsExactly("weather-api");
                    steward.spent("weather-api", 3);                                     // its table was made
                    assertThat(steward.now("weather-api").spent()).isEqualTo(3);
                });
    }
}
