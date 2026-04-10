# Productization Baseline (CN + EN)

This document defines the D/E delivery baseline for turning the simulation into a shippable artifact.
本文件定义 D/E 交付基线，用于把仿真工程变成可交付产物。

## Scope / 范围

- D (Content Layer): data-driven content + discoverability + asset validation/export hooks.
- D（内容层）：数据驱动内容 + 可检索入口 + 资产校验/导出钩子。
- E (Productization): repeatable verification, report export, and release packaging.
- E（产品化）：可重复验证、报告导出、发布打包。

## CLI Outputs / 命令行产出

1. `--validate-assets`
- EN: validates manifest, LOD switching, and mesh/polygon renderability.
- 中文：校验清单、LOD 切换以及 mesh/多边形可渲染性。

2. `--report-json <path>` / `--report-md <path>`
- EN: exports one simulation run as machine-readable JSON and human-readable markdown.
- 中文：将单次仿真导出为机器可读 JSON 与人类可读 Markdown。

3. `--export-catalog-json <path>`
- EN: exports CN+EN scenario catalog metadata for launcher/tooling usage.
- 中文：导出中英双语场景目录元数据，供启动器/工具链使用。

4. `--migrate-user-data` / `--history [n]` / `--user-data-dir <path>`
- EN: initializes/migrates versioned user-data schema and inspects persistent run-history records.
- 中文：初始化/迁移版本化用户数据，并查看持久化运行历史记录。

5. `--campaign-init` / `--campaign-status` / `--campaign-history [n]` / `--campaign-next` / `--campaign-roadmap` / `--campaign-roadmap-mermaid` / `--campaign-path [n]` / `--campaign-auto` / `--campaign`
- EN: initializes campaign savegraph, prints campaign status/history, suggests next mission, prints unlock roadmap (text/mermaid), replays recent campaign path, auto-picks scenario from progression, and records current run into campaign progression.
- 中文：初始化战役存档图，输出战役状态/历史，给出下一任务建议，打印解锁路线图（文本/mermaid），回放近期战役路径，按战役进度自动选关，并将当前任务写入战役进度。
- EN: campaign progression routing is data-driven via `configs/campaign_threat_library.properties`.
- 中文：战役进程路由可由 `configs/campaign_threat_library.properties` 数据驱动配置。

## Scripts / 脚本

1. `scripts/check_assets.sh`
- EN: fast manifest + renderability gate.
- 中文：快速资源清单与可渲染性闸门。

2. `scripts/product_smoke.sh`
- EN: smoke scenarios + report exports to `build/reports/product`.
- 中文：冒烟场景执行并将报告导出到 `build/reports/product`。

3. `scripts/product_check.sh`
- EN: regression checks + product smoke export.
- 中文：回归校验 + 产品冒烟导出。

4. `scripts/release_bundle.sh`
- EN: product check + distZip + stage artifacts into `build/release` (with offline `javac/jar` fallback if Gradle download is unavailable).
- 中文：产品校验 + distZip 打包并归档到 `build/release`（若 Gradle 下载不可用，自动回退到本地 `javac/jar` 离线打包）。

5. `scripts/install_local.sh`
- EN: installs offline bundle to a local folder and creates a launcher wired to persistent user-data.
- 中文：将离线包安装到本地目录，并生成绑定持久化用户数据的启动脚本。

6. `scripts/update_local.sh`
- EN: updates local install with backup retention while preserving user-data.
- 中文：执行本地更新，保留备份并保持用户数据不丢失。

## Gradle Tasks / Gradle 任务

1. `assetManifestCheck`
- EN: calls `scripts/check_assets.sh`.
- 中文：调用 `scripts/check_assets.sh`。

2. `productSmoke`
- EN: runs smoke export pipeline.
- 中文：执行冒烟导出流程。

3. `productCheck`
- EN: aggregate gate (`check` + `assetManifestCheck` + `productSmoke`).
- 中文：总闸门（`check` + `assetManifestCheck` + `productSmoke`）。

4. `releaseBundle`
- EN: builds release zip and stages bundle artifacts.
- 中文：生成发布 zip 并归档发布产物。

5. `installLocal`
- EN: runs release pipeline and installs offline bundle into `./local_install`.
- 中文：执行发布流水线并安装离线包到 `./local_install`。

6. `updateLocal`
- EN: runs release pipeline and updates `./local_install` with backup retention.
- 中文：执行发布流水线并更新 `./local_install`，保留滚动备份。

## Output Layout / 产物目录结构

- `build/reports/product/`
- `clean_intercept_report.json`
- `clean_intercept_report.md`
- `ew_multi_vector_report.json`
- `ew_multi_vector_report.md`
- `scenario_catalog.json`

- `build/release/`
- distribution zip(s) from `distZip`
- `reports/` copy of product smoke outputs

- `user_data/` (runtime generated)
- `meta.properties` schema metadata
- `run_history.jsonl` persistent run summaries
- `campaign/<profile>/campaign_state.properties`
- `campaign/<profile>/campaign_history.jsonl`
- EN: state/history now include doctrine adaptation fields (e.g., `enemy_doctrine_key`, `enemy_adaptation_level`, `network_threat_bias`, `deception_threat_bias`, `next_branch_key`).
- 中文：状态/历史现包含条令适应字段（如 `enemy_doctrine_key`、`enemy_adaptation_level`、`network_threat_bias`、`deception_threat_bias`、`next_branch_key`）。

## Notes / 说明

- EN: Art-grade cockpit/terrain final assets are still a content production task, but the ingestion/validation/export pipeline is now in place.
- 中文：最终“美术级”驾驶舱/地形资产仍属于内容生产任务，但资源接入、校验与导出管线已就位。
