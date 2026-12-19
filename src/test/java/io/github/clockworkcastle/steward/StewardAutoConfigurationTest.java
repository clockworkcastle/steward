package io.github.clockworkcastle.steward;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.sqlite.SQLiteDataSource;

/** A Spring Boot app gets a Steward by adding the jar: its StewardAllowance beans kept in its database. */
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
                .withBean(StewardAllowance.class, () -> Fixtures.QUIET_SCORES)
                .run(context -> {
                    assertThat(context.getBean(AllowanceStore.class)).isInstanceOf(JdbcAllowanceStore.class);
                    Steward steward = context.getBean(Steward.class);
                    assertThat(steward.all()).extracting(Steward.Balance::resource).containsExactly("scores-api");
                    steward.spent("scores-api", 3);                                     // its table was made
                    assertThat(steward.balance("scores-api").spent()).isEqualTo(3);
                });
    }

    @Test
    void withoutADatabaseItKeepsThemInMemory() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withBean(StewardAllowance.class, () -> MemoryStoreTest.WITH_USAGE_CHECK)
                .run(context -> {
                    assertThat(context.getBean(AllowanceStore.class)).isInstanceOf(MemoryAllowanceStore.class);
                    assertThat(context.getBean(Steward.class).balance("usage-api").remaining()).isEqualTo(400);   // caught up at the start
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
                .withBean(StewardAllowance.class, () -> Fixtures.QUIET_SCORES)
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
                .withBean(StewardAllowance.class, () -> Fixtures.QUIET_SCORES)
                .run(context -> assertThat(org.springframework.jdbc.core.simple.JdbcClient.create(ds)
                        .sql("SELECT name FROM sqlite_master WHERE type = 'table' AND name LIKE 'steward%'")
                        .query(String.class).list()).isEmpty());
    }

    @Test
    void withActuatorItsEndpointAndMetricsAreThere() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withBean(StewardAllowance.class, () -> MemoryStoreTest.WITH_USAGE_CHECK)
                .run(context -> {
                    StewardActuatorEndpoint endpoint = context.getBean(StewardActuatorEndpoint.class);
                    assertThat(endpoint.allowances()).extracting(Steward.Balance::resource).containsExactly("usage-api");
                    assertThat(endpoint.allowance("usage-api").remaining()).isEqualTo(400);
                    assertThat(context).hasSingleBean(StewardMetrics.class);
                });
    }

    @Test
    void anAppsBreakdownBeansAreOnTheEndpoint() {
        ActionInfo squads = ActionInfo.of("usage-api", "squads", Cost.each(1));
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withBean(StewardAllowance.class, () -> MemoryStoreTest.WITH_USAGE_CHECK)
                .withBean(Calls.class, () -> Calls.of(squads, () -> List.of(new Calls.Entry("Oxford United · squad", null, null, true))))
                .run(context -> assertThat(context.getBean(StewardActuatorEndpoint.class).breakdown("usage-api", "squads").cost()).isEqualTo("1 credit"));
    }

    @Test
    void catchingUpAtTheStartCanBeTurnedOff() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.catch-up-on-start=false")
                .withBean(StewardAllowance.class, () -> MemoryStoreTest.WITH_USAGE_CHECK)
                .run(context -> assertThat(context.getBean(Steward.class).balance("usage-api").remaining()).isEqualTo(500));   // not asked
    }

    /**
     * Inside a transaction, Steward uses the transaction's connection, as JdbcClient did: with a pool of one (SQLite's
     * single writer) a second connection would wait for the first forever. This database allows one at a time.
     */
    @Test
    void insideATransactionItUsesTheTransactionsConnection() {
        SQLiteDataSource sqlite = new SQLiteDataSource();
        sqlite.setUrl("jdbc:sqlite:" + tmp.resolve("app.db"));
        DataSource oneAtATime = oneConnectionAtATime(sqlite);
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withBean(DataSource.class, () -> oneAtATime)
                .withBean(DataSourceTransactionManager.class, () -> new DataSourceTransactionManager(oneAtATime))
                .withBean(StewardAllowance.class, () -> Fixtures.QUIET_SCORES)
                .run(context -> {
                    Steward steward = context.getBean(Steward.class);
                    new TransactionTemplate(context.getBean(DataSourceTransactionManager.class))
                            .executeWithoutResult(tx -> steward.spent("scores-api", 3));   // the transaction holds the one
                    assertThat(steward.balance("scores-api").spent()).isEqualTo(3);
                });
    }

    /** A DataSource that refuses a second connection while one is open, as a pool of one would wait. */
    static DataSource oneConnectionAtATime(DataSource real) {
        AtomicInteger open = new AtomicInteger();
        return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
                (proxy, method, args) -> {
                    if (!method.getName().equals("getConnection")) {
                        return method.invoke(real, args);
                    }
                    if (open.get() > 0) {
                        throw new SQLException("a second connection while one is open");
                    }
                    Connection c = (Connection) method.invoke(real, args);
                    open.incrementAndGet();
                    return Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[] { Connection.class },
                            (p, m, a) -> {
                                if (m.getName().equals("close") && !c.isClosed()) {
                                    open.decrementAndGet();
                                }
                                return m.invoke(c, a);
                            });
                });
    }
}
