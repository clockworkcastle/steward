# Working on Steward

- A library for any Java app: its core needs only the JDK; Spring is optional, for Spring apps' extras (the
  interceptor, auto-configuration, `@Spends`, the 503, metrics, Actuator). `StewardBoundaryTest` lists the Spring-only
  classes, and `NoSpringTest` runs the core with no Spring jar. Nothing of any app or of Quartermaster, and
  no subject words: an allowance is an API's name, a limit and a period; an action is a name, a cost and a mode.
- Official dependencies only (Spring, Spring Boot and what they manage). Ask before adding anything else.
- Allowances are kept through `AllowanceStore`: the database (`JdbcAllowanceStore`) or memory. All SQL in
  `JdbcAllowanceStore`, plain JDBC (so it needs no Spring); in Spring apps the auto-configuration hands it the
  transaction's connection. `AllowanceRepository` (`JdbcClient`) is deprecated, until 1.0. The schema is `steward/schema.sql`: only add to it, safe to
  run again (`CREATE ... IF NOT EXISTS`), because apps also make it with their own migrations.
- A test with every change. Run `.\run test` from `C:\Users\firei\Projects` (builds Steward, Quartermaster and the apps).
- Change the spec in `openspec/specs/` in the same commit; a new feature starts as an OpenSpec change.
- Docs (the README and its pages in `docs/`) follow the family's docs spec, `openspec/specs/docs/spec.md` in clockworkcastle.github.io
  (https://github.com/clockworkcastle/clockworkcastle.github.io/blob/main/openspec/specs/docs/spec.md).
- Commit as `freid001 <freid001@users.noreply.github.com>`. Push only when asked (the org repo: the person pushes).
- Never commit `target/`, `*.db`, `*.log`, `.env`.
