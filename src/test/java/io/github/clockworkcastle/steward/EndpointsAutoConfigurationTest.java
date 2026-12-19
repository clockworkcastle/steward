package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.support.RestClientHttpServiceGroupConfigurer;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.registry.ImportHttpServices;

/** In Spring Boot: an HTTP service group named like an allowance is counted for it, and its client's calls saved and logged. */
class EndpointsAutoConfigurationTest {

    /** A group with no allowance of its name: left alone. */
    public interface MapsApi {
        @GetExchange("/route")
        String route();
    }

    static final Map<String, MockRestServiceServer> SERVERS = new ConcurrentHashMap<>();

    @Configuration(proxyBeanMethods = false)
    @ImportHttpServices(group = "scores-api", types = ScoresApi.class)
    @ImportHttpServices(group = "maps-api", types = MapsApi.class)
    static class App {

        @Bean
        ScoresApi.Store store() {
            return new ScoresApi.Store();
        }

        @Bean
        ScoresApi.Settings settings(ScoresApi.Store store) {
            return new ScoresApi.Settings(store);
        }

        @Bean
        RestClientHttpServiceGroupConfigurer testServers() {
            return groups -> groups.forEachClient((group, builder) -> {
                builder.baseUrl("https://" + group.name() + ".test");
                SERVERS.put(group.name(), MockRestServiceServer.bindTo(builder).build());
            });
        }
    }

    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
            .withUserConfiguration(App.class)
            .withPropertyValues("steward.store=memory", "steward.catch-up-on-start=false",
                    "steward.allowances.scores-api.limit=950", "steward.allowances.scores-api.period=day",
                    "steward.allowances.scores-api.fetch[0].path=/fixtures/**",
                    "steward.allowances.scores-api.fetch[0].stale-after=6h");

    @Test
    void aGroupNamedLikeAnAllowanceIsItsEndpoints() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            SERVERS.get("scores-api").expect(requestTo("https://scores-api.test/fixtures/PL"))
                    .andRespond(withSuccess("[\"Arsenal v Leeds\"]", MediaType.APPLICATION_JSON));
            context.getBean(ScoresApi.class).fixtures("PL");
            Steward steward = context.getBean(Steward.class);
            StewardEndpoints endpoints = context.getBean(StewardEndpoints.class);
            assertThat(steward.balance("scores-api").spent()).as("counted").isEqualTo(1);
            assertThat(context.getBean(ScoresApi.Store.class).saved).as("saved").containsKey("PL");
            assertThat(steward.plan().add(endpoints.calls(ScoresApi::fixtures)).due()).as("logged: PL isn't due")
                    .extracting(c -> c.args().arg("league")).containsExactly("ELC", "FAC");
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class SdkApp {
        @Bean
        ScoresCalls scoresCalls() {
            return new ScoresCalls.Sdk();                  // the app's own class, for an interface marked @Spends
        }
    }

    @Test
    void aBeanTheAppWroteForAnApisCallsIsWrapped() {
        runner.withUserConfiguration(SdkApp.class).run(context -> {
            assertThat(context).hasNotFailed();
            ScoresCalls calls = context.getBean(ScoresCalls.class);
            assertThat(java.lang.reflect.Proxy.isProxyClass(calls.getClass())).as("Steward's").isTrue();
            calls.fixtures("PL");
            assertThat(context.getBean(Steward.class).balance("scores-api").spent()).as("counted").isEqualTo(1);
            assertThat(context.getBean(ScoresApi.Store.class).saved).as("saved").containsKey("PL");
        });
    }

    static final HttpScoresCalls.Api HTTP_API = new HttpScoresCalls.Api(null);   // says nothing: Steward counts

    @AfterAll
    static void stopTheApi() {
        HTTP_API.close();
    }

    @Configuration(proxyBeanMethods = false)
    static class HttpClientApp {
        @Bean
        ScoresCalls scoresCalls(Steward steward) {          // the docs' Java HttpClient way, as a bean
            java.net.http.HttpClient http = new AllowanceHttpClient(java.net.http.HttpClient.newHttpClient(), steward, "scores-api", 1);
            return new HttpScoresCalls(http, HTTP_API.url());
        }
    }

    @Test
    void aBeanSendingThroughAJavaHttpClientIsWrappedAndCountedOnce() {
        runner.withUserConfiguration(HttpClientApp.class).run(context -> {
            assertThat(context).hasNotFailed();
            int before = HTTP_API.requests.get();
            ScoresCalls calls = context.getBean(ScoresCalls.class);
            assertThat(java.lang.reflect.Proxy.isProxyClass(calls.getClass())).as("Steward's").isTrue();
            assertThat(calls.fixtures("PL")).containsExactly("PL game");
            assertThat(HTTP_API.requests.get() - before).as("sent once").isEqualTo(1);
            assertThat(context.getBean(Steward.class).balance("scores-api").spent()).as("counted once").isEqualTo(1);
            assertThat(context.getBean(ScoresApi.Store.class).saved).as("saved").containsKey("PL");
        });
    }

    @Test
    void aGroupWithNoAllowanceIsLeftAlone() {
        runner.run(context -> {
            SERVERS.get("maps-api").expect(requestTo("https://maps-api.test/route"))
                    .andRespond(withSuccess("\"A to B\"", MediaType.APPLICATION_JSON));
            context.getBean(MapsApi.class).route();
            assertThat(context.getBean(Steward.class).all()).extracting(Steward.Balance::resource).containsExactly("scores-api");
        });
    }

    @Test
    void aStaleAfterRuleThatIsntADurationStopsTheStart() {
        runner.withPropertyValues("steward.allowances.scores-api.fetch[0].stale-after=often").run(context ->
                assertThat(context).getFailure().rootCause().hasMessageContaining("stale-after is a duration (6h, 30m, 1d) or forever, not often"));
    }
}
