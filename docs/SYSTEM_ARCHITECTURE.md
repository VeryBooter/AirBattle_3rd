# System Architecture Baseline

This document defines the implementation baseline for AirBattle_3rd as a systems-driven modern air combat simulation.

## 1. Non-Negotiable Rules

1. Separate truth-state from perceived-state.
2. Use probabilistic detection and uncertain tracks.
3. Preserve track provenance and staleness through fusion.
4. Model emission tradeoffs: better sensing vs higher exposure.
5. Make missiles depend on sensing and support chains.
6. Keep tuning data-driven and externally configurable.

## 2. Layered Simulation Model

## 2.1 Physical Layer

Responsibilities:

- position, velocity, acceleration, orientation
- line-of-sight and terrain masking
- altitude and range geometry
- weather and clutter context
- fixed-step simulation clock

## 2.2 Sensor Layer

Responsibilities:

- active radar measurements
- passive RF detection and bearing-only contacts
- IRST/visual hooks
- measurement covariance assignment
- track initiation and maintenance

## 2.3 Spectrum Layer

Responsibilities:

- emissions and EMCON state
- noise and interference pressure
- jamming and deception effects
- jammer-mode differentiated behavior profiles
- EW support, attack, and protection abstractions
- exposure score updates

## 2.4 Command/Network Layer

Responsibilities:

- datalink message exchange
- latency/dropout/relay constraints
- sender-specific remote trust adaptation and quarantine/recovery controls
- multi-source fusion
- fire-control eligibility
- local superiority estimation
- doctrine and AI decision support

## 3. Truth-State vs Perceived-State

Truth-state:

- canonical world facts (exact entity position, velocity, emissions)

Perceived-state:

- each side's internal tactical picture
- uncertain tracks with covariance and confidence
- stale or contaminated tracks
- source-dependent trust

Never let perceived-state directly mirror truth-state.

## 4. Entity-Component Model

Core components:

- `TransformComponent`
- `KinematicsComponent`
- `SignatureComponent`
- `EmissionComponent`
- `RadarSensorComponent`
- `PassiveSensorComponent`
- `TrackManagerComponent`
- `EWComponent`
- `NetworkComponent`
- `WeaponComponent`
- `GuidanceComponent`
- `DoctrineComponent`
- `AIBehaviorComponent`

Core entity categories:

- aircraft
- AWACS/C2 nodes
- ground radar nodes
- missile entities
- decoys
- jammer platforms
- network relays

## 5. Track Lifecycle

Recommended states:

- `NO_CONTACT`
- `SUSPECT`
- `TENTATIVE_TRACK`
- `TRACK`
- `FIRE_CONTROL_TRACK`
- `BROKEN_TRACK`

Promotion and decay depend on:

- repeat coherent measurements
- covariance reduction
- source consistency
- staleness growth
- jamming contamination
- deception suspicion

## 6. Simulation Update Pipeline

Run with fixed simulation ticks (for example 10-20 Hz gameplay baseline):

1. update kinematics and geometry
2. evaluate emissions and EMCON
3. process radar and passive sensor schedules
4. generate measurements with covariance
5. update track filters and lifecycle states
6. apply EW effects (jamming/deception/protection)
7. publish and receive datalink messages
8. fuse local and remote tracks with provenance
9. compute fire-control and support quality
10. evaluate weapon employment and missile guidance stages
11. compute local superiority metrics
12. run AI doctrine decision loop
13. emit debug overlays and structured event logs

## 7. Missile Support Chain

Weapon employment must validate:

- launch track quality threshold
- support continuity in midcourse
- seeker-specific terminal conditions
- degradation from jamming, deception, clutter, and stale data

If support chain collapses, missile effectiveness must degrade accordingly.

## 8. Local Superiority Windows

Compute per side, per local region and time window:

- average track quality on adversaries
- average network integrity
- own exposure
- weapon support quality
- jammer pressure imposed vs suffered
- key node survivability

Derive:

- `local_info_advantage`
- `local_spectrum_advantage`
- `engagement_readiness`

Use these metrics for AI commit or abort decisions and mission outcomes.

## 9. Determinism, Debugging, and Logging

Required debug support:

- deterministic mode and seeded randomness
- uncertainty ellipses and track quality bars
- source/provenance badges
- staleness indicators
- exposure indicators
- jammer contamination and deception suspicion tags

Required structured logs:

- track birth/update/drop
- track swap or fusion conflict
- fire-control qualification gain/loss
- support chain failure events
- datalink latency/dropout events
- local superiority transitions

## 10. Extension Hooks

Design extension points for:

- advanced deception behaviors (false targets + track confusion implemented in current baseline)
- network intrusion abstractions (trust decay/recovery + remote spoof pressure implemented in current baseline)
- probing intel effects (probe suspicion buildup + staged escalation implemented in current baseline)
- campaign adaptation and threat library evolution
- additional sensor families

## 11. Runtime Frontends (Playable Surfaces)

The simulation core is shared, while presentation layers can vary:

- batch mode (`runScenario`) for deterministic regression checks
- terminal playable loop (`PlayableLoop`) for command-and-control iteration
- 3D tactical viewer (`Battle3DViewer`) for real-time spatial awareness and live control

3D requirement guidance:

- Project direction is 3D-first for player-facing gameplay.
- Terminal mode remains a debug/control surface, not the final user-facing replacement for 3D.
