package io.github.clockworkcastle.steward;

import javax.sql.DataSource;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * A Spring Boot app gets a Steward by adding the jar: it keeps the app's Allowance beans in the app's database (its
 * JdbcClient, else one on its DataSource, making its table there), or in memory when there's no database or
 * {@code steward.store: memory}. {@code steward.create-tables: false} leaves making the tables to the app's own
 * migrations (Flyway, Liquibase). Kept in memory, it catches up from the APIs' usage checks once the app has started.
 * An app's own beans win.
 */
@AutoConfiguration
public class StewardAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AllowanceStore allowanceStore(Environment env, ObjectProvider<JdbcClient> jdbc, ObjectProvider<DataSource> data) {
        String store = env.getProperty("steward.store", "auto");
        boolean database = switch (store) {
            case "database" -> true;
            case "memory" -> false;
            case "auto" -> jdbc.getIfAvailable() != null || data.getIfAvailable() != null;
            default -> throw new IllegalStateException("steward.store is database, memory or auto, not " + store);
        };
        if (!database) {
            return new MemoryAllowanceStore();
        }
        AllowanceRepository saved = new AllowanceRepository(jdbc.getIfAvailable(() -> JdbcClient.create(data.getObject())));
        if (env.getProperty("steward.create-tables", Boolean.class, true)) {    // false: the app's migrations make them
            saved.createTable();
        }
        return saved;
    }

    @Bean
    @ConditionalOnMissingBean
    public Steward steward(ObjectProvider<Allowance> allowances, AllowanceStore saved) {
        return new Steward(allowances.orderedStream().toList(), saved);
    }

    /** Once every bean's ready: catch up what memory doesn't know from the APIs' usage checks. */
    @Bean
    public SmartInitializingSingleton stewardCatchUp(Steward steward) {
        return steward::catchUp;
    }
}
