# Glossary

The words these docs use, each with where it's explained.

| Word | Means |
|---|---|
| **Action** | A kind of work your app does, as a class (`StewardAction`): what it costs, its priority, whether it can stop part way. See [Actions](usage/plan/work.md#actions). |
| **Affordable** | Whether work fits what's remaining at its priority now. Part of an [estimate](usage/plan/plans.md#estimate). |
| **Allowance** | How much of one API you may use, over what period (1,000 calls a day), and how Steward learns what's left. Its name (`scores-api`) is how everything else refers to it. See [Allowances](configuration/allowances.md). |
| **Balance** | What's spent and remaining of an allowance, kept in step with the API's own count. See [Balance](usage/spend/balance.md). |
| **Calls** | The list of calls behind a piece of work this time, each due or not, in order. See [Calls](usage/plan/work.md#calls). |
| **Cost** | What one call or one run spends, from `@Cost`, the API's headers or what Steward has learnt. See [Actual Cost](usage/plan/actual-cost.md). |
| **Due** | A call whose data needs fetching: never fetched, stale, or missing where it's kept. See [When It's Due](usage/fetch/when-its-due.md). |
| **Endpoint** | One of the API's calls, described as a method of an interface, so Steward knows when it's due and what it costs. See [Endpoints](configuration/endpoints.md). |
| **Estimate** | Steward's one response to "can I afford this?": the cost, whether it's affordable, how many times it fits, and what to ask the person. See [Estimate](usage/plan/plans.md#estimate). |
| **Fetch log** | Steward's record of when each call was last fetched (never the data itself), kept with its count. See [Fetch](usage/fetch.md). |
| **Held** | A running piece of work keeping its likely cost aside, so other work can't spend it. See [Runs](usage/plan/actual-cost.md#runs). |
| **Job** | An action with how many times it runs (`.times(n)`, `.every(...).over(...)`). See [Jobs](usage/plan/work.md#jobs). |
| **Level** | None, Low, Medium or High: how many runs of a piece of work the allowance covers. See [Usage Level](usage/spend/balance.md#usage-level). |
| **Plan** | Work you're about to do, added piece by piece and read before it runs. See [Plans](usage/plan/plans.md). |
| **Pooled** | One key shared by many people, each person's share counted and, optionally, capped. The other mode is **individual**. See [Modes](../README.md#modes). |
| **Priority** | Essential, normal or optional: which work stops first when the limit runs low. See [Priorities](usage/spend/priorities.md). |
| **Refused** | A call or piece of work Steward stopped before it was sent, because it wouldn't fit; it's never counted. See [When A Call Is Refused](usage/spend/when-a-call-is-refused.md). |
| **Reserve** | The calls kept spare for essential work: normal work stops there, optional work earlier. See [Priorities](usage/spend/priorities.md). |
| **Saver** | Your class that keeps an endpoint's response (`@SaveWith`), and can say whether the data is still there. See [Keeping The Data](usage/fetch/keeping-the-data.md). |
| **Spare capacity** | Calls that would go unused before the allowance resets, which background work may take. See [Spare Capacity](usage/spend/balance.md#spare-capacity). |
| **Stale** | Saved data old enough to fetch again (`@Stale(after)`), or made out of date by an action (`@Stale(on)`). See [When It's Due](usage/fetch/when-its-due.md). |
| **Usage check** | An API's own "how much is left" endpoint, which Steward asks to put its count right. See [Usage Check](configuration/allowances/usage-check.md). |
| **Usage headers** | The response headers in which an API says what's remaining. See [Usage Headers](configuration/allowances/usage-headers.md). |
