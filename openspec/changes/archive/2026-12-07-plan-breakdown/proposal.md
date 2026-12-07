# Proposal

## Why

A plan says what work will cost (`estimate()`) and what to ask the person (`confirmation()`), but not what it's made
of. A person looking at "125 calls" wants to see which calls, which are due and why the others aren't, for the whole
plan, as one list of calls already can (`calls.answer(steward)`).

## What Changes

- **`plan.breakdown()`**: the plan read a third way, piece by piece in the order added: for `Calls`, every call, the
  due ones numbered and the others with why not (all of them after `all()`); for a job (`times`, `every`/`over`) or an
  action, its action, how many and its cost, with no list (none is known in advance); work after the reset says so in
  its cost line. It makes no calls and holds nothing.
- Each piece is the answer Steward already gives for a list of calls (`Calls.Answer`), so anything that shows one (such
  as Quartermaster's breakdown pop-up) can show a plan's.
- **Docs:** Plans shows the whole model: an empty plan, `add` (and `afterTheReset`, `all`), read with `estimate()`,
  `breakdown()` or `confirmation()`.

## Capabilities

### New Capabilities
None.

### Modified Capabilities
- `api-allowance`: a plan can be read as a breakdown.

## Out of Scope

- A Quartermaster endpoint or pop-up for a plan's breakdown (the app can add one with the same answer).
- `plan(work)` taking the first piece of work: a plan starts empty, and `add` is the one way in.
