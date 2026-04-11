# Focus Tree Status (CN + EN)

This document marks capability status and Java file status in one place.

## A. Foundation Core / 基础仿真内核

Status: `[DONE]`

Precondition / 前置: Root (none)

Includes:

- fixed-step simulation
- uncertain sensing and track lifecycle
- datalink latency/dropout
- missile support-chain gating
- deterministic regression scenarios

## B. Playable Loop / 可玩闭环

Status: `[DONE]`

Precondition / 前置: A

Missing:

- B1 terminal playable loop: `[DONE]`
- B2 tactical rendering/HUD: `[DONE]`
  - text tactical HUD + ASCII map: `[DONE]`
  - 3D tactical software viewer (external camera + HUD controls): `[DONE]`
  - mouse-first camera/entity interaction + compact decluttered HUD baseline: `[DONE]`
  - uncertainty/provenance track overlays (sigma + source badges): `[DONE]`
  - debug overlay layer controls (including independent track-debug toggle): `[DONE]`
  - cockpit-style MFD/HMD software overlays: `[DONE]`
  - full art-grade cockpit and 3D asset content pipeline: `[NOT IN B2, tracked in D]`
- B3 high-fidelity flight dynamics:
- commandable simplified turn/throttle model: `[DONE]`
  - one-click flight presets (`cruise/intercept/energy/defensive`) for terminal + 3D loop: `[DONE]`
  - preset behavior regression checks (API + energy/climb effect): `[DONE]`
  - aerodynamic envelope/energy-maneuver model: `[DONE]`
    - density-aware turn/thrust authority: `[DONE]`
    - specific-energy climb/turn trade model: `[DONE]`
    - bank-angle coupled turn dynamics (roll-rate limited): `[DONE]`
    - throttle spool/engine response lag model: `[DONE]`
    - G-onset rate limiting (non-instant load build): `[DONE]`
    - stall-edge and transonic drag penalties: `[DONE]`
    - high-Mach compressibility G-authority limit: `[DONE]`
  - B3.3 six-DOF expansion:
    - attitude state (yaw/pitch/roll) + angular-rate integration: `[DONE]`
    - coordinated yaw/roll with climb-linked pitch command path: `[DONE]`
    - AoA / sideslip proxy states with drag coupling: `[DONE]`
    - control-surface moments + rigid-body inertia tensor: `[DONE]`
    - body-axis force/moment integration (nonlinear 6DOF-lite): `[DONE]`

## C. Advanced EMSO/EW / 深度电磁对抗

Status: `[DONE - V9 baseline]`

Precondition / 前置: A (and partial B for UI visibility)

Capabilities:

- deception false targets: `[DONE]`
- track swap/confusion mechanisms: `[DONE]`
- intrusion/probing trust attacks: `[DONE]`
- jam-mode differentiated EW behavior (spot/barrage/sweep/standoff/follower profiles): `[DONE]`
- intrusion stage-state model (CLEAR/PROBED/CONTESTED/COMPROMISED): `[DONE]`
- sender-specific remote-trust adaptation + quarantine/recovery signaling: `[DONE]`
- terminal EW timeline diagnostics (`timeline` command): `[DONE]`
- EW doctrine profiles (auto + manual override + switch events): `[DONE]`
- ECCM counter-countermeasure loop baseline (auto/manual modes + trust/spoof/jamming effects): `[DONE]`
- ECCM mode control command (`eccm`) and switch events (`EW_ECCM_SWITCH`): `[DONE]`
- cooperative EW role baseline (auto/manual role assignment + sync score + role events): `[DONE]`
- cooperative support effect hooks (jamming/intrusion boost from package coordination): `[DONE]`
- human-readable EW diagnostic/advisor view (`ewdiag` command + recommendations): `[DONE]`
- human-supervised EW ROE policy gate baseline (`ewroe` command: defensive/balanced/offensive): `[DONE - baseline]`
- advanced multi-stage cyber kill-chain modeling: `[PENDING NEXT ITERATION]`
- human-supervised EW ROE/counter-countermeasure doctrine library: `[PENDING NEXT ITERATION]`

## D. Content Layer / 内容层

Status: `[DONE - V2 baseline]`

Precondition / 前置: B

Capabilities:

- scenario content catalog metadata (CN+EN title/brief, difficulty, tags, recommended side, default duration): `[DONE]`
- expanded playable scenario set (baseline + EW/network + clutter/passive/local-window/recovery variants): `[DONE]`
- content discovery entrypoints (`--list-scenarios`, `--scenario-info`, play-mode `brief`): `[DONE]`
- scenario-driven defaults (duration + mission preset mapping from catalog): `[DONE]`
- content-layer regression coverage (catalog integrity + new scenario runtime smoke): `[DONE]`
- data-driven placeholder asset pipeline (`assets/manifest.properties` + `AssetManager` + viewer glyph integration + safe fallback): `[DONE]`
- near/mid/far LOD selection for entity/missile glyph assets (depth-based automatic switching): `[DONE]`
- lightweight mesh import for near-tier assets (`assets/meshes/*.mesh`) with shaded software rendering path: `[DONE]`
- asset-manifest validation command (`--validate-assets`) + script gate (`scripts/check_assets.sh`): `[DONE]`
- scenario catalog machine export (`--export-catalog-json <path>`): `[DONE]`
- full art-grade cockpit/aircraft/terrain *production assets*: `[PENDING EXTERNAL CONTENT PRODUCTION]`

## E. Productization / 产品化

Status: `[DONE - V2 baseline]`

Precondition / 前置: B + C + D

Capabilities:

- run report export (`--report-json` + `--report-md`) for machine/human post-run analysis: `[DONE]`
- structured scenario catalog export for launcher/tooling integration: `[DONE]`
- product smoke pipeline (`scripts/product_smoke.sh`) with deterministic seed outputs: `[DONE]`
- product verification gate (`scripts/product_check.sh`, Gradle `productCheck`): `[DONE]`
- release staging pipeline (`scripts/release_bundle.sh`, Gradle `releaseBundle`): `[DONE]`
- offline release fallback bundle path (`javac/jar` when Gradle distribution download is unavailable): `[DONE]`
- CI product gate upgraded to run `./gradlew productCheck`: `[DONE]`
- versioned user-data schema + migration command (`--migrate-user-data`): `[DONE]`
- per-run history persistence with compatibility path (`user_data/run_history.jsonl` + legacy `history.log` migration): `[DONE]`
- local install/update scripts with user-data retention (`scripts/install_local.sh`, `scripts/update_local.sh`): `[DONE]`
- campaign savegraph schema + migration + next-mission suggestion/auto-pick + doctrine adaptation persistence + roadmap/path replay views (`--campaign-init`, `--campaign-status`, `--campaign-history`, `--campaign-next`, `--campaign-roadmap`, `--campaign-roadmap-mermaid`, `--campaign-path`, `--campaign-auto`, `--campaign`): `[DONE - V4 progression visibility baseline]`
- long-form campaign graph evolution (threat library + branching progression + persistent doctrine adaptation baseline): `[DONE - V3 baseline]`

## A-Refactor Status / A-降债状态

Status: `[NEAR-ZERO DEBT - STEP 5]`

Completed:

- split monolithic `Model.java` into focused model modules
- removed nested-type coupling (`Model.*`)
- replaced stringly-typed event names with `EventType` enum
- centralized event writing through `EventLogs`
- hardened `Config` validation and key-existence checks
- migrated regression flow onto standard Gradle/JUnit path (`test`/`regressionTest`)
- integrated Java annotation coverage check into Gradle `check`
- added automatic Java annotation coverage check (`scripts/check_java_annotations.sh`)
- added architecture boundary guard (`scripts/check_architecture_boundaries.sh`)
- moved simulation internals into `airbattle.model` package
- added `SimulationRunner` façade to keep `Main` decoupled from internal state classes
- extracted live-session control mutators into `LiveControlService` to shrink façade responsibilities
- extracted scenario catalog metadata/listing queries into `ScenarioCatalogService`
- added CI workflow (`.github/workflows/ci.yml`) running `check` and scenario smoke test on Linux/macOS
- preserved existing runtime behavior and scenario regression coverage

Remaining high-value debt work:

- none

Low-priority residual debt / 低优先级残余债务:

- optionally add style/static analysis gates (e.g., Checkstyle/SpotBugs)

## Java File Annotation / Java 文件逐项标注

| File | Status | Notes |
|---|---|---|
| `src/main/java/airbattle/Main.java` | `[DONE]` | CLI entry for scenario run |
| `src/main/java/airbattle/Config.java` | `[DONE]` | property-based config loading |
| `src/main/java/airbattle/Math3D.java` | `[DONE]` | vector math helpers |
| `src/main/java/airbattle/ReportWriters.java` | `[DONE]` | JSON/Markdown run-report and scenario-catalog export writers |
| `src/main/java/airbattle/UserDataStore.java` | `[DONE]` | versioned user-data migration + run-history persistence |
| `src/main/java/airbattle/campaign/CampaignStateStore.java` | `[DONE]` | campaign savegraph schema/migration + mission persistence/history |
| `src/main/java/airbattle/campaign/ThreatLibrary.java` | `[DONE]` | data-driven campaign threat routing + doctrine adaptation heuristics |
| `src/main/java/airbattle/AssetManager.java` | `[DONE]` | data-driven asset catalog loader with fallback |
| `src/main/java/airbattle/Battle3DViewer.java` | `[DONE]` | software 3D tactical viewer + cockpit-style MFD/HMD overlays for playable tactical layer |
| `src/main/java/airbattle/viewer/ViewerFrame.java` | `[DONE]` | extracted viewer window/controller (input + session loop orchestration) |
| `src/main/java/airbattle/viewer/RenderPanel.java` | `[DONE]` | extracted software 3D render surface + HUD/MFD/HMD drawing pipeline |
| `src/main/java/airbattle/model/SimulationEngine.java` | `[DONE]` | main update pipeline |
| `src/main/java/airbattle/model/Sensors.java` | `[DONE]` | radar/passive sensing + exposure |
| `src/main/java/airbattle/model/Tracking.java` | `[DONE]` | track fusion and lifecycle |
| `src/main/java/airbattle/model/NetworkOps.java` | `[DONE]` | datalink publish/deliver behavior |
| `src/main/java/airbattle/model/EwOps.java` | `[DONE]` | deception false targets, track confusion, intrusion/probing trust contest |
| `src/main/java/airbattle/model/Weapons.java` | `[DONE]` | launch gate + support-chain behavior |
| `src/main/java/airbattle/model/Scenarios.java` | `[DONE]` | scenario catalog + builders (CN/EN briefing metadata + runtime presets) |
| `src/main/java/airbattle/model/ScenarioCatalogService.java` | `[DONE]` | scenario catalog listing/info/default-duration query helper |
| `src/main/java/airbattle/model/SimulationRunner.java` | `[DONE]` | public façade between CLI and model internals |
| `src/main/java/airbattle/model/LiveControlService.java` | `[DONE]` | live control mutators/query helpers (flight/radar/jammer/entity selection) |
| `src/main/java/airbattle/model/LiveSessionService.java` | `[DONE]` | live-session orchestration helpers (ticks/snapshot cursor/initial side counts) |
| `src/main/java/airbattle/model/SnapshotAssembler.java` | `[DONE]` | stable live snapshot assembly façade |
| `src/main/java/airbattle/model/LiveSnapshotAssembler.java` | `[DONE]` | live snapshot assembler for core/derived/debug payload construction |
| `src/main/java/airbattle/model/RunReportService.java` | `[DONE]` | stable run-report assembly façade |
| `src/main/java/airbattle/model/RunReportAssembler.java` | `[DONE]` | batch report assembler (side/event/mission metric rollups) |
| `src/main/java/airbattle/model/PlayableLoop.java` | `[DONE]` | interactive playable command loop + mission win/lose |
| `src/main/java/airbattle/model/TacticalView.java` | `[DONE]` | ASCII tactical rendering (play-mode map/HUD) |
| `src/main/java/airbattle/model/MissionScoring.java` | `[DONE]` | scenario-specific weighted objectives and mission score model |
| `src/main/java/airbattle/model/TrackDebugView.java` | `[DONE]` | shared track debug/provenance formatting helpers |
| `src/main/java/airbattle/model/Enums.java` | `[DONE]` | shared enum set (refactor split) |
| `src/main/java/airbattle/model/Components.java` | `[DONE]` | core component data (refactor split) |
| `src/main/java/airbattle/model/Contacts.java` | `[DONE]` | measurement/track/missile/event models |
| `src/main/java/airbattle/model/WorldState.java` | `[DONE]` | entity/world/sim state containers |
| `src/main/java/airbattle/model/EventLogs.java` | `[DONE]` | typed event log helper |
| `src/main/java/airbattle/model/EventLogFormatter.java` | `[DONE]` | shared event-log text formatting for batch/live views |
| `src/main/java/airbattle/model/EventTimelineView.java` | `[DONE]` | filtered event timeline diagnostics for terminal mode |
| `src/main/java/airbattle/model/EwDiagnosticsView.java` | `[DONE]` | human-readable EW diagnostic/advisor summary rendering |
| `src/test/java/airbattle/model/RegressionScenarioChecks.java` | `[DONE]` | shared regression assertions |
| `src/test/java/airbattle/model/RegressionScenariosJunitTest.java` | `[DONE]` | JUnit5 regression entry |
| `src/test/java/airbattle/model/RegressionScenariosMain.java` | `[DONE]` | offline fallback regression entry |
