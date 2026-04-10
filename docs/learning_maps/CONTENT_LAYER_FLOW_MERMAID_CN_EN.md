# Content Layer Flow (CN + EN)

This file explains how scenario content is organized and consumed at runtime.  
本文件说明场景内容如何组织，并在运行时被读取与使用。

## 1) Catalog Pipeline / 内容目录管线

```mermaid
flowchart TD
    A[Scenarios static registry\n场景静态注册表] --> B[ScenarioMeta\n标题/简报/难度/标签/推荐阵营/默认时长]
    A --> C[ScenarioBuilder\n实体初始化工厂]
    B --> D[SimulationRunner ScenarioInfo API]
    C --> E[SimulationEngine initial world]
    D --> F[Main --list-scenarios]
    D --> G[Main --scenario-info <key>]
    D --> K[Main --export-catalog-json <path>]
    D --> H[PlayableLoop brief]
    B --> I[MissionScoring preset mapping]
    B --> J[Default mission duration when --duration omitted]
```

## 2) Runtime Use / 运行时使用

```mermaid
sequenceDiagram
    participant User as User
    participant CLI as Main
    participant Runner as SimulationRunner
    participant Catalog as Scenarios
    participant Engine as SimulationEngine

    User->>CLI: --scenario passive_hunter
    CLI->>Runner: hasScenario / defaultDurationForScenario
    Runner->>Catalog: lookup metadata + builder
    CLI->>Runner: runScenario/playScenarioInteractive
    Runner->>Catalog: buildScenario(key)
    Runner->>Engine: new SimulationEngine(entities, seed)
    Engine-->>Runner: SimulationState
    Runner-->>CLI: summary/snapshot/events
```

## 3) What D Added / D阶段新增内容

- CN: 场景从“仅 key”升级为“可读内容条目（中英标题与简报）”。  
- EN: Scenarios were upgraded from key-only entries to readable content entries with bilingual briefings.

- CN: 增加内容查询接口，支持快速选关和说明查看。  
- EN: Added content discovery APIs for fast scenario browsing and briefing lookup.

- CN: 默认任务时长与任务评分模板由场景目录驱动，减少硬编码分叉。  
- EN: Default duration and mission preset are now catalog-driven to reduce hardcoded drift.

- CN: 新增目录 JSON 导出入口（`--export-catalog-json`），可供外部工具链直接消费内容元数据。  
- EN: Added catalog JSON export (`--export-catalog-json`) so external tooling can consume scenario metadata directly.
