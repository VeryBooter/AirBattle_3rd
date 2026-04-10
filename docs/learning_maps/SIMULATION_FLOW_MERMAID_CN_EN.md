# AirBattle Flowcharts (Mermaid, CN + EN)

This file provides visual flowcharts to understand the project runtime.
本文件用流程图展示项目运行路径，便于快速理解代码。

## 1) Runtime Entry Flow / 运行入口流程

```mermaid
flowchart TD
    A[CLI: Main.main] --> B[Load Config]
    B --> C{Mode}
    C -->|batch| D[SimulationRunner.runScenario]
    C -->|play| E[SimulationRunner.playScenarioInteractive]
    C -->|play-3d| F[Battle3DViewer.run]

    D --> G[SimulationEngine.run(duration)]
    E --> H[PlayableLoop]
    F --> I[LiveSession + Swing Timer]

    H --> J[step/auto commands]
    I --> K[LiveSession.stepTicks]

    J --> L[SimulationEngine.step]
    K --> L
    L --> M[Snapshot/Status/Event Output]
```

## 2) Simulation Tick Pipeline / 仿真 Tick 管线

```mermaid
flowchart TD
    S0[SimulationEngine.step] --> S1[integrateKinematics / flight model]
    S1 --> S2[Sensors.updateExposure]
    S2 --> S3[radarMeasurements]
    S2 --> S4[passiveMeasurements]
    S3 --> S5[processMeasurements]
    S4 --> S5
    S5 --> S6[NetworkOps.publishTracks]
    S6 --> S7[NetworkOps.deliverTracks]
    S7 --> S8[ageAndLogTracks]
    S8 --> S9[updateLocalSuperiority]
    S9 --> S10[applyDoctrineBehavior]
    S10 --> S11[Weapons.tryLaunchMissiles]
    S11 --> S12[Weapons.updateMissiles]
    S12 --> S13[simulationTime += dt]
```

## 3) Track Lifecycle / 航迹生命周期

```mermaid
stateDiagram-v2
    [*] --> SUSPECT
    SUSPECT --> TENTATIVE_TRACK: quality rises
    TENTATIVE_TRACK --> TRACK: track threshold reached
    TRACK --> FIRE_CONTROL_TRACK: FC threshold reached
    FIRE_CONTROL_TRACK --> TRACK: FC drops
    TRACK --> BROKEN_TRACK: stale/quality decay
    TENTATIVE_TRACK --> BROKEN_TRACK: severe degradation
    BROKEN_TRACK --> [*]: removed after timeout
```

## 4) Missile Support Chain / 导弹支持链

```mermaid
flowchart TD
    W0[tryLaunchMissiles] --> W1{has FC track \n& missiles available?}
    W1 -->|no| WN[no launch]
    W1 -->|yes| W2[create MissileState]

    W2 --> W3[updateMissiles: LAUNCH]
    W3 --> W4[MIDCOURSE]
    W4 --> W5{support quality >= min?}
    W5 -->|no| W6[support lost penalty]
    W5 -->|yes| W7[TERMINAL acquire]
    W6 --> W8[ENDGAME]
    W7 --> W8
    W8 --> W9{hit / miss}
    W9 --> W10[event log + possible entity kill]
```

## 5) Flight/Energy Model (B3.2 current) / 飞行能量模型（当前 B3.2）

```mermaid
flowchart TD
    F0[integrateSimpleFlightModel] --> F1[compute density ratio by altitude]
    F1 --> F2[compute Mach + high-Mach G authority factor]
    F2 --> F3[compute turn envelope + G limits]
    F3 --> F4[roll-rate-limited bank response]
    F4 --> F5[G-onset-limited normal load nz]
    F5 --> F6[apply turn response rate]
    F6 --> F7[compute climb/descent limits]
    F7 --> F8[throttle spool + thrust - drag terms]
    F8 --> F9[apply climb penalty / descent recovery]
    F9 --> F10[update speed, heading, vertical speed]
    F10 --> F11[store debug metrics: env, bank, mach, stall, nz, sep, rho]
```

## 5.1) Six-DOF Lite Extension (B3.3 stage-1) / 六自由度轻量扩展（B3.3 第一阶段）

```mermaid
flowchart TD
    G0[initialize attitude from velocity once] --> G1[compute desired bank from turn command]
    G1 --> G2[roll-rate-limited roll integration]
    G2 --> G3[G-onset-limited normal load]
    G3 --> G4[yaw-rate integration from coordinated turn]
    G4 --> G5[pitch-rate integration from climb command]
    G5 --> G6[estimate AoA/Beta proxies]
    G6 --> G7[apply AoA/Beta drag coupling]
    G7 --> G8[blend attitude-based vertical speed and energy model]
    G8 --> G9[write yaw/pitch/roll, p/q/r, aoa/beta debug states]
```

## 5.2) Control-Surface Moment + Body-Force Integration (B3.3 complete) / 控制面力矩与机体系受力积分（B3.3 完成）

```mermaid
flowchart TD
    H0[derive aileron/elevator/rudder from turn+climb demand] --> H1[compute L/M/N moments]
    H1 --> H2[Euler rigid-body rate update with inertia tensor]
    H2 --> H3[integrate attitude from p/q/r]
    H3 --> H4[compute body-axis forces: thrust/drag/lift/side-force]
    H4 --> H5[body->world acceleration + gravity]
    H5 --> H6[integrate world velocity and position]
    H6 --> H7[enforce speed/vertical envelopes]
    H7 --> H8[update debug outputs: controls, p/q/r, aoa/beta, sep]
```

## 6) Snapshot to UI / 快照到界面

```mermaid
flowchart LR
    P0[SimulationRunner.LiveSession.snapshot] --> P1[FrameSnapshot]
    P1 --> P2[PlayableLoop status/hud/map]
    P1 --> P3[Battle3DViewer HUD/MFD/HMD]
    P1 --> P4[Track debug overlays sigma+provenance]
```

---

If you want, next I can add a **file-to-flow cross-reference table** (each node mapped to exact file + method).
如果你愿意，我下一步可以补一份**流程节点到具体文件/方法的对照表**，可以直接跟着点读代码。
