package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Which answers an API charges for, when its headers don't say: errors and empty answers can be free. */
class ChargesTest {

    static Allowance charging(Charges charges) {
        return new Allowance() {
            public String resource() { return "trains-api"; }
            public String label() { return "Example Trains API"; }
            public long limit() { return 1000; }
            public Period period() { return Period.DAY; }
            public Charges charges() { return charges; }
        };
    }

    /** Three answers through the guard (an error, an empty one, one with data): what was counted. */
    static long spentOn(Charges charges) {
        Steward steward = new Steward(List.of(charging(charges)), new MemoryAllowanceStore(),
                Clock.fixed(ActionsTest.TEN_AM, ZoneOffset.UTC));
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new StewardGuard(steward, "trains-api", 1));
        MockRestServiceServer resource = MockRestServiceServer.bindTo(builder).build();
        RestClient trains = builder.build();
        resource.expect(ExpectedCount.once(), requestTo("http://trains/departures")).andRespond(withServerError());
        resource.expect(ExpectedCount.once(), requestTo("http://trains/departures")).andRespond(withNoContent());
        resource.expect(ExpectedCount.once(), requestTo("http://trains/departures")).andRespond(withSuccess("[{}]", MediaType.APPLICATION_JSON));
        for (int i = 0; i < 3; i++) {
            try {
                trains.get().uri("http://trains/departures").retrieve().toBodilessEntity();
            } catch (RuntimeException error) {
                // the 500
            }
        }
        resource.verify();
        return steward.now("trains-api").spent();
    }

    @Test
    void whatsCountedDependsOnWhatTheApiChargesFor() {
        assertThat(spentOn(Charges.ALWAYS)).isEqualTo(3);
        assertThat(spentOn(Charges.NOT_FOR_ERRORS)).isEqualTo(2);
        assertThat(spentOn(Charges.NOT_FOR_EMPTY)).isEqualTo(2);
        assertThat(spentOn(Charges.ONLY_WITH_DATA)).isEqualTo(1);
    }

    @Test
    void byHandTheCostCanComeFromTheAnswer() {
        Steward steward = new Steward(List.of(charging(Charges.ALWAYS)), new MemoryAllowanceStore(),
                Clock.fixed(ActionsTest.TEN_AM, ZoneOffset.UTC));
        List<String> none = steward.spend("trains-api", 1, List::<String>of, trains -> trains.isEmpty() ? 0 : 1);
        List<String> some = steward.spend("trains-api", 1, () -> List.of("10:04 to Leeds"), trains -> trains.isEmpty() ? 0 : 1);
        assertThat(none).isEmpty();
        assertThat(some).hasSize(1);
        assertThat(steward.now("trains-api").spent()).isEqualTo(1);
    }
}
