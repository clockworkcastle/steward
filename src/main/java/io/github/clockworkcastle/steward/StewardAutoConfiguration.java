package io.github.clockworkcastle.steward;

import javax.sql.DataSource;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * A Spring Boot app gets a Steward by adding the jar: it keeps the app's Allowance beans, in the app's database (its
 * JdbcClient, else one on its DataSource), making its table there if it isn't. An app's own beans win.
 */
@AutoConfiguration
public class StewardAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AllowanceRepository allowanceRepository(ObjectProvider<JdbcClient> jdbc, ObjectProvider<DataSource> data) {
        AllowanceRepository saved = new AllowanceRepository(jdbc.getIfAvailable(() -> JdbcClient.create(data.getObject())));
        saved.createTable();
        return saved;
    }

    @Bean
    @ConditionalOnMissingBean
    public Steward steward(ObjectProvider<Allowance> allowances, AllowanceRepository saved) {
        return new Steward(allowances.orderedStream().toList(), saved);
    }
}
