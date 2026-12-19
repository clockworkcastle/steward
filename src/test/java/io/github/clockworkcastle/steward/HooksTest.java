package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** tidy-surface: what adapters and tests tell Steward is on steward.hooks(), not on Steward itself. */
class HooksTest {

    @Test
    void theApiSaid() {
        Steward steward = Steward.forTests(ForTestsTest.SCORES);
        steward.hooks().said("scores-api", 52L, 1000L, null);
        assertThat(steward.balance("scores-api").remaining()).isEqualTo(52);
    }

    @Test
    void stewardHasNoneOfThem() {
        Set<String> hooks = Set.of("check", "spent", "said", "answered", "refusedByApi", "rateLimited", "pace", "usage",
                "catchUp", "refusals");
        assertThat(Arrays.stream(Steward.class.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers())).map(Method::getName))
                .doesNotContainAnyElementsOf(hooks);
        assertThat(Arrays.stream(Hooks.class.getDeclaredMethods()).map(Method::getName)).containsAll(hooks);
    }

    /** An adapter of the app's own that counts its calls with hooks().spent: under an endpoint, counted once. */
    @Spends("scores-api")
    interface CountingSdk {
        java.util.List<String> fixtures(String league);
    }

    @Test
    void anAdaptersCountIsntCountedAgainByTheEndpointAroundIt() {
        Steward steward = Steward.forTests(ForTestsTest.SCORES);
        StewardEndpoints endpoints = new StewardEndpoints(steward);
        CountingSdk sdk = endpoints.register(CountingSdk.class, league -> {
            steward.hooks().spent("scores-api", 1);                   // the adapter counts its own call
            return java.util.List.of("Arsenal v Leeds");
        });
        sdk.fixtures("PL");
        assertThat(steward.balance("scores-api").remaining()).as("counted once").isEqualTo(999);
        steward.spend("scores-api").run(() -> { steward.hooks().spent("scores-api", 1); return "x"; });
        assertThat(steward.balance("scores-api").remaining()).as("spend() around it: once too").isEqualTo(998);
    }
}
