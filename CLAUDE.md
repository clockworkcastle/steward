# Working on Steward

- A library: depends only on the JDK and Spring (`StewardBoundaryTest`). Nothing of any app or of Quartermaster, and
  no subject words: an allowance is an API's name, a limit and a period; an action is a name, a cost and a mode.
- Official dependencies only (Spring, Spring Boot and what they manage). Ask before adding anything else.
- Allowances are kept through `AllowanceStore`: the database (`AllowanceRepository`) or memory. All SQL through
  `JdbcClient`, in `AllowanceRepository`. The schema is `steward/schema.sql`: only add to it, safe to
  run again (`CREATE ... IF NOT EXISTS`), because apps also make it with their own migrations.
- A test with every change. Run `.\run test` from `C:\Users\firei\Projects` (builds Steward, Quartermaster and the apps).
- Change the spec in `openspec/specs/` in the same commit; a new feature starts as an OpenSpec change.
- Docs (the README) follow the family's writing guide: https://clockworkcastle.github.io/writing-docs/ (start,
  guide, reference; each guide section: when you need it, the shortest code, then the details).
- Commit as `freid001 <freid001@users.noreply.github.com>`. Push only when asked (the org repo: the person pushes).
- Never commit `target/`, `*.db`, `*.log`, `.env`.
