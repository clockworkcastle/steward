package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Modifier;
import java.util.List;

import org.junit.jupiter.api.Test;

/** What an app implements or injects carries Steward's name, so it can't clash with another library's (no import aliases in Java). */
class NamesTest {

    @Test
    void whatAnAppImplementsOrInjectsCarriesStewardsName() {
        assertThat(List.of(Steward.class, StewardAction.class, StewardAllowance.class, StewardEndpoints.class,
                StewardActions.class, StewardMetrics.class))   // StewardMetrics: an app without Spring Boot binds it itself
                .allSatisfy(c -> assertThat(Modifier.isPublic(c.getModifiers())).as(c.getSimpleName()).isTrue());
        for (String plain : List.of("Action", "Allowance", "Endpoints", "Actions", "StewardEndpoint")) {
            assertThatThrownBy(() -> Class.forName("io.github.clockworkcastle.steward." + plain))
                    .as(plain + " is gone").isInstanceOf(ClassNotFoundException.class);
        }
    }
}
