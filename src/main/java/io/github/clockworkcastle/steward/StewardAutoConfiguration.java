package io.github.clockworkcastle.steward;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationListener;
import java.util.Arrays;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.PayloadApplicationEvent;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.support.RestClientHttpServiceGroupConfigurer;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A Spring Boot app gets a Steward by adding the jar: it keeps the app's StewardAllowance beans, and any allowances under
 * {@code steward.allowances} in its configuration, in the app's database (its
 * JdbcClient, else one on its DataSource, making its table there), or in memory when there's no database or
 * {@code steward.store: memory}. {@code steward.create-tables: false} leaves making the tables to the app's own
 * migrations (Flyway, Liquibase). Kept in memory, it catches up from the APIs' usage checks once the app has started.
 * An app's own beans win.
 */
@AutoConfiguration
public class StewardAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AllowanceStore allowanceStore(Environment env, ObjectProvider<DataSource> data) {
        String store = env.getProperty("steward.store", "auto");
        boolean database = switch (store) {
            case "database" -> true;
            case "memory" -> false;
            case "auto" -> data.getIfAvailable() != null;
            default -> throw new IllegalStateException("steward.store is database, memory or auto, not " + store);
        };
        if (!database) {
            return new MemoryAllowanceStore();
        }
        JdbcAllowanceStore saved = new JdbcAllowanceStore(InTransactions.wrap(data.getObject()));
        if (env.getProperty("steward.create-tables", Boolean.class, true)) {    // false: the app's migrations make them
            saved.createTable();
        }
        return saved;
    }

    /**
     * Inside a Spring transaction, Steward uses the transaction's connection rather than asking the pool for another, as
     * JdbcClient did: with one connection (SQLite's single writer), a second would wait for the first forever.
     */
    static final class InTransactions {

        private static final boolean SPRING_JDBC =
                ClassUtils.isPresent("org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy", null);

        static DataSource wrap(DataSource data) {
            return SPRING_JDBC ? TxProxy.of(data) : data;
        }

        private static final class TxProxy {   // only loaded when spring-jdbc is there
            static DataSource of(DataSource data) {
                return data instanceof TransactionAwareDataSourceProxy
                        ? data : new TransactionAwareDataSourceProxy(data);
            }
        }
    }

    @Bean
    @ConditionalOnMissingBean
    public Steward steward(ObjectProvider<StewardAllowance> allowances, AllowanceStore saved, Environment env) {
        List<StewardAllowance> all = new ArrayList<>(allowances.orderedStream().toList());
        all.addAll(ConfiguredAllowance.from(env));      // steward.allowances.*: a name declared twice stops the start
        return new Steward(all, saved);
    }

    /** Makes &#64;Spends work on the app's beans. */
    @Bean
    @ConditionalOnMissingBean
    public static SpendsPostProcessor stewardSpends(ObjectProvider<Steward> steward) {
        return new SpendsPostProcessor(steward);
    }

    /** Steward's numbers as meters, in an app with Micrometer (Spring Boot binds them to its registry). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "io.micrometer.core.instrument.binder.MeterBinder")
    static class Metrics {

        @Bean
        @ConditionalOnMissingBean
        StewardMetrics stewardMetrics(Steward steward) {
            return new StewardMetrics(steward);
        }
    }

    /** A refused call answers 503 with its reason and a Retry-After, in a web app (the app's own handler wins). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication
    @ConditionalOnClass(name = "org.springframework.http.ProblemDetail")
    static class Web {

        @Bean
        @ConditionalOnMissingBean
        RefusedAdvice stewardRefusedAdvice() {
            return new RefusedAdvice();
        }
    }

    /** Who each request's calls are for, from the signed-in user (pooled allowances): off unless switched on. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = "jakarta.servlet.Filter")
    @ConditionalOnProperty(name = "steward.pooled.user-from-principal", havingValue = "true")
    static class Users {

        @Bean
        @ConditionalOnMissingBean
        StewardUserFilter stewardUserFilter() {
            return new StewardUserFilter();
        }
    }

    /**
     * StewardEndpoints (0.12), in an app with Spring's HTTP service clients: each HTTP service group named like an allowance
     * is counted for it, its interfaces' clients are Steward's (calls saved and logged), and every endpoint is checked
     * once the app's beans are ready.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = {"org.springframework.web.client.support.RestClientHttpServiceGroupConfigurer",
            "org.springframework.transaction.support.TransactionOperations"})
    static class HttpEndpoints {

        @Bean
        @ConditionalOnMissingBean
        StewardEndpoints stewardEndpoints(Steward steward, BeanFactory beans,
                                   ObjectProvider<PlatformTransactionManager> transactions,
                                   ObjectProvider<StalenessPolicy> policy, ObjectProvider<CallNames> names) {
            var tm = transactions.getIfUnique();
            StewardEndpoints e = new StewardEndpoints(steward, type -> {          // a rule class: its bean, else one built with its dependencies
                Object bean = beans.getBeanProvider(type).getIfUnique();
                return bean != null || !(beans instanceof AutowireCapableBeanFactory f)
                        ? bean : f.createBean(type);
            },
                    tm == null ? TransactionOperations.withoutTransaction()
                            : new TransactionTemplate(tm));
            policy.ifAvailable(e::use);
            names.ifAvailable(e::useNames);
            return e;
        }

        @Bean
        RestClientHttpServiceGroupConfigurer stewardHttpServiceGroups(ObjectProvider<StewardEndpoints> endpoints) {
            return groups -> groups.forEachClient((group, builder) ->
                    EndpointGroups.configure(endpoints.getObject(), group.name(), group.httpServiceTypes(), builder));
        }

        @Bean
        static BeanPostProcessor stewardEndpointClients(ObjectProvider<StewardEndpoints> endpoints) {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String name) {
                    if (Arrays.stream(bean.getClass().getInterfaces())
                            .anyMatch(i -> i.isAnnotationPresent(Spends.class))) {
                        return endpoints.getObject().wrapCalls(bean);       // a class the app wrote for an API's calls
                    }
                    if (!Proxy.isProxyClass(bean.getClass())
                            || Arrays.stream(bean.getClass().getInterfaces()).noneMatch(Endpoint::isApi)) {
                        return bean;
                    }
                    return endpoints.getObject().wrapIfEndpoint(bean);
                }
            };
        }

        @Bean
        SmartInitializingSingleton stewardEndpointChecks(ObjectProvider<StewardEndpoints> endpoints) {
            return () -> endpoints.getObject().check();
        }
    }

    /** /actuator/steward, in an app with Spring Boot Actuator (the app decides whether to expose it). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.boot.actuate.endpoint.annotation.Endpoint")
    static class Actuator {

        @Bean
        @ConditionalOnMissingBean
        StewardActuatorEndpoint stewardEndpoint(Steward steward, StewardActions actions) {
            return new StewardActuatorEndpoint(steward, actions);
        }
    }

    /** The app's action classes and Calls beans by name (two with one name fail at start): for the web API and the Actuator endpoint. */
    @Bean
    @ConditionalOnMissingBean
    public StewardActions stewardActions(Steward steward, ObjectProvider<Calls> calls, BeanFactory beans) {
        return StewardActions.of(steward, calls.orderedStream().toList(), actionClasses(beans));
    }

    /** The app's action classes (StewardAction), found in its packages, for the web API by name. */
    @SuppressWarnings("unchecked")
    static List<Class<? extends StewardAction>> actionClasses(BeanFactory beans) {
        List<Class<? extends StewardAction>> found = new ArrayList<>();
        if (!AutoConfigurationPackages.has(beans)) {
            return found;
        }
        var scan = new ClassPathScanningCandidateComponentProvider(false);
        scan.addIncludeFilter(new AssignableTypeFilter(StewardAction.class));
        for (String pkg : AutoConfigurationPackages.get(beans)) {
            for (var candidate : scan.findCandidateComponents(pkg)) {
                found.add((Class<? extends StewardAction>) ClassUtils.resolveClassName(candidate.getBeanClassName(), null));
            }
        }
        return found;
    }

    /** An action published as a Spring event (publisher.publishEvent(new GameFinished(…))) is published to Steward too. */
    @Bean
    public ApplicationListener<ApplicationEvent> stewardActionEvents(Steward steward) {
        return event -> {
            Object payload = event instanceof PayloadApplicationEvent<?> p ? p.getPayload() : event;
            if (payload instanceof StewardAction action) {
                steward.publish(action);
            }
        };
    }

    /**
     * Steward's web API, in a servlet web app with Spring MVC, under {@code steward.web.base-path} (default
     * {@code /allowances}). Off with {@code steward.web.enabled: false}.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = "org.springframework.web.servlet.DispatcherServlet")
    @ConditionalOnProperty(name = "steward.web.enabled", havingValue = "true", matchIfMissing = true)
    static class WebApi {

        @Bean
        @ConditionalOnMissingBean
        StewardWebController stewardWebController(Steward steward, StewardActions actions) {
            return new StewardWebController(steward, actions);
        }

        @Bean
        StewardWebController.Errors stewardWebErrors() {
            return new StewardWebController.Errors();
        }
    }

    /**
     * Once every bean's ready: catch up what memory doesn't know from the providers' usage checks. Off with
     * {@code steward.catch-up-on-start: false} (e.g. in tests, so no real API is called).
     */
    @Bean
    @ConditionalOnProperty(name = "steward.catch-up-on-start", havingValue = "true", matchIfMissing = true)
    public SmartInitializingSingleton stewardCatchUp(Steward steward) {
        return steward::catchUp;
    }
}
