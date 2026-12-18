## Context

Spring can create beans of package-private classes (auto-configuration `@Bean` methods return them, and component
classes are instantiated by reflection), and request mappings work on package-private controllers in the same way,
as long as the class isn't `final` where proxying is needed. Actuator endpoints are discovered by annotation.

## Goals / Non-Goals

**Goals:** fewer public types and overloads, the same names everywhere (priority). **Non-Goals:** any behaviour change.

## Decisions

1. **Visibility is changed one class at a time, kept only if the Spring tests pass** (`StewardAutoConfigurationTest`,
   `StewardWebControllerTest`, `MetricsTest`, `SpendsTest`, `EndpointsAutoConfigurationTest` and the apps' builds).
   A class Spring needs public stays public and the reason goes in the tasks.
2. **`StewardAutoConfiguration` stays public**: `@SpringBootApplication(exclude = StewardAutoConfiguration.class)` is
   how an app turns Steward off. **`AllowanceProperties` stays public**: configuration binding and its metadata.
3. **`.priority(p)`** replaces `.importance(p)` on `CallBuilder`, matching `@Priority` and `Steward.at(priority, …)`.

## Risks / Trade-offs

- [A test or app named one of the hidden classes] → the build says so; Steward's own tests are in the same package.
