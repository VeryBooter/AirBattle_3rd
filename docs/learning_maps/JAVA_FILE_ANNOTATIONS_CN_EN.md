# Java File Annotations (CN + EN)

This document annotates **all `.java` files** in the repo so you can read the codebase quickly.
本文件对仓库中**全部 `.java` 文件**进行标注，帮助你快速看懂代码。

## Quick Index / 快速索引

| File | EN (What it does) | 中文（作用） |
|---|---|---|
| `src/main/java/airbattle/Main.java` | CLI entry; parses flags and starts run/play/play-3d mode. | 命令行入口；解析参数并启动批量运行/交互模式/3D模式。 |
| `src/main/java/airbattle/Config.java` | Loads and validates all tunable parameters from properties. | 从配置文件加载并校验所有可调参数。 |
| `src/main/java/airbattle/Math3D.java` | Shared math/vector helpers used by model and sensors. | 共享数学与向量工具。 |
| `src/main/java/airbattle/ReportWriters.java` | Exports run reports/catalog as JSON and Markdown files. | 将运行报告/场景目录导出为 JSON 与 Markdown 文件。 |
| `src/main/java/airbattle/UserDataStore.java` | Versioned user-data migration and run-history persistence. | 版本化用户数据迁移与运行历史持久化。 |
| `src/main/java/airbattle/campaign/CampaignStateStore.java` | Campaign savegraph schema, migration, and mission-history persistence. | 战役存档图版本、迁移与任务历史持久化。 |
| `src/main/java/airbattle/campaign/ThreatLibrary.java` | Data-driven threat routing and enemy doctrine adaptation for campaign progression. | 战役进程中的数据驱动威胁分支路由与敌方条令适应。 |
| `src/main/java/airbattle/AssetManager.java` | Data-driven asset manifest loader + depth-based LOD glyph resolver with fallback. | 数据驱动资源清单加载器 + 基于深度的 LOD 图元解析器（含回退）。 |
| `src/main/java/airbattle/Battle3DViewer.java` | 3D tactical viewer (camera, HUD, overlays, controls). | 3D战术观察器（相机、HUD、叠层、按键控制）。 |
| `src/main/java/airbattle/model/Enums.java` | Central enums: radar modes, source types, event types, etc. | 核心枚举：雷达模式、来源类型、事件类型等。 |
| `src/main/java/airbattle/model/Components.java` | ECS-like component data blocks for sensors/network/EW/weapon/doctrine. | 类 ECS 组件数据定义。 |
| `src/main/java/airbattle/model/WorldState.java` | Entity and simulation runtime state containers. | 实体与仿真运行时状态容器。 |
| `src/main/java/airbattle/model/Contacts.java` | Measurement/track/missile/event data structures. | 测量、航迹、导弹、事件等数据结构。 |
| `src/main/java/airbattle/model/EventLogs.java` | Helper to append structured events to event log. | 结构化事件日志写入工具。 |
| `src/main/java/airbattle/model/EventTimelineView.java` | Terminal timeline rendering for filtered event diagnostics. | 终端事件时间线渲染（支持过滤诊断）。 |
| `src/main/java/airbattle/model/Scenarios.java` | Scenario catalog + factory definitions (metadata, briefings, builders). | 场景目录与构建工厂（元数据、简报、构建器）。 |
| `src/main/java/airbattle/model/Sensors.java` | Radar/passive sensing and exposure updates. | 主动/被动探测与暴露度更新。 |
| `src/main/java/airbattle/model/Tracking.java` | Track ingestion, fusion, aging, and remote-track conversion. | 航迹融合、老化衰减、远程航迹转换。 |
| `src/main/java/airbattle/model/NetworkOps.java` | Datalink publish/deliver with latency/dropout. | 数据链发布/投递（含延迟和丢包）。 |
| `src/main/java/airbattle/model/EwOps.java` | Advanced EW contest: false targets, track confusion, intrusion/probing trust attacks. | 高级电磁对抗：假目标、航迹混淆、入侵/探测信任攻击。 |
| `src/main/java/airbattle/model/Weapons.java` | Launch gate and missile support-chain state machine. | 发射门限与导弹支持链状态机。 |
| `src/main/java/airbattle/model/MissionScoring.java` | Objective presets and mission score evaluation. | 任务目标模板与评分计算。 |
| `src/main/java/airbattle/model/SimulationEngine.java` | Core fixed-tick simulation pipeline. | 固定步长仿真核心管线。 |
| `src/main/java/airbattle/model/TrackDebugView.java` | Formats track source badges (`RDR/PRF/RMT` etc.). | 航迹来源徽标格式化工具。 |
| `src/main/java/airbattle/model/TacticalView.java` | ASCII tactical map for terminal mode. | 终端 ASCII 战术图。 |
| `src/main/java/airbattle/model/PlayableLoop.java` | Interactive terminal command loop and mission flow. | 交互式终端可玩循环。 |
| `src/main/java/airbattle/model/SimulationRunner.java` | Public facade exposing run/live-session snapshots and control APIs. | 对外门面：运行、实时快照、控制接口。 |
| `src/test/java/airbattle/model/RegressionScenarioChecks.java` | Scenario regression assertions (core + flight + snapshot checks). | 回归断言集合（核心机制+飞行动力学+快照）。 |
| `src/test/java/airbattle/model/RegressionScenariosJunitTest.java` | JUnit wrapper to run regression checks. | JUnit 测试入口封装。 |
| `src/test/java/airbattle/model/RegressionScenariosMain.java` | Main-method fallback runner for regressions. | 主函数回归入口（无 JUnit 环境时使用）。 |

## Read Order / 推荐阅读顺序

1. `Main.java` → `Config.java` → `SimulationRunner.java` → `ReportWriters.java` → `UserDataStore.java` → `campaign/CampaignStateStore.java` → `campaign/ThreatLibrary.java`
2. `SimulationEngine.java` (main tick loop)
3. `Sensors.java` → `EwOps.java` → `Tracking.java` → `NetworkOps.java` → `Weapons.java`
4. `MissionScoring.java` + `Scenarios.java`
5. UI surfaces: `PlayableLoop.java` / `Battle3DViewer.java` / `TacticalView.java`
6. Tests: `RegressionScenarioChecks.java`

---

## Detailed Annotations / 逐文件详细标注

### `src/main/java/airbattle/Main.java`
- EN: Top-level CLI dispatcher.
- 中文: 顶层命令行调度器。
- Key methods:
- `main(String[] args)`: Parses flags and chooses batch run, terminal play, or 3D play.
- `parseFlags(String[] args)`: Converts CLI args into key-value map.
- `validateAssets(...)`: Validates asset manifest + LOD + mesh/polygon renderability.
- `optionalPathArg(...)`: Guards export/report path flags (`--report-json`, `--report-md`, `--export-catalog-json`).
- `--migrate-user-data` / `--history [n]`: user-data migration and run-history inspection entrypoints.
- `--campaign-*`: campaign savegraph init/status/history, next-mission suggestion, roadmap/path replay outputs, auto mission pick, and mission record entrypoints.
- `printUsage()`: Prints all supported command options.

### `src/main/java/airbattle/Config.java`
- EN: Strongly-typed config object built from `configs/default.properties`.
- 中文: 从 `configs/default.properties` 构建的强类型配置对象。
- Key methods:
- `load(Path path)`: Loads all config sections (`radar/track/ew/network/missile/flight`).
- `validate(Config c)`: Range and consistency checks.
- Records:
- `Radar/Track/Ew/Network/Missile/Flight`: Parameter groups used by simulation modules.

### `src/main/java/airbattle/Math3D.java`
- EN: Basic vector math and clamp/noise utilities.
- 中文: 向量与截断/噪声工具。
- Key methods:
- `add/sub/scale/magnitude/distance`: Core vector operations.
- `clamp(...)`: Value limiting helper.
- `withNoise(...)`: Gaussian perturbation for measurement uncertainty.

### `src/main/java/airbattle/ReportWriters.java`
- EN: Productization export utility for run reports and scenario catalogs.
- 中文：产品化导出工具，用于运行报告与场景目录文件输出。
- Key methods:
- `writeRunReportJson(...)`: Writes structured post-run telemetry JSON.
- `writeRunReportMarkdown(...)`: Writes human-readable mission report markdown.
- `writeScenarioCatalogJson(...)`: Exports CN+EN scenario metadata for tooling.

### `src/main/java/airbattle/UserDataStore.java`
- EN: Handles user-data schema initialization/migration and run-history append/tail operations.
- 中文：负责用户数据版本初始化/迁移，以及运行历史追加与读取。
- Key methods:
- `initializeOrMigrate(...)`: Ensures schema compatibility and upgrades legacy `history.log`.
- `appendRunReport(...)`: Persists one run summary record to `run_history.jsonl`.
- `tailHistory(...)`: Reads last N records for CLI diagnostics.

### `src/main/java/airbattle/campaign/CampaignStateStore.java`
- EN: Campaign savegraph storage with schema migration and mission-by-mission progression persistence.
- 中文：战役存档图存储层，支持版本迁移与逐任务进度持久化。
- Key methods:
- `initializeOrMigrate(...)`: Initializes profile savegraph or migrates legacy campaign state.
- `planNextMission(...)` / `renderNextMission(...)`: Computes and prints next mission from threat/tier progression state.
- `renderRoadmap(...)` / `renderRoadmapMermaid(...)`: Prints campaign unlock tree in text and mermaid forms.
- `renderPathReplay(...)`: Renders recent campaign mission path replay from persistent history.
- `recordMission(...)`: Writes one mission outcome into campaign state + `campaign_history.jsonl`.
- `loadSnapshot(...)` / `tailHistory(...)`: Reads campaign status and recent mission history.

### `src/main/java/airbattle/campaign/ThreatLibrary.java`
- EN: Campaign branch/doctrine engine with data-driven scenario routes (`configs/campaign_threat_library.properties`).
- 中文：战役分支/条令引擎，使用数据文件驱动场景路由（`configs/campaign_threat_library.properties`）。
- Key methods:
- `adaptDoctrine(...)`: Updates persistent enemy doctrine and adaptation/bias values per mission result.
- `plan(...)`: Selects next branch + scenario using mission outcome, threat, tier, and doctrine state.

### `src/main/java/airbattle/AssetManager.java`
- EN: Loads `assets/manifest.properties`, supports lightweight mesh-file import (`assets/meshes/*.mesh`), and resolves entity/missile glyph specs with near/mid/far LOD switching.
- 中文：加载 `assets/manifest.properties`，支持轻量 mesh 文件导入（`assets/meshes/*.mesh`），并按近/中/远 LOD 自动切换实体与导弹图元。
- Key methods:
- `load(Path)`: Parse manifest into asset/category + LOD mappings.
- `loadDefaultOrFallback()`: Safe startup path for viewer.
- `resolveEntityAsset(category, depthM)` / `resolveMissileAsset(depthM)`: Runtime depth-aware glyph lookup APIs.

### `src/main/java/airbattle/Battle3DViewer.java`
- EN: Swing-based 3D tactical viewer with camera modes and tactical overlays.
- 中文: 基于 Swing 的 3D 战术观察器，含相机模式与战术叠层。
- Main parts:
- `run(...)`: Launch entry.
- `ViewerFrame`: Session ticking + key bindings + mode/layer toggles.
- `RenderPanel`: Actual drawing (terrain, tracks, missiles, HMD/MFD, legend, HUD).
- `Camera`: World-to-screen projection helpers.
- Notable overlays:
- Track uncertainty sigma rings and provenance badges.
- HMD threat cue and MFD panels.

### `src/main/java/airbattle/model/Enums.java`
- EN: Shared enum vocabulary for all modules.
- 中文: 全模块共享枚举字典。
- Includes:
- `RadarMode`, `EmconState`, `JamMode`, `SourceType`
- `TrackState`, `SeekerType`, `MissilePhase`, `EventType`

### `src/main/java/airbattle/model/Components.java`
- EN: Component data definitions attached to entities.
- 中文: 挂载到实体上的组件数据定义。
- Includes sensor, EW, network, weapon, doctrine components.

### `src/main/java/airbattle/model/WorldState.java`
- EN: Runtime mutable state for entities and global simulation.
- 中文: 实体与全局仿真的可变运行时状态。
- Important fields:
- Entity control: `throttleCommand`, `turnRateCommandDegPerS`, `climbRateCommandMps`.
- Flight metrics: `lastTurnEnvelope`, `lastNormalLoadG`, `lastSpecificExcessAccelMps2`, `lastAirDensityRatio`.
- Global containers: `entities`, `missiles`, `networkQueue`, `eventLog`, `superiority`.

### `src/main/java/airbattle/model/Contacts.java`
- EN: Data carriers for measurements, tracks, missile runtime, superiority snapshots, and logs.
- 中文: 测量、航迹、导弹状态、优势快照、事件日志的数据载体。
- Includes:
- `Measurement`, `Track`, `TrackManagerComponent`, `MissileState`, `LocalSuperioritySnapshot`, `EventLogRecord`.

### `src/main/java/airbattle/model/EventLogs.java`
- EN: Single helper to append structured event records.
- 中文: 统一结构化事件写入工具。
- Key method:
- `add(...)`: Creates and appends one typed event with key-value details.

### `src/main/java/airbattle/model/EventTimelineView.java`
- EN: Compact timeline formatter used by terminal `timeline` command.
- 中文: 供终端 `timeline` 命令使用的紧凑时间线格式化工具。
- Key method:
- `render(...)`: Aggregates by category, type, second-bucket, and latest events.

### `src/main/java/airbattle/model/Scenarios.java`
- EN: Scenario content catalog (metadata) and scenario builders.
- 中文: 场景内容目录（元数据）与场景构建器。
- Key methods:
- `cleanIntercept()`, `jammerEscort()`, `networkDegradation()`, `multiSourceFusion()`
- `deceptionConfusion()`, `networkIntrusion()`, `ewMultiVector()`
- `buildScenario(String name)`, `listScenarioNames()`

### `src/main/java/airbattle/model/Sensors.java`
- EN: Sensing and exposure subsystem.
- 中文: 传感与暴露度子系统。
- Key methods:
- `radarMeasurements(...)`: Active sensing outputs uncertain measurements.
- `passiveMeasurements(...)`: Passive RF detections and bearing-informed contacts.
- `computeJammingPressure(...)`: EW pressure estimation.
- `updateExposure(...)`: Emission-driven exposure accumulation.

### `src/main/java/airbattle/model/Tracking.java`
- EN: Track filter logic and lifecycle transitions.
- 中文: 航迹滤波逻辑与状态迁移。
- Key methods:
- `ingestMeasurement(...)`: Update/create track from one measurement.
- `ageTracks(...)`: Increase staleness, decay quality, remove dead tracks.
- `snapshotForNetwork(...)`: Build delayed network copy.
- `measurementFromRemoteTrack(...)`: Convert remote track back to ingestible measurement.

### `src/main/java/airbattle/model/NetworkOps.java`
- EN: Datalink simulation with latency and dropout behavior.
- 中文: 含延迟与丢包的数据链模拟。
- Key methods:
- `publishTracks(...)`: Build outbound track messages.
- `deliverTracks(...)`: Deliver due messages and trigger remote fusion updates.

### `src/main/java/airbattle/model/EwOps.java`
- EN: Advanced EW contest layer between sensing and networking.
- 中文: 位于传感与网络之间的高级电磁对抗层。
- Key methods:
- `applyRadarDeceptionAndConfusion(...)`: Injects deception false targets and identity-swap confusion on radar measurements.
- `updateNetworkIntrusionAndProbing(...)`: Models probing/intrusion pressure, trust decay/recovery, staged escalation, and intrusion events.
- `remoteTrustScale(...)`: Converts trust state into remote-fusion confidence scaling.
- `jamMode*` helpers: Differentiates EW behavior by jammer mode profile (`SPOT/BARRAGE/SWEEP/ESCORT/STANDOFF/FOLLOWER`).

### `src/main/java/airbattle/model/Weapons.java`
- EN: Missile employment logic and in-flight support chain updates.
- 中文: 导弹发射逻辑与在途支持链更新。
- Key methods:
- `tryLaunchMissiles(...)`: Launch if fire-control gate and ammo constraints are met.
- `updateMissiles(...)`: Phase transitions, support loss handling, terminal result.

### `src/main/java/airbattle/model/MissionScoring.java`
- EN: Mission objective presets and weighted score calculation.
- 中文: 任务目标模板与加权评分模型。
- Key methods:
- `presetForScenario(...)`: Select objective set by scenario.
- `evaluate(...)`: Compute total score + objective contributions + thresholds.
- `victoryThreshold(...)`, `defeatThreshold(...)`: Outcome boundaries.

### `src/main/java/airbattle/model/SimulationEngine.java`
- EN: Core fixed-timestep pipeline.
- 中文: 固定时间步核心仿真管线。
- Tick order (`step()`):
- Kinematics/flight integration
- Exposure update
- Sensor measurements
- Track ingest/fusion/aging
- Network publish/deliver
- Local superiority update
- Doctrine behavior
- EW doctrine profile auto/manual switching
- Weapon launch and missile updates
- `run(durationS)`: Batch stepping.
- `summarizeState(...)`: Human-readable scenario summary.

### `src/main/java/airbattle/model/TrackDebugView.java`
- EN: Shared formatter for track source badges.
- 中文: 航迹来源徽标的统一格式化。
- Key method:
- `sourceSummary(Set<SourceType>)` → e.g. `RDR+PRF+RMT`.

### `src/main/java/airbattle/model/TacticalView.java`
- EN: Terminal-mode ASCII tactical map rendering.
- 中文: 终端模式 ASCII 战术图渲染。
- Key method:
- `render(...)`: Builds grid, center axes, entities and track symbols.

### `src/main/java/airbattle/model/PlayableLoop.java`
- EN: Terminal interactive gameplay shell.
- 中文: 终端交互式可玩外壳。
- Key responsibilities:
- Parses commands (`radar`, `throttle`, `turn`, `climb`, `jammer`, `emcon`, `step`, `auto`, etc.).
- Advances simulation in turn chunks.
- Displays status/objectives/events/tactical map.
- Evaluates mission outcome.

### `src/main/java/airbattle/model/SimulationRunner.java`
- EN: Public boundary between UI/CLI and model internals.
- 中文: UI/CLI 与模型内部之间的公共边界层。
- Key APIs:
- `runScenario(...)`: Batch simulation result.
- `runScenarioReport(...)`: Structured post-run report payload (side stats + event counts + mission score).
- `playScenarioInteractive(...)`: Terminal play entry.
- `createLiveSession(...)`: Real-time controllable session.
- `LiveSession.snapshot(...)`: Builds UI-safe snapshots (`Entity/Track/Missile/Side/Objective`).

### `src/test/java/airbattle/model/RegressionScenarioChecks.java`
- EN: Full regression suite assertions.
- 中文: 回归测试核心断言集合。
- Covers:
- Detection/tracking/network/EW baselines.
- Mission scoring consistency.
- Flight model behavior (turn, climb, envelope, altitude effects, energy trade).
- Snapshot normalization and payload checks.

### `src/test/java/airbattle/model/RegressionScenariosJunitTest.java`
- EN: JUnit wrapper that calls `RegressionScenarioChecks.runAll()`.
- 中文: JUnit 封装入口，调用 `runAll()`。

### `src/test/java/airbattle/model/RegressionScenariosMain.java`
- EN: Main-method regression runner (useful when JUnit is unavailable).
- 中文: 主函数回归入口（无 JUnit 时可直接运行）。

---

## “Where should I edit?” / “我该改哪个文件？”

- Want to add new command/UI control?
- Edit `Main.java`, `PlayableLoop.java`, or `Battle3DViewer.java`.
- 想加命令或交互？
- 改 `Main.java`、`PlayableLoop.java`、`Battle3DViewer.java`。

- Want to change sensing/tracking realism?
- Edit `Sensors.java` and `Tracking.java`.
- 想改侦测与航迹真实度？
- 改 `Sensors.java` 与 `Tracking.java`。

- Want to tune missile behavior?
- Edit `Weapons.java` and config missile keys.
- 想调导弹行为？
- 改 `Weapons.java` + 配置中的 missile 参数。

- Want to tune flight/energy behavior?
- Edit `SimulationEngine.java`, entity defaults in `WorldState.java`, and `Config.flight.*`.
- 想调飞行/能量模型？
- 改 `SimulationEngine.java`、`WorldState.java` 默认值与 `Config.flight.*`。

- Want to change persistence/install behavior?
- Edit `UserDataStore.java`, `Main.java`, and scripts in `scripts/install_local.sh` / `scripts/update_local.sh`.
- 想改存档兼容或安装更新行为？
- 改 `UserDataStore.java`、`Main.java`，以及 `scripts/install_local.sh` / `scripts/update_local.sh`。
