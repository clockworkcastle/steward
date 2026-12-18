package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** A refused call in a web app: 503, the reason as a Problem Detail, and when it could go, with no code in the app. */
class RefusedTest {

    /** 500 credits a month, nothing kept spare. */
    static final StewardAllowance CREDITS = new StewardAllowance() {
        public String resource() { return "credit-api"; }
        public String label() { return "Example Credits API"; }
        public String unit() { return "credits"; }
        public long limit() { return 500; }
        public Period period() { return Period.DAY; }
    };

    @RestController
    static class Fixtures {
        final Steward steward;

        Fixtures(Steward steward) {
            this.steward = steward;
        }

        @GetMapping("/fixtures")
        String fixtures() {
            steward.check("credit-api", 5);
            return "{}";
        }
    }

    Steward at11pm() {
        Steward steward = new Steward(List.of(CREDITS), new MemoryAllowanceStore(),
                Clock.fixed(Instant.parse("2026-12-04T23:00:00Z"), ZoneOffset.UTC));
        steward.said("credit-api", 3L, null, null);
        return steward;
    }

    @Test
    void aRefusedCallAnswers503WithTheReasonAndRetryAfter() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new Fixtures(at11pm())).setControllerAdvice(new RefusedAdvice()).build();

        mvc.perform(get("/fixtures"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "3600"))                        // the reset at midnight UTC
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.detail").value("5 credits needed, 3 remaining until it resets"));
    }

    @RestControllerAdvice
    static class AppsOwn {
        @ExceptionHandler(IllegalStateException.class)
        ResponseEntity<String> busy(IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(e.getMessage());
        }
    }

    @Test
    void anAppsOwnHandlerWins() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new Fixtures(at11pm()))
                .setControllerAdvice(new AppsOwn(), new RefusedAdvice()).build();

        mvc.perform(get("/fixtures")).andExpect(status().isTooManyRequests());
    }

    @Test
    void itsMessageIsThePlainReason() {
        Steward steward = at11pm();
        assertThatThrownBy(() -> steward.check("credit-api", 5)).isInstanceOfSatisfying(Steward.Refused.class, refused -> {
            assertThat(refused.getMessage()).isEqualTo("5 credits needed, 3 remaining until it resets");
            assertThat(refused.retryAfter()).hasHours(1);
        });
    }

    @Test
    void onlyWebAppsGetIt() {
        new WebApplicationContextRunner().withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.store=memory", "steward.catch-up-on-start=false")
                .run(context -> assertThat(context).hasSingleBean(RefusedAdvice.class));
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.store=memory", "steward.catch-up-on-start=false")
                .run(context -> assertThat(context).doesNotHaveBean(RefusedAdvice.class));
    }

    @Test
    void userFromPrincipalAsTheDocsShowIt() {                 // Pooled Allowances: steward.pooled.user-from-principal
        new WebApplicationContextRunner().withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.store=memory", "steward.catch-up-on-start=false",
                        "steward.pooled.user-from-principal=true")
                .run(context -> assertThat(context).hasSingleBean(StewardUserFilter.class));
        new WebApplicationContextRunner().withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.store=memory", "steward.catch-up-on-start=false")
                .run(context -> assertThat(context).doesNotHaveBean(StewardUserFilter.class));
    }
}
