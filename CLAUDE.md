# Orrery

Read first: [docs/PLAN.md](docs/PLAN.md) (the plan that is executed), [CONTEXT.md](CONTEXT.md) (the words the code uses), [docs/dev-environment.md](docs/dev-environment.md) (tools).

## Module rules (PLAN section 4)

1. JVM modules: no Android, wall clock, `Dispatchers`, own file or network access, or global mutable state; time and randomness are passed in.
2. `:combat` and `:galaxy` do not depend on `:game`; `:game` does not depend on `:store`.
3. An `:app` feature package never imports another feature package; features meet only in `Nav.kt`.
4. Screens are composables with plain parameters; testable logic is a query or command in a JVM module.
5. No DI framework, no `ViewModel`.
6. Navigation is a hand-kept back stack in `Nav.kt`.
7. The app is English; `strings.xml` holds only the app name.
8. One holder per fact: rule numbers and card values live in `:catalog` data or `Ruleset`.

## Working here

- Build only through `tools/dev/gradle.sh`, never `./gradlew` directly.
- No emulator on the dev machine; emulator proofs run on the GitHub runner.
- The repo is public: nothing personal and nothing about anyone's machine, in files or commit messages.
- The legal rules in PLAN section 1 bind every change.
