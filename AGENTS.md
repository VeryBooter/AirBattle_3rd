# AGENTS.md

## Scope / 项目边界
- This repository is currently an **authoritative simulation core + debug/playable viewer**.
- 当前仓库定位是：**权威仿真内核 + 调试/可玩观察器**。
- Do not treat it as a full polished game product unless explicitly requested.
- 未被明确要求前，不按“完整商业成品游戏”方向扩张。

## Default Work Mode / 默认工作模式
- Make **small, testable, bounded** changes.
- 采用**小步、可验证、边界清晰**的修改方式。
- One task = one theme. Allowed themes:
  - truth boundary cleanup
  - architecture split/refactor
  - scenario externalization pipeline
  - HUD/UX declutter
- 一次任务只改一个主题（真值边界 / 架构拆分 / 场景外置 / HUD减法）。

## Anti-Sprawl Rules / 防扩张规则
- Do not add broad new features unless explicitly requested.
- 未明确要求时，禁止新增大面积功能。
- Do not add new scenarios, new EW branches, or new UI subsystems as side quests.
- 禁止把“顺手扩功能”当默认行为。
- Prefer reduction and consolidation over adding overlays/panels/commands.
- 优先做收束和简化，而不是继续堆界面层与指令层。

## Truth Boundary Rules / 真值边界规则
- Viewer presentation must not fabricate simulation truth.
- 视图层不得伪造仿真真值。
- Any illustrative rendering must be clearly marked as illustrative-only.
- 若必须使用示意渲染，必须明确标注 `illustrative_only` 语义。
- Snapshot/export paths should prioritize authoritative state from simulation data structures.
- 快照与导出优先使用仿真权威状态，不做“看起来像”的替代。

## Verification Commands / 验证命令
Run these before finishing any code task:

```bash
./gradlew test
./gradlew check
```

If either fails:
- Fix only what is required for the current task.
- Re-run the same commands until green.
- If environment/network blocks Gradle, record the failure reason and run project fallback tests when available.

## Definition of Done (Required) / 完成定义（必填）
Before implementing, define DoD in the task note:
- Exact files/modules in scope
- Behavior expected after change
- Verification commands and pass criteria
- Explicit non-goals

No DoD, no implementation.
没有 DoD，不开工。

## Change Hygiene / 变更卫生
- Do not modify unrelated files.
- 不改无关文件。
- Preserve existing behavior unless the task explicitly changes behavior.
- 非任务要求不改变既有行为。
- Keep commits/review units surgical and easy to verify.
- 变更应可审计、可回滚、可复现。
