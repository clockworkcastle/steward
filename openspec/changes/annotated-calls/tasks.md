# Tasks

## 1. One-off calls (kept)

- [x] 1.1 `HandCallsTest`: plain; a call that throws spends nothing; a cost from the response; importance refused under the floor
- [x] 1.2 `steward.call(resource)`: `cost`, `importance`, `costAtMost`, `run(call)`, `run(call, costFrom)`
- [x] 1.3 The three `spend` forms call it, deprecated; `NoSpringTest` uses it

## 2. Endpoints from any annotated interface

- [x] 2.1 `AnnotatedCallsTest`: called through the app's class (cost from three arguments, noted); another market due; a plan; a read; pages; `@ForEach` with `after`
- [x] 2.2 `@StewardApi`; `Endpoint` reads plain interfaces (no path, Java parameter names); `Endpoints.register` wraps the app's class
- [x] 2.3 Spring Boot: a bean implementing a `@StewardApi` interface is wrapped (`EndpointsAutoConfigurationTest`)

## 3. Counting once

- [x] 3.1 `AnnotatedCallsTest`: through a wrapped client, counted once; `@CountFrom` (count follows, cost learnt, warned)
- [x] 3.2 `Declared.GUARDED` in `Endpoints.once`; `@CountFrom`

## 4. Rules by name, and tidying

- [x] 4.1 `AnnotatedCallsTest`: a `call: ScoresCalls.fixtures` rule overrides `@StaleAfter`
- [x] 4.2 Rules by name for endpoints with no path; `configureGroup` out of `Endpoints`
- [x] 4.3 Remove `HandCall`, `HandCalls`, `steward.call(resource, name)` and their tests; `NoSpringTest`, `ClassSizeTest` green

- [x] 4.4 `endpoints.register(api, client)` reads the allowance from `@StewardApi`; an unmarked interface is refused, naming the fix

- [x] 4.5 Every way the docs show is tested, in Spring Boot and without: `HttpClientCallsTest`, a Java HttpClient bean in `EndpointsAutoConfigurationTest`, `NoWebTest` (no web library)

## 5. Docs and release

- [x] 5.1 README: the Java HttpClient and Vendor SDK tabs show the interface (as the HTTP tab's, less Spring's request annotations) and the class that makes the calls; one-off calls under Vendor SDK; "Without An Interface" goes; Annotations table gains `@StewardApi` and `@CountFrom`
- [x] 5.2 CHANGELOG (0.12); site rebuilt; `.\run test` green
