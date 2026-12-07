package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A call in pages whose number only the responses say: Steward calls page 1, 2 … while {@code until} is false, up to
 * {@code atMost}, saving and counting each. Until a call's page count is learnt, estimates count {@code atMost}.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Pages {

    /** The page parameter's name. */
    String param();

    /** The most pages Steward calls. */
    int atMost();

    /** SpEL over the page's {@code #response}: true when it was the last, such as {@code "#response.page() >= #response.totalPages()"}. */
    String until();
}
