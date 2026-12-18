package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Steward's web API (web-api): what each endpoint answers, its errors, its base path, and when it isn't there. */
class StewardWebControllerTest {

    Steward steward;
    StewardWebController controller;

    @BeforeEach
    void start() {
        steward = new Steward(List.of(ActionsByNameTest.SCORES, ActionsByNameTest.ODDS), new MemoryAllowanceStore());
        StewardActions actions = StewardActions.ofDeclared(steward, List.of(ActionsByNameTest.FIXTURES, ActionsByNameTest.SQUADS,
                ActionsByNameTest.HIGHLIGHTS), List.of(Calls.of(ActionsByNameTest.SQUADS,
                () -> List.of(new Calls.Call("Oxford United · squad", null, null, true)))));
        controller = new StewardWebController(steward, actions);
        steward.said("scores-api", 900L, 1000L, null);
    }

    MockMvc mvc() {
        return MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new StewardWebController.Errors()).build();
    }

    @Test
    void balances() throws Exception {
        mvc().perform(get("/allowances")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].resource").value("scores-api"));
        mvc().perform(get("/allowances/scores-api")).andExpect(status().isOk())
                .andExpect(jsonPath("$.remaining").value(900))
                .andExpect(jsonPath("$.limit").value(1000));
    }

    @Test
    void level() throws Exception {
        mvc().perform(get("/allowances/odds-api/level?each=23&low=60&medium=25")).andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("HIGH"))
                .andExpect(jsonPath("$.howMany").value(21));
    }

    @Test
    void confirmations() throws Exception {
        mvc().perform(get("/allowances/actions/squads/confirmation?units=12")).andExpect(status().isOk())
                .andExpect(jsonPath("$.ask").value(false))
                .andExpect(jsonPath("$.why").doesNotExist())                    // as the README's Web API example shows it
                .andExpect(jsonPath("$.choices[0].kind").value("ALL"))
                .andExpect(jsonPath("$.choices[0].units").value(12))
                .andExpect(jsonPath("$.choices[0].cost").value(12))
                .andExpect(jsonPath("$.choices[0].text").value("up to 12 calls · 850 remaining"))
                .andExpect(jsonPath("$.choices[0].parts").isEmpty())               // parts: a plan's, not one action's
                .andExpect(jsonPath("$.usage.limit").value(1000))
                .andExpect(jsonPath("$.usage.reserve").value(50))
                .andExpect(jsonPath("$.usage.remaining").value(900));
        mvc().perform(post("/allowances/confirmation").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"action\":\"fixtures\",\"units\":6},{\"action\":\"squads\",\"units\":10}]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ask").value(false));
        assertThat(steward.balance("scores-api").remaining()).as("nothing spent").isEqualTo(900);
    }

    @Test
    void confirmationsFromCallsLists() throws Exception {
        mvc().perform(get("/allowances/actions/squads/confirmation?calls=all")).andExpect(status().isOk())
                .andExpect(jsonPath("$.choices[0].cost").value(1))
                .andExpect(jsonPath("$.choices[0].text").value("up to 1 call · 850 remaining"));
        mvc().perform(post("/allowances/confirmation").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"action\":\"fixtures\",\"units\":6},{\"action\":\"squads\"}]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.choices[0].cost").value(7));
        mvc().perform(post("/allowances/confirmation").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"action\":\"highlights\"}]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("\"highlights\" has no calls list: give its units"));
    }

    @Test
    void calls() throws Exception {
        mvc().perform(get("/allowances/actions/squads/calls")).andExpect(status().isOk())
                .andExpect(jsonPath("$.due").value(1))
                .andExpect(jsonPath("$.calls[0].label").value("Oxford United · squad"));
    }

    @Test
    void errorsAreProblemDetails() throws Exception {
        mvc().perform(get("/allowances/actions/nothing/confirmation?units=1")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("No action named \"nothing\" is declared"));
        mvc().perform(get("/allowances/nothing")).andExpect(status().isBadRequest());
        mvc().perform(get("/allowances/actions/highlights/calls")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("\"highlights\" has no calls list"));
    }

    @Test
    void anotherBasePath() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).addPlaceholderValue("steward.web.base-path", "/api/allowances")
                .setControllerAdvice(new StewardWebController.Errors()).build();
        mvc.perform(get("/api/allowances")).andExpect(status().isOk());
        mvc.perform(get("/allowances")).andExpect(status().isNotFound());
    }

    @Test
    void onlyInAWebAppAndOnlyWhenOn() {
        WebApplicationContextRunner web = new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.store=memory", "steward.catch-up-on-start=false");
        web.run(context -> assertThat(context).hasSingleBean(StewardWebController.class).hasSingleBean(StewardActions.class));
        web.withPropertyValues("steward.web.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(StewardWebController.class).hasSingleBean(StewardActions.class));
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.store=memory", "steward.catch-up-on-start=false")
                .run(context -> assertThat(context).doesNotHaveBean(StewardWebController.class));
    }

    @Test
    void twoActionsWithOneNameStopTheApp() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(StewardAutoConfiguration.class))
                .withPropertyValues("steward.store=memory", "steward.catch-up-on-start=false")
                .withBean("a", Calls.class, () -> Calls.of(ActionInfo.of("scores-api", "squads", Cost.each(1)), List::of))
                .withBean("b", Calls.class, () -> Calls.of(ActionInfo.of("scores-api", "squads", Cost.each(2)), List::of))
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void anActionClassByNameFromItsFields() throws Exception {
        StewardEndpoints endpoints = new StewardEndpoints(steward, OnActionsApi.rules());
        endpoints.register(OnActionsApi.class, new OnActionsApi.Sdk());
        StewardWebController web = new StewardWebController(steward, StewardActions.of(steward, List.of(), List.of(),
                List.of(OnActionsApi.LiveRefresh.class, OnActionsApi.GameFinished.class)));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(web).setControllerAdvice(new StewardWebController.Errors()).build();
        mvc.perform(get("/allowances/actions/live-refresh/confirmation?game=42&league=PL")).andExpect(status().isOk())
                .andExpect(jsonPath("$.choices[0].text").value("3 calls · fits · 847 to spare"));     // 2 + the stats it sets off
        mvc.perform(get("/allowances/actions/live-refresh/confirmation?game=42")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("live-refresh needs league"));
    }

    @Test
    void anActionsPriceFromItsFields() throws Exception {
        StewardWebController web = new StewardWebController(steward, StewardActions.of(steward, List.of(), List.of(),
                List.of(OnActionsApi.LiveRefresh.class)));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(web).setControllerAdvice(new StewardWebController.Errors()).build();
        mvc.perform(get("/allowances/actions/live-refresh/price?game=42&league=PL&units=3")).andExpect(status().isOk())
                .andExpect(jsonPath("$.cost").value(6)).andExpect(jsonPath("$.text").value("6 calls"));
        mvc.perform(get("/allowances/actions/live-refresh/price?game=42")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("live-refresh needs league"));
    }
}
