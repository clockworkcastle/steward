package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import io.github.clockworkcastle.steward.endpoint.LastPage;
import io.github.clockworkcastle.steward.endpoint.Pages;

/** clearer-endpoints: page rules given the call, and Steward's own LastPage.WhenEmpty and WhenShort. */
class PageRulesTest {

    interface PagedApi {
        @GetExchange("/named/{league}")
        @Pages(param = "page", atMost = 5, until = ByName.class)
        List<String> named(@PathVariable String league, @RequestParam int page);

        @GetExchange("/short/{league}")
        @Pages(param = "page", atMost = 5, size = 100, until = LastPage.WhenShort.class)
        List<String> shortPages(@PathVariable String league, @RequestParam int page);

        @GetExchange("/empty/{league}")
        @Pages(param = "page", atMost = 5, until = LastPage.WhenEmpty.class)
        Map<String, Object> empty(@PathVariable String league, @RequestParam int page);
    }

    interface NoSize {
        @GetExchange("/short/{league}")
        @Pages(param = "page", atMost = 5, until = LastPage.WhenShort.class)
        List<String> shortPages(@PathVariable String league, @RequestParam int page);
    }

    /** Takes the call itself: no record copying the method's parameters. */
    static final class ByName implements LastPage<List<String>, StewardEndpoints.Args> {
        static final List<String> SEEN = Collections.synchronizedList(new ArrayList<>());

        public boolean last(List<String> page, StewardEndpoints.Args call) {
            SEEN.add(call.text("league"));
            return true;
        }
    }

    Steward steward;
    StewardEndpoints endpoints;
    MockRestServiceServer server;
    RestClient client;

    @BeforeEach
    void open() {
        steward = Steward.forTests(EndpointsTest.SCORES);
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.test");
        server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        builder.requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1));
        client = builder.build();
        endpoints = new StewardEndpoints(steward);
        ByName.SEEN.clear();
    }

    <T> T register(Class<T> type) {
        return endpoints.register(type, HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client)).build().createClient(type), "scores-api");
    }

    void page(String path, int page, String json) {
        server.expect(ExpectedCount.once(), requestTo("https://api.test" + path + "?page=" + page))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    static String items(int n) {
        return "[" + String.join(",", Collections.nCopies(n, "\"x\"")) + "]";
    }

    @Test
    void aRuleCanTakeTheCall() {
        register(PagedApi.class);
        page("/named/PL", 1, "[\"a\"]");
        endpoints.call(PagedApi::named, "PL", 1).fetchIfDue();
        assertThat(ByName.SEEN).containsExactly("PL");
        server.verify();
    }

    @Test
    void aShortPageIsTheLast() {
        register(PagedApi.class);
        page("/short/PL", 1, items(100));
        page("/short/PL", 2, items(100));
        page("/short/PL", 3, items(37));
        long before = steward.balance("scores-api").remaining();
        endpoints.call(PagedApi::shortPages, "PL", 1).fetchIfDue();
        server.verify();                                                     // pages 1, 2 and 3; not 4
        assertThat(before - steward.balance("scores-api").remaining()).isEqualTo(3);
    }

    @Test
    void anEmptyPageIsTheLast() {
        register(PagedApi.class);
        page("/empty/PL", 1, "{\"data\":[1,2],\"pagination\":{\"hasMore\":true}}");
        page("/empty/PL", 2, "{\"data\":[],\"pagination\":{\"hasMore\":false}}");
        endpoints.call(PagedApi::empty, "PL", 1).fetchIfDue();
        server.verify();
    }

    @Test
    void whenShortNeedsTheSize() {
        assertThatThrownBy(() -> register(NoSize.class))
                .hasMessage("NoSize.shortPages: @Pages until LastPage.WhenShort needs size: how many items a full page holds");
    }

    @Test
    void itemsAreFoundInAListAMapOrARecord() {
        record Page(String next, List<String> results) { }
        assertThat(LastPage.items(List.of(1, 2, 3))).isEqualTo(3);
        assertThat(LastPage.items(Map.of("data", List.of(1, 2)))).isEqualTo(2);
        assertThat(LastPage.items(new Page("p2", List.of("a")))).isEqualTo(1);
        assertThat(LastPage.items(null)).isZero();
    }
}
