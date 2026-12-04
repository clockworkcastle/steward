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
                .withBean(Allowance.class, () -> Fixtures.QUIET_SCORES)
                .run(context -> {
                    assertThat(context.getBean(AllowanceStore.class)).isInstanceOf(AllowanceRepository.class);
                    Steward steward = context.getBean(Steward.class);
                    assertThat(steward.all()).extracting(Steward.Now::resource).containsExactly("scores-api");
                    steward.spent("scores-api", 3);                                     // its table was made
                    assertThat(steward.now("scores-api").spent()).isEqualTo(3);
                });
    }

    @Test
    void withoutADatabaseItKeepsThemInMemory() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withBean(Allowance.class, () -> MemoryStoreTest.WITH_USAGE_CHECK)
                .run(context -> {
                    assertThat(context.getBean(AllowanceStore.class)).isInstanceOf(MemoryAllowanceStore.class);
                    assertThat(context.getBean(Steward.class).now("usage-api").left()).isEqualTo(400);   // caught up at the start
                });
    }

    @Test
    void storeMemoryKeepsThemInMemoryEvenWithADatabase() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("app.db"));
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.store=memory")
                .withBean(DataSource.class, () -> ds)
                .withBean(Allowance.class, () -> Fixtures.QUIET_SCORES)
                .run(context -> assertThat(context.getBean(AllowanceStore.class)).isInstanceOf(MemoryAllowanceStore.class));
    }

    @Test
    void createTablesFalseLeavesTheTablesToTheAppsMigrations() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + tmp.resolve("flyway.db"));
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.create-tables=false")
                .withBean(DataSource.class, () -> ds)
                .withBean(Allowance.class, () -> Fixtures.QUIET_SCORES)
                .run(context -> assertThat(org.springframework.jdbc.core.simple.JdbcClient.create(ds)
                        .sql("SELECT name FROM sqlite_master WHERE type = 'table' AND name LIKE 'steward%'")
                        .query(String.class).list()).isEmpty());
    }

    @Test
    void withActuatorItsEndpointAndMetricsAreThere() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withBean(Allowance.class, () -> MemoryStoreTest.WITH_USAGE_CHECK)
                .run(context -> {
                    StewardEndpoint endpoint = context.getBean(StewardEndpoint.class);
                    assertThat(endpoint.allowances()).extracting(Steward.Now::resource).containsExactly("usage-api");
                    assertThat(endpoint.allowance("usage-api").left()).isEqualTo(400);
                    assertThat(context).hasSingleBean(StewardMetrics.class);
                });
    }

    @Test
    void catchingUpAtTheStartCanBeTurnedOff() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.catch-up-on-start=false")
                .withBean(Allowance.class, () -> MemoryStoreTest.WITH_USAGE_CHECK)
                .run(context -> assertThat(context.getBean(Steward.class).now("usage-api").left()).isEqualTo(500));   // not asked
    }
}
