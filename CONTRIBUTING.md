# Contributing

Thanks for contributing to AirBattle_3rd.

## Environment

- Java 21
- zsh-compatible shell for scripts

## Quick Start

Compile and run a scenario:

```bash
./scripts/run_scenario.sh --scenario clean_intercept --duration 35 --seed 7
```

Run regression tests:

```bash
./scripts/run_tests.sh
```

Gradle alternatives:

```bash
./gradlew run --args="--scenario clean_intercept --duration 35 --seed 7"
./gradlew regressionTest
./gradlew check
./gradlew productCheck
./gradlew releaseBundle
./scripts/check_architecture_boundaries.sh
./scripts/product_check.sh
./scripts/install_local.sh local_install build/release/airbattle-offline-bundle.zip
```

## Repository Layout

- `src/main/java/airbattle`: app entry/config/math
- `src/main/java/airbattle/model`: simulation core model and mechanics
- `src/test/java/airbattle/model`: regression scenario tests
- `configs`: simulation tuning files
- `docs`: architecture/design/process docs
- `scripts`: convenience wrappers

## Code Style

- Keep code modular by subsystem (`Sensors`, `Tracking`, `NetworkOps`, `Weapons`).
- Favor deterministic behavior when a seed is provided.
- Use clear event names and structured `details` maps.
- Avoid hidden constants in logic-heavy methods; tune via config when possible.

## Change Checklist

1. update code
2. update docs if behavior changed
3. run `./scripts/run_tests.sh`
4. run at least one scenario manually with `--show-events`
5. summarize tuning or behavior impact in PR description

## Testing Guidance

When adding mechanics, add or extend scenario assertions in:

- `src/test/java/airbattle/model/RegressionScenarioChecks.java`
- `src/test/java/airbattle/model/RegressionScenariosJunitTest.java`

Prioritize tests for:

- uncertainty behavior
- emission tradeoffs
- network degradation effects
- missile support-chain dependence

## Commit Guidance

- Keep commits focused by subsystem.
- Use clear commit messages describing behavior impact, not only file names.
- Do not include generated build output (`build/` is ignored).
