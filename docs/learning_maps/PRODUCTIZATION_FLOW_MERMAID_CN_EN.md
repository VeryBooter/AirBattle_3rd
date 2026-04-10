# Productization Flow (CN + EN)

This file shows how D/E tooling turns simulation code into repeatable outputs.
本文件展示 D/E 工具链如何把仿真代码转化为可重复交付产物。

## 1) Product Check Pipeline / 产品校验流水线

```mermaid
flowchart TD
    A[gradlew productCheck] --> B[check<br/>tests + java annotation + architecture boundary]
    A --> C[assetManifestCheck<br/>scripts/check_assets.sh]
    A --> D[productSmoke<br/>scripts/product_smoke.sh]
    D --> E[run_scenario --report-json/--report-md]
    D --> F[run_scenario --export-catalog-json]
    E --> G[build/reports/product/*.json *.md]
    F --> H[build/reports/product/scenario_catalog.json]
```

## 2) Release Staging / 发布归档

```mermaid
flowchart TD
    A[gradlew releaseBundle] --> B[dependsOn productCheck]
    A --> C[distZip]
    C --> D[build/distributions/*.zip]
    B --> E[build/reports/product/*]
    D --> F[build/release]
    E --> F
```

## 3) CLI Report Export / 命令行报告导出

```mermaid
sequenceDiagram
    participant U as User
    participant M as Main
    participant R as SimulationRunner
    participant W as ReportWriters
    participant O as Output Files

    U->>M: --scenario clean_intercept --report-json ... --report-md ...
    M->>R: runScenarioReport(...)
    R-->>M: RunReport (summary + side stats + event counts)
    M->>W: writeRunReportJson / writeRunReportMarkdown
    W-->>O: report.json + report.md
```

## 4) User Data Migration + Local Install/Update / 用户数据迁移与本地安装更新

```mermaid
flowchart TD
    A[scripts/install_local.sh] --> B[extract offline bundle]
    B --> C[local_install/app]
    C --> D[local_install/run.sh]
    D --> E[run.sh passes --user-data-dir local_install/shared/user_data]

    F[scripts/update_local.sh] --> G[backup previous app]
    G --> A
    G --> H[retain newest 3 backups]

    I[Main --migrate-user-data] --> J[UserDataStore.initializeOrMigrate]
    J --> K[user_data/meta.properties schema_version]
    J --> L[user_data/run_history.jsonl]
    J --> M[migrate legacy history.log -> history.log.migrated]
```

## 5) Campaign Savegraph Loop / 战役存档循环

```mermaid
flowchart TD
    A[Main --campaign-init] --> B[CampaignStateStore.initializeOrMigrate]
    B --> C[user_data/campaign/<profile>/campaign_state.properties]

    D[Main --campaign-status --campaign-history N] --> E[CampaignStateStore.loadSnapshot + tailHistory]
    E --> F[status + recent campaign missions]

    G[Main --campaign-next] --> H[CampaignStateStore.planNextMission]
    H --> H2[ThreatLibrary.plan + configs/campaign_threat_library.properties]
    H2 --> I[print suggested scenario + CN/EN rationale + doctrine/branch]

    J0[Main --campaign-roadmap] --> J1[CampaignStateStore.renderRoadmap]
    J0a[Main --campaign-roadmap-mermaid] --> J2[CampaignStateStore.renderRoadmapMermaid]
    J0b[Main --campaign-path N] --> J3[CampaignStateStore.renderPathReplay]

    J[Main --campaign --campaign-auto] --> K[planNextMission auto pick scenario+duration]
    K --> L[SimulationRunner.runScenarioReport]
    L --> M[CampaignStateStore.recordMission + ThreatLibrary.adaptDoctrine]
    M --> C
    M --> N[user_data/campaign/<profile>/campaign_history.jsonl]
```
