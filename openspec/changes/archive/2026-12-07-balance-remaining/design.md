# Design

## Context

Steward reads an allowance's numbers through `now(resource)` (a `Now` record) and `all()`. "left" is a record
component in `Now`, `Share`, `Usage`, `Estimate` and `Allowance.Count`, a field and factory in `Headers`, a setting
(`left-header`), a gauge (`steward.left`) and a word in every printed line ("12 calls · 488 left"). Records become
JSON through the Actuator endpoint and Quartermaster's `/api/allowances`.

## Goals / Non-Goals

**Goals:** one word, "remaining", in code, JSON, metrics, configuration and text; `balance()` as the read call; nothing
an app uses today breaks before 1.0.

**Non-Goals:** new behaviour; renaming other words.

## Decisions

- **`Balance` is a new record; `Now` stays as it is.** A record's component can't have two names, so `now()` keeps
  returning the old `Now` (deprecated) and `balance()` returns `Balance` with `remaining`. `balances()` beside `all()`.
- **Other records rename the component and keep a deprecated `left()` method** returning `remaining()`: `Share`,
  `Usage`, `Estimate`, `Allowance.Count`, `Headers`. Source that calls `.left()` still compiles; source that
  constructs `Count` positionally is unchanged.
- **`Headers.remaining(name)` beside a deprecated `Headers.left(name)`;** `remaining-header` beside a deprecated
  `left-header` (both bind; both set stops the start).
- **Both gauges until 1.0:** `steward.remaining` and the deprecated `steward.left`, same value.
- **JSON and printed text change at once.** Keeping "left" in JSON would mean two fields everywhere; Quartermaster
  (the one reader) moves in the same release. An app that matches printed text in its tests updates those tests.
- **The main spec's existing scenarios** that quote "left" in a printed line are reworded when this change is
  archived (the archive adds only the new requirement; the rewording is a word swap, done in the same commit).
- **Version 0.8.0.**

## Risks / Trade-offs

- **Printed text changes** for anyone showing Steward's lines: in the family, only Quartermaster and the betting app,
  both moved here.
- **Two read calls until 1.0** (`now` and `balance`): the docs show only `balance`.
