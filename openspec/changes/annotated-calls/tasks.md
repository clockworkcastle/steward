# Tasks

## 1. One-off calls (kept)

- [x] 1.1 `HandCallsTest`: plain; a call that throws spends nothing; a cost from the response; importance refused under the floor
- [x] 1.2 `steward.call(resource)`: `cost`, `importance`, `costAtMost`, `run(call)`, `run(call, costFrom)`
- [x] 1.3 The three `spend` forms call it, deprecated; `NoSpringTest` uses it

## 2. Endpoints from any annotated interface

- [ ] 2.1 `AnnotatedCallsTest`: called through the app's class (cost from three arguments, noted); another market due; a plan; a read; pages; `@ForEach` with `after`
- [ ] 2.2 `@StewardCalls`; `Endpoint` reads plain interfaces (no path, Java parameter names); `Endpoints.register` wraps the app's class
- [ ] 2.3 Spring Boot: a bean implementing a `@StewardCalls` interface is wrapped (`EndpointsAutoConfigurationTest`)

## 3. Counting once

- [ ] 3.1 `AnnotatedCallsTest`: through a wrapped client, counted once; `@CountFrom` (count follows, cost learnt, warned)
- [ ] 3.2 `Declared.GUARDED` in `Endpoints.once`; `@CountFrom`

## 4. Rules by name, and tidying

- [ ] 4.1 `AnnotatedCallsTest`: a `call: ScoresCalls.fixtures` rule overrides `@StaleAfter`
- [ ] 4.2 Rules by name for endpoints with no path; `configureGroup` out of `Endpoints`
- [ ] 4.3 Remove `HandCall`, `HandCalls`, `steward.call(resource, name)` and their tests; `NoSpringTest`, `ClassSizeTest` green

## 5. Docs and release

- [ ] 5.1 README: the Java HttpClient and Vendor SDK tabs show the interface (as the HTTP tab's, less Spring's request annotations) and the class that makes the calls; one-off calls under Vendor SDK; "Without An Interface" goes; Annotations table gains `@StewardCalls` and `@CountFrom`
- [ ] 5.2 CHANGELOG (0.12); site rebuilt; `.\run test` green
