# Orrery

Read first: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (product rules, how the code fits together, the promises to saved games, testing), [docs/UX.md](docs/UX.md) (the screens), [CONTEXT.md](CONTEXT.md) (the words the code uses), [docs/dev-environment.md](docs/dev-environment.md) (tools, the way to a release).

## Module rules

`tools/ci/arch.sh` holds what grep can see of rules 1 to 3 and 5.

1. JVM modules: no Android, wall clock, `Dispatchers`, own file or network access, or global mutable state. Time is passed in as epoch milliseconds, randomness as a `kotlin.random.Random`.
2. `:combat` and `:galaxy` do not depend on `:game`; `:game` does not depend on `:store`.
3. An `:app` feature package (`orrery.app.ui.<feature>`) never imports another feature package. Features meet only in `Nav.kt` and the route files it calls (`BattleRoutes.kt`, `GameRoutes.kt`, `ToolsList.kt`), which hand one feature's composable to another as a slot.
4. Screens are composables with plain parameters; testable logic is a query or command in a JVM module.
5. No DI framework, no `ViewModel`. `AppGraph` builds what lives as long as the process, and the activity handles its own configuration changes (`configChanges` in the manifest).
6. Navigation is a hand-kept back stack in `Navigator.kt`. The open game and screen are saved, so a cold start returns there.
7. The app is English; `strings.xml` holds only the app name. Advice and act summaries are worded in `:game`, other text in its feature.
8. One holder per fact: rule numbers and card values live in `:catalog` data or `Ruleset`, never in a composable. What a box changes is decided in `Ruleset`; only the finished draft map asks for a box itself.

## Legal rules

The publisher's fan policy does not permit apps ([docs/rules/expansions.md](docs/rules/expansions.md) section 3.1), so these limits are strict and bind every change:

- No official art, logos, icons, card frames, fonts or scans. No verbatim card or rulebook text: names and numbers are facts, every sentence is ours and short.
- The game's title is never in the app name, icon, application id or the leading title of the README. It appears only descriptively ("a companion for Twilight Imperium 4th edition").
- The About screen and the README carry the notice that stands at the top of the README.
- All game facts live in `:catalog` and nowhere else, so they can be removed in one place.
- The licence is MIT and covers our code and wording only.
- Free, with no ads, donations, accounts or analytics, and no store listing.

## Working here

- Builds and tests run in CI, or on a desktop with a JDK through `./gradlew`; emulator proofs run on the GitHub runner.
- The repo is public: nothing personal and nothing about anyone's machine, in files or commit messages.
- `main` is never force-pushed, and a change is released within 15 minutes ([docs/dev-environment.md](docs/dev-environment.md#integration)).
