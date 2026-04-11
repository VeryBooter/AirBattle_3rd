# AirBattle_3rd

AirBattle_3rd is a modern air combat simulation focused on contested information rather than HP-based dogfighting.

The core gameplay is about building and protecting your own combat picture while degrading the enemy picture through sensing, tracking, networking, and electromagnetic warfare.

## Project Identity

This project models 21st-century air combat as a contest over:

- detection
- classification
- track building
- sensor fusion
- datalink integrity
- missile support chains
- electronic warfare effects on information quality
- local, temporary superiority in time and space

The player is not only flying an aircraft. The player is operating inside a contested combat system where every emission, every track, and every decision window matters.

## Core Design Philosophy

- Truth-state and perceived-state are separate.
- Radar does not output perfect truth. It outputs uncertain tracks with quality and staleness.
- Passive sensing is valuable because it lowers self-exposure.
- Active sensing is powerful but raises exposure risk.
- Jamming and deception affect track quality and trust, not just flat hit debuffs.
- Missiles depend on sensing and support continuity, not only launch range.
- Local superiority windows matter more than permanent global dominance.

## What This Project Is Not

This project is not:

- an arcade lock-and-fire model with perfect allied information
- a pure cockpit procedure simulator
- an EW model with one generic debuff button
- a missile model where outcomes are independent dice rolls after launch

## Desired Player Experience

Players should feel:

- information is incomplete
- contacts carry uncertainty
- emissions have costs
- shot quality depends on track quality and support continuity
- timing and coordination decide outcomes

Players should feel rewarded for:

- disciplined emission control
- robust track management
- passive and offboard cueing usage
- exploiting short windows of advantage
- denying enemy sensing and network stability

## Primary Mechanics

1. Probabilistic sensing (active and passive)
2. Track management with covariance, staleness, provenance, and confidence
3. Sensor fusion across local and remote sources
4. EMCON and exposure tradeoffs
5. EW (ES/EA/EP) with effects on information quality and support reliability
6. Missile employment and guidance gated by track and support quality
7. Local superiority metrics driving commit or abort decisions

Close-range dogfighting, mutual kills, and collisions are possible outcomes, but not the central design target.

## First Playable Milestone (MVP)

Implement:

1. Entity/component framework
2. Kinematics and line-of-sight basics
3. Radar sensor with probabilistic detection plots
4. Track manager with uncertainty, quality, and staleness
5. Passive RF detection and bearing-only contacts
6. EMCON states and exposure accumulation
7. Noise-jamming effects on detection and track quality
8. Missile launch gating by fire-control-quality tracks
9. Basic datalink shared tracks with latency/dropout
10. Debug UI for track quality, uncertainty, source, staleness, and exposure

## Engineering Rules

- Keep architecture modular and data-driven.
- Keep all balance parameters in external config, not hardcoded.
- Preserve source provenance during fusion.
- Add deterministic debug/test modes.
- Log track births, drops, swaps, support failures, and network degradation events.
- If a mechanic creates perfect-information arcade behavior, redesign it.

## Documentation Map

- [Codex Bootstrap Prompt](docs/CODEX_BOOTSTRAP_PROMPT.md)
- [System Architecture](docs/SYSTEM_ARCHITECTURE.md)
- [Data Model](docs/DATA_MODEL.md)
- [Scenario Tests](docs/SCENARIO_TESTS.md)
- [Implementation Roadmap](docs/IMPLEMENTATION_ROADMAP.md)
- [Focus Tree Status](docs/FOCUS_TREE_STATUS.md)
- [Tuning Guide](docs/TUNING_GUIDE.md)
- [Event Log Schema](docs/EVENT_LOG_SCHEMA.md)
- [Productization Baseline (CN+EN)](docs/PRODUCTIZATION.md)
- [Java File Annotations (CN+EN)](docs/learning_maps/JAVA_FILE_ANNOTATIONS_CN_EN.md)
- [Simulation Flowcharts (Mermaid, CN+EN)](docs/learning_maps/SIMULATION_FLOW_MERMAID_CN_EN.md)
- [Content Layer Flow (Mermaid, CN+EN)](docs/learning_maps/CONTENT_LAYER_FLOW_MERMAID_CN_EN.md)
- [Productization Flow (Mermaid, CN+EN)](docs/learning_maps/PRODUCTIZATION_FLOW_MERMAID_CN_EN.md)
- [Contributing](CONTRIBUTING.md)

These docs define the baseline implementation contract for the project.

## Run MVP Simulation

Run a scenario from repo root:

```bash
./scripts/run_scenario.sh --scenario clean_intercept --duration 35 --seed 7
```

List all scenario content entries (CN+EN):

```bash
./scripts/run_scenario.sh --list-scenarios
```

Show one scenario briefing/details (CN+EN):

```bash
./scripts/run_scenario.sh --scenario-info passive_hunter
```

Validate content assets (manifest + LOD + mesh/polygon renderability):

```bash
./scripts/check_assets.sh
```

Export scenario catalog metadata to JSON:

```bash
./scripts/run_scenario.sh --export-catalog-json build/reports/product/scenario_catalog.json
```

Initialize or migrate user-data schema:

```bash
./scripts/run_scenario.sh --migrate-user-data --user-data-dir user_data
```

Inspect recent run-history records:

```bash
./scripts/run_scenario.sh --history 20 --user-data-dir user_data
```

Initialize campaign savegraph profile:

```bash
./scripts/run_scenario.sh --campaign-init --campaign-profile default --user-data-dir user_data
```

Show campaign status and recent mission records:

```bash
./scripts/run_scenario.sh --campaign-status --campaign-profile default --campaign-history 8 --user-data-dir user_data
```

Show suggested next campaign mission (with CN+EN rationale):

```bash
./scripts/run_scenario.sh --campaign-next --campaign-profile default --user-data-dir user_data
```

Show campaign roadmap (unlock rules + doctrine tier routes):

```bash
./scripts/run_scenario.sh --campaign-roadmap --campaign-profile default --user-data-dir user_data
```

Print campaign roadmap mermaid graph text:

```bash
./scripts/run_scenario.sh --campaign-roadmap-mermaid --campaign-profile default --user-data-dir user_data
```

Replay latest campaign mission path:

```bash
./scripts/run_scenario.sh --campaign-path 12 --campaign-profile default --user-data-dir user_data
```

Run campaign with auto-selected next scenario/duration from savegraph:

```bash
./scripts/run_scenario.sh --campaign --campaign-auto --campaign-profile default --seed 7 --user-data-dir user_data
```

Tune campaign branch routing with data file:

```bash
cat configs/campaign_threat_library.properties
```

Run one scenario and export structured reports:

```bash
./scripts/run_scenario.sh \
  --scenario clean_intercept \
  --duration 30 \
  --seed 7 \
  --user-data-dir user_data \
  --campaign \
  --campaign-profile default \
  --report-json build/reports/product/clean_intercept_report.json \
  --report-md build/reports/product/clean_intercept_report.md
```

Play interactive mission loop:

```bash
./scripts/run_scenario.sh --play --scenario clean_intercept --duration 120 --seed 7 --player-side BLUE --turn-seconds 2
```

Play 3D tactical viewer:

```bash
./scripts/run_scenario.sh --play-3d --scenario clean_intercept --duration 180 --seed 7 --player-side BLUE
```

Asset pipeline note:
- Viewer glyph assets are data-driven from `assets/manifest.properties`.
- Entity/missile glyphs support depth-based LOD (`near/mid/far`) switching.
- Near-tier assets can now load lightweight mesh files from `assets/meshes/*.mesh`.
- If the manifest is missing or malformed, runtime falls back to safe built-in glyphs (no crash).

Show recent event logs:

```bash
./scripts/run_scenario.sh --scenario jammer_escort --duration 35 --seed 13 --show-events
```

Run advanced EMSO/EW contested scenarios:

```bash
./scripts/run_scenario.sh --scenario deception_confusion --duration 45 --seed 109 --show-events
./scripts/run_scenario.sh --scenario network_intrusion --duration 50 --seed 127 --show-events
./scripts/run_scenario.sh --scenario ew_multi_vector --duration 55 --seed 149 --show-events
./scripts/run_scenario.sh --scenario local_superiority_window --duration 70 --seed 173 --show-events
./scripts/run_scenario.sh --scenario lost_picture_recovery --duration 70 --seed 197 --show-events
```

Run regression tests:

```bash
./scripts/run_tests.sh
```

## Gradle Workflow

Run scenario via Gradle:

```bash
./gradlew run --args="--scenario clean_intercept --duration 35 --seed 7"
```

Run regression tests via Gradle:

```bash
./gradlew regressionTest
```

Run full verification (includes tests, Java-annotation coverage check, and architecture-boundary guard):

```bash
./gradlew check
```

Run productization verification (check + asset validation + smoke report export):

```bash
./gradlew productCheck
```

Build and stage release bundle artifacts:

```bash
./gradlew releaseBundle
```

Install local offline bundle:

```bash
./gradlew installLocal
```

Update local offline bundle:

```bash
./gradlew updateLocal
```

Run architecture boundary guard directly:

```bash
./scripts/check_architecture_boundaries.sh
```

## Productization Scripts

- `./scripts/check_assets.sh`
  - validates `assets/manifest.properties` and near/mid/far glyph renderability.
- `./scripts/product_smoke.sh`
  - runs smoke scenarios and exports JSON/Markdown reports + scenario catalog under `build/reports/product/`.
- `./scripts/product_check.sh`
  - runs regression + annotation/boundary checks, then smoke exports.
- `./scripts/release_bundle.sh`
  - runs product checks, builds `distZip` when available, and falls back to offline `javac/jar` bundle if Gradle download is unavailable.
  - stages artifacts under `build/release/`.
- `./scripts/install_local.sh [install_dir] [bundle_zip]`
  - installs local offline bundle and generates `run.sh` launcher that uses persistent user data.
- `./scripts/update_local.sh [install_dir] [bundle_zip]`
  - updates local install with backup retention and preserves `shared/user_data`.

## Play Mode Commands

- `help`
- `status`
- `hud`
- `brief`
- `map [range_km]`
- `objective`
- `score`
- `list`
- `step [turns]`
- `auto [max_turns]`
- `events [n]`
- `ewdiag [all|side] [events_n]`
- `timeline [n] [all|ew|network|track|weapon]`
- `radar <all|entity_id> <on|off>`
- `radarmode <all|entity_id> <search|track|tws>`
- `datalink <all|entity_id> <on|off>`
- `flight <all|entity_id> <on|off>`
- `throttle <all|entity_id> <0.0-1.0>`
- `turn <all|entity_id> <-60..60 deg/s>`
- `climb <all|entity_id> <-100..100 m/s>`
- `flightpreset <all|entity_id> <cruise|intercept|energy|defensive>`
- `jammer <all|entity_id> <on|off>`
- `jammode <all|entity_id> <none|spot|barrage|sweep|escort|standoff|follower>`
- `emcon <all|entity_id> <off|reduced|silent>`
- `commit <all|entity_id> <0.0-1.0>`
- `abort <all|entity_id> <0.0-1.0>`
- `ewprofile <all|entity_id> <auto|balanced|aggressive_spectrum|stealth_emcon|deceptive_net_attack|hardened_recovery>`
- `ewroe <all|entity_id> <auto|defensive|balanced|offensive>`
- `eccm <all|entity_id> <auto|off|agile_filter|burn_through|network_harden>`
- `ewrole <all|entity_id> <auto|support|esm_scout|jammer_escort|deception_node|net_attack|shooter>`
- `quit`

Notes:
- In CLI mode, if `--duration` is omitted, scenario default duration from the content catalog is used.
- In CLI batch mode, each run appends one summary record into `user_data/run_history.jsonl` by default (disable via `--no-run-history`).
- With `--campaign`, each run is also persisted under `user_data/campaign/<profile>/campaign_*`.
- `--campaign-next` and `--campaign-auto` use savegraph threat/tier state to suggest or auto-pick the next mission.
- Campaign savegraph also persists doctrine adaptation state (`enemy_doctrine`, adaptation level, network/deception bias).
- `--campaign-roadmap` / `--campaign-roadmap-mermaid` / `--campaign-path` provide unlock-tree visibility and mission-path replay.
- In play mode, `brief` prints the scenario briefing in CN+EN.

Play mode now uses scenario-specific weighted objectives and mission scoring (not just raw kill count) to determine end-state when time expires.

## 3D Viewer Controls

- `Mouse Left`: select friendly entity
- `Mouse Right Drag`: orbit camera yaw/pitch
- `Mouse Wheel`: zoom camera distance
- `SPACE`: pause/resume
- `[` / `]`: sim speed down/up
- `M`: cycle camera mode (`ORBIT` / `TOPDOWN` / `CHASE`)
- `V`: cycle side filter (`ALL` / `FRIENDLY` / `HOSTILE`)
- `P`: toggle focus mode (selected / friendly center)
- `X`: reset camera orientation/distance
- `LEFT/RIGHT/UP/DOWN` + `PAGE_UP/PAGE_DOWN`: keyboard camera backup controls
- `TAB`: cycle selected friendly entity
- `W/S`: throttle up/down
- `A/D`: turn rate left/right
- `C`: reset turn rate
- `Shift+W/S` (or `U/N` legacy): climb rate up/down
- `B`: reset climb rate
- `1/2/3/4`: one-click flight presets (`cruise`/`intercept`/`energy`/`defensive`)
- `F`: toggle flight model
- `R`: toggle radar emission
- `E` (or `J` legacy): toggle jammer emission
- `T/G/K/I`: toggle terrain/grid/tracks/missiles layers
- `F3`: toggle event panel
- `Y`: toggle track-debug overlays (uncertainty/provenance badges)
- `L/O/H/Z`: toggle trails/range-rings/HMD/MFD overlays
- `F1/F2/F4`: toggle help/telemetry/legend
- `Q` / `ESC`: close viewer

Notes:
- This is a tactical 3D combat picture viewer (external camera + live control), not a full cockpit renderer.
- UI defaults now favor low-clutter readability: compact top status, bottom quick hint strip, optional detailed overlays.
- Terrain contours, track staleness halos, missile-flight cues, trails, range rings, and side-filtered overlays are rendered for tactical readability.
- Cockpit-style overlays are available as software layers: HMD threat cue + dual MFD tactical panels.
- Track overlays now include uncertainty radius (`sigma`) and provenance badges (`RDR`/`PRF`/`RMT`) to make picture confidence visible.
- Flight HUD now shows `yaw/pit/rol`, `thrCmd` vs `thrAct`, `turnCmd` vs `turnAct`, `env`, `bank`, `mach`, `gfac`, `stall`, `aoa`, `beta`, `ail/ele/rud`, `nz`, `sep`, and `rho` for energy-envelope readability.
- Mission end state is shown in-view (`VICTORY`/`DEFEAT`/`DRAW`) based on annihilation or mission score thresholds.
