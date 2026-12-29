package io.github.clockworkcastle.steward;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.HashMap;
import org.springframework.web.context.request.WebRequest;

/**
 * Steward's web API (Spring Boot), under {@code steward.web.base-path} (default {@code /allowances}): balances, usage level,
 * estimates and calls lists, for an app's pages. Reads and plans only: nothing here calls an API, spends or holds.
 * Off with {@code steward.web.enabled: false}; an app wanting its own format turns it off and calls {@link StewardActions}.
 */
@RestController
@RequestMapping("${steward.web.base-path:/allowances}")
class StewardWebController {

    private final Steward steward;
    private final StewardActions actions;

    public StewardWebController(Steward steward, StewardActions actions) {
        this.steward = steward;
        this.actions = actions;
    }

    @GetMapping
    public List<Steward.Balance> allowances() { return steward.all(); }

    @GetMapping("/{resource}")
    public Steward.Balance allowance(@PathVariable String resource) { return steward.balance(resource); }

    @GetMapping("/{resource}/level")
    public Level level(@PathVariable String resource, @RequestParam long each, @RequestParam long low, @RequestParam long medium) {
        return steward.level(resource, each, Level.Bands.of(low, medium));
    }

    /** An action and units (declared, or a class run that many times), or an action class from its fields as query parameters. */
    @GetMapping("/actions/{action}/estimate")
    public AnswersJson.Estimate estimate(@PathVariable String action, @RequestParam(required = false) Long units,
                             @RequestParam(required = false) String settings,
                             @RequestParam(required = false) String calls,
                             WebRequest request) {
        if (calls != null) {                                // its own calls list (calls=due or calls=all), each at its cost
            if (units != null) {
                throw new IllegalArgumentException(action + ": give its units or its calls, not both");
            }
            return actions.estimate(StewardActions.Ask.of(action).calls(calls)).json();
        }
        if (units == null && actions.isClass(action)) {     // its fields as query parameters (game=42&league=PL)
            Map<String, String> fields = new HashMap<>();
            request.getParameterMap().forEach((name, values) -> fields.put(name, values[0]));
            fields.remove("units");
            fields.remove("settings");
            return actions.estimate(StewardActions.Ask.of(action).fields(fields)).json();
        }
        if (units == null) {
            throw new IllegalArgumentException(action + " needs units");
        }
        return actions.estimate(StewardActions.Ask.of(action).units(units).settings(settings)).json();
    }

    /** What an action costs, worded: an action class from its fields as query parameters, times units (default 1). */
    @GetMapping("/actions/{action}/price")
    public StewardActions.Price price(@PathVariable String action, @RequestParam(defaultValue = "1") long units,
                               WebRequest request) {
        Map<String, String> fields = new HashMap<>();
        request.getParameterMap().forEach((name, values) -> fields.put(name, values[0]));
        fields.remove("units");
        return actions.price(action, units, fields);
    }

    @PostMapping("/estimate")
    public AnswersJson.Estimate estimate(@RequestBody List<StewardActions.Ask> parts) { return actions.estimate(parts).json(); }

    @GetMapping("/actions/{action}/calls")
    public AnswersJson.Breakdown calls(@PathVariable String action) { return AnswersJson.Breakdown.of(actions.calls(action)); }

    /** The web API's errors as Problem Details: only for this controller (first for it), so the app's own handling is unchanged. */
    @RestControllerAdvice(assignableTypes = StewardWebController.class)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    static class Errors {

        @ExceptionHandler(IllegalArgumentException.class)
        ProblemDetail badRequest(IllegalArgumentException e) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        }

        @ExceptionHandler(NoSuchElementException.class)
        ProblemDetail notFound(NoSuchElementException e) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }
}
