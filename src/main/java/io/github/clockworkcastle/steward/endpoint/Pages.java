package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A call in pages whose number only the responses say: Steward calls page 1, 2 … until {@code until} says it was the
 * last, up to {@code atMost}, saving and counting each. Estimates count what {@code expect} says for the call, else
 * what Steward has learnt, else {@code atMost} ("up to").
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Pages {
    /** The page parameter's name. */
    String param();
    /** The most pages Steward calls. */
    int atMost();
    /** The class that says whether a page was the last. */
    @SuppressWarnings("rawtypes")
    Class<? extends LastPage> until();
    /** The class that says how many pages a call is expected to take (default: none; learnt, else atMost). */
    @SuppressWarnings("rawtypes")
    Class<? extends ExpectedPages> expect() default ExpectedPages.None.class;

    /** How many items a full page holds, for {@link LastPage.WhenShort} (0: not said). */
    int size() default 0;
}
