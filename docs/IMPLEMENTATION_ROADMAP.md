# Implementation Roadmap

This roadmap maps planned capability phases to concrete Java modules in this repository.

## Phase 1: Core Detection and Tracks (Current Baseline)

Delivered capabilities:

- fixed-step simulation loop
- kinematics update
- probabilistic radar measurements
- passive RF detections
- uncertain track lifecycle and quality
- shared tracks over lossy datalink
- missile launch gating by fire-control quality
- local superiority snapshot metrics
- deterministic scenario regression tests

Primary code paths:

- [Simulation Engine](/Users/kevinli/Documents/GitHub/AirBattle_3rd/src/main/java/airbattle/model/SimulationEngine.java#L25)
- [Sensors](/Users/kevinli/Documents/GitHub/AirBattle_3rd/src/main/java/airbattle/model/Sensors.java#L17)
- [Tracking](/Users/kevinli/Documents/GitHub/AirBattle_3rd/src/main/java/airbattle/model/Tracking.java#L41)
- [Network Ops](/Users/kevinli/Documents/GitHub/AirBattle_3rd/src/main/java/airbattle/model/NetworkOps.java#L13)
- [Weapons](/Users/kevinli/Documents/GitHub/AirBattle_3rd/src/main/java/airbattle/model/Weapons.java#L9)

Exit criteria:

- all four baseline regression scenarios pass
- track quality/fire-control gating behavior remains deterministic by seed

## Phase 2: EW Fundamentals Hardening

Planned additions:

- explicit EMCON state transitions and doctrine rules per scenario
- richer jamming mode differences (SPOT/BARRAGE/SWEEP behavior divergence)
- passive geolocation improvement from multi-platform bearings
- event-level visibility for fire-control gain/loss transitions

Target files:

- `src/main/java/airbattle/model/Sensors.java`
- `src/main/java/airbattle/model/SimulationEngine.java`
- `src/main/java/airbattle/model/Scenarios.java`
- `src/test/java/airbattle/model/RegressionScenarioChecks.java`
- `src/test/java/airbattle/model/RegressionScenariosJunitTest.java`

## Phase 3: Advanced EW Effects

Planned additions:

- deception false-target generation
- track swap/confusion logic
- probing outcomes that reveal adversary sensor traits
- intrusion abstractions as trust degradation events

Target files:

- `src/main/java/airbattle/model/Tracking.java`
- `src/main/java/airbattle/model/Sensors.java`
- `src/main/java/airbattle/model/Components.java`
- `src/main/java/airbattle/model/Contacts.java`
- `src/main/java/airbattle/model/WorldState.java`
- `src/test/java/airbattle/model/RegressionScenarioChecks.java`
- `src/test/java/airbattle/model/RegressionScenariosJunitTest.java`

## Phase 4: Networked Combat Expansion

Planned additions:

- node roles (AWACS/C2 relay authority differences)
- relay dependency and failure cascades
- bandwidth budgeting per tick
- remote cue confidence classes for launch authorization policy

Target files:

- `src/main/java/airbattle/model/NetworkOps.java`
- `src/main/java/airbattle/model/SimulationEngine.java`
- `src/main/java/airbattle/model/Scenarios.java`

## Phase 5: Campaign Adaptation Layer

Planned additions:

- persistent threat library adjustments between missions
- doctrine profile evolution by observed enemy EW patterns
- mission-level objective scoring from local superiority windows

Suggested new files:

- `src/main/java/airbattle/campaign/CampaignState.java`
- `src/main/java/airbattle/campaign/ThreatLibrary.java`
- `src/main/java/airbattle/campaign/CampaignEngine.java`

## Development Rhythm

Recommended iteration cycle:

1. add one mechanic slice
2. add/extend scenario test coverage
3. run `./scripts/run_tests.sh`
4. run one manual scenario with `--show-events`
5. tune config values in `configs/default.properties`

## Playable Loop Slice (Current)

Delivered additions:

- interactive command loop (`--play`)
- side-scoped player controls for emission/EMCON/doctrine
- commandable simplified flight model controls (turn/throttle)
- scenario-specific weighted mission objectives and score-based win/lose at timer end
- live tactical text panel, ASCII tactical map, and recent event feed

Primary code paths:

- `src/main/java/airbattle/Main.java`
- `src/main/java/airbattle/model/SimulationRunner.java`
- `src/main/java/airbattle/model/PlayableLoop.java`
- `src/main/java/airbattle/model/TacticalView.java`
- `src/main/java/airbattle/model/MissionScoring.java`
- `src/main/java/airbattle/model/Weapons.java` (hit -> `ENTITY_KILLED`)
