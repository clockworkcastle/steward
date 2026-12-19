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
}
