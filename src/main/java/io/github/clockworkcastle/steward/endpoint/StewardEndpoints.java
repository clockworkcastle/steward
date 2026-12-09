package io.github.clockworkcastle.steward.endpoint;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * An interface of an API's calls that the app implements itself (through a vendor's SDK, or Java's HttpClient): each
 * method is an endpoint, read as an HTTP interface's are ({@code @Cost}, {@code @StaleAfter}, {@code @SaveWith}...),
 * its calls spending this allowance. In Spring Boot, a bean implementing it is wrapped; elsewhere,
 * {@code endpoints.register(ScoresCalls.class, new SdkScoresCalls(sdk), "scores-api")}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface StewardEndpoints {

    /** The allowance its calls spend: "scores-api". */
    String value();
}
