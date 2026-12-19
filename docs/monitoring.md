# Monitoring

To watch the allowances from outside the app: on a dashboard, with alerts, or from an admin tool.

## Metrics

Each allowance becomes Micrometer meters tagged with its `resource`, ready for a dashboard and alerts. Spring Boot
sets them up; without it, bind them yourself: `new StewardMetrics(steward).bindTo(registry)`.

- **`steward.remaining`, `steward.spent`, `steward.limit`** – this period.
- **`steward.available`** (tag `priority`) – what work at each priority may still spend.
- **`steward.refused`** – calls refused: too little remaining, or too fast.
- **`steward.warnings`** – how many warnings there are now.

## Actuator Endpoint

In an app with Spring Boot Actuator, `/actuator/steward` shows every allowance now, `/actuator/steward/{resource}`
one, and `/actuator/steward/{resource}/{action}` the calls of an action your app declared a [`Calls`](usage/plan/work.md#calls) bean for
(404 when there's none). It's read-only, and like any Actuator endpoint it's only served once you expose it:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: steward
```
