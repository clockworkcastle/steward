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

/**
 * Steward's web API (Spring Boot), under {@code steward.web.base-path} (default {@code /steward}): balances, usage level,
 * confirmations and calls lists, for an app's pages. Reads and plans only: nothing here calls an API, spends or holds.
 * Off with {@code steward.web.enabled: false}; an app wanting its own format turns it off and calls {@link Actions}.
 */
@RestController
@RequestMapping("${steward.web.base-path:/steward}")
public class StewardWebController {

    private final Steward steward;
    private final Actions actions;

    public StewardWebController(Steward steward, Actions actions) {
        this.steward = steward;
        this.actions = actions;
    }

    @GetMapping("/allowances")
    public List<Steward.Balance> allowances() { return steward.all(); }

    @GetMapping("/allowances/{resource}")
    public Steward.Balance allowance(@PathVariable String resource) { return steward.balance(resource); }

    @GetMapping("/allowances/{resource}/level")
    public Level level(@PathVariable String resource, @RequestParam long each, @RequestParam long low, @RequestParam long medium) {
        return steward.level(resource, each, Level.Bands.of(low, medium));
    }

    /** A declared action and units, or an action class ("live-refresh") from its fields as query parameters. */
    @GetMapping("/actions/{action}/confirmation")
    public Confirmation confirmation(@PathVariable String action, @RequestParam(required = false) Long units,
                                     @RequestParam(required = false) String settings,
                                     org.springframework.web.context.request.WebRequest request) {
        if (actions.isClass(action)) {                       // its fields as query parameters (game=42&league=PL)
            Map<String, String> fields = new java.util.HashMap<>();
            request.getParameterMap().forEach((name, values) -> fields.put(name, values[0]));
            fields.remove("units");
            fields.remove("settings");
            return actions.confirmation(action, fields);
        }
        if (units == null) {
            throw new IllegalArgumentException(action + " needs units");
        }
        return actions.confirmation(action, units, settings);
    }

    @PostMapping("/confirmation")
    public Confirmation confirmation(@RequestBody List<Confirmation.Part> parts) { return actions.confirmation(parts); }

    @GetMapping("/actions/{action}/calls")
    public Calls.Answer calls(@PathVariable String action) { return actions.calls(action); }

    /** The web API's errors as Problem Details: only for this controller (first for it), so the app's own handling is unchanged. */
    @RestControllerAdvice(assignableTypes = StewardWebController.class)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public static class Errors {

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
