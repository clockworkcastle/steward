package io.github.clockworkcastle.steward;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** tidy-surface: answers have no public constructors, and their JSON records keep every field, by the same names. */
class AnswersJsonTest {

    @Test
    void noPublicConstructors() {
        for (Class<?> c : List.of(Estimate.class, Calls.Breakdown.class, Calls.Line.class)) {
            assertThat(Arrays.stream(c.getDeclaredConstructors()).map(Constructor::getModifiers).filter(Modifier::isPublic))
                    .as(c.getSimpleName()).isEmpty();
        }
    }

    @Test
    void theJsonKeepsEveryField() {
        same(Estimate.class, AnswersJson.Estimate.class);
        same(Calls.Breakdown.class, AnswersJson.Breakdown.class);
        same(Calls.Line.class, AnswersJson.Line.class);
    }

    private static void same(Class<?> answer, Class<?> json) {
        List<String> fields = Arrays.stream(json.getRecordComponents()).map(RecordComponent::getName).toList();
        List<String> accessors = Arrays.stream(answer.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers()) && m.getParameterCount() == 0 && !Modifier.isStatic(m.getModifiers()))
                .map(Method::getName).filter(n -> !List.of("hashCode", "toString").contains(n)).toList();
        assertThat(fields).as(json.getSimpleName() + " has every field of " + answer.getSimpleName()).containsExactlyInAnyOrderElementsOf(accessors);
        assertThat(json.getSimpleName()).isEqualTo(answer.getSimpleName());
    }
}
