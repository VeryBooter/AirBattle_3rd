# Data Model Baseline

This document defines initial, implementation-oriented data contracts for the simulation.

All fields are game-safe abstractions and should be driven by config values.

## 1. Core Conventions

- Units: meters, seconds, meters/second, radians unless stated otherwise.
- Normalized scores: range `[0.0, 1.0]`.
- Confidence values: range `[0.0, 1.0]`.
- Timestamps: simulation time in seconds.
- Covariance matrices: simplified 2D/3D structures based on chosen model fidelity.

## 2. Track Object

```yaml
Track:
  track_id: string
  side_id: string
  state: enum[NO_CONTACT, SUSPECT, TENTATIVE_TRACK, TRACK, FIRE_CONTROL_TRACK, BROKEN_TRACK]
  last_update_time_s: float
  estimated_position_m: [float, float, float]
  estimated_velocity_mps: [float, float, float]
  covariance_position: [[float, float, float], [float, float, float], [float, float, float]]
  covariance_velocity: [[float, float, float], [float, float, float], [float, float, float]]
  classification_probs:
    fighter: float
    bomber: float
    awacs: float
    missile: float
    unknown: float
  friend_or_foe_confidence: float
  track_quality: float
  fire_control_quality: float
  staleness: float
  jamming_contamination: float
  deception_suspicion: float
  source_sensor_ids: [string]
  source_types: [enum[RADAR, PASSIVE_RF, IRST, VISUAL, REMOTE]]
  source_staleness:
    sensor_id: float
  source_trust:
    sensor_id: float
```

## 3. Sensor Components

## 3.1 Radar Sensor

```yaml
RadarSensorComponent:
  enabled: bool
  mode: enum[SEARCH, TRACK, TWS]
  max_range_score: float
  beam_width_deg: float
  revisit_time_s: float
  power_score: float
  antenna_gain_score: float
  pulse_compression_score: float
  monopulse_score: float
  frequency_agility_score: float
  lpi_score: float
  clutter_rejection_score: float
  jam_resistance_score: float
  current_scan_volume:
    azimuth_center_deg: float
    azimuth_span_deg: float
    elevation_center_deg: float
    elevation_span_deg: float
```

## 3.2 Passive RF Sensor

```yaml
PassiveSensorComponent:
  enabled: bool
  sensitivity_score: float
  bearing_accuracy_deg: float
  emitter_classification_score: float
  geolocation_support_score: float
  update_interval_s: float
```

## 3.3 IRST/Visual Hook

```yaml
IRSTComponent:
  enabled: bool
  sensitivity_score: float
  weather_resilience_score: float
  background_rejection_score: float
  update_interval_s: float
```

## 4. EW and Emissions

```yaml
EmissionComponent:
  radar_emitting: bool
  datalink_transmitting: bool
  jammer_transmitting: bool
  emission_power_score: float
  directional_emission_score: float
```

```yaml
EWComponent:
  emcon_state: enum[EMCON_OFF, EMCON_REDUCED, EMCON_SILENT]
  es_detection_strength: float
  jam_mode: enum[NONE, SPOT, BARRAGE, SWEEP, ESCORT, STANDOFF, FOLLOWER]
  jam_power_score: float
  jam_bandwidth_score: float
  deception_capability_score: float
  intrusion_capability_score: float
  probing_capability_score: float
  ep_hardening_score: float
  anti_deception_score: float
  exposure_score: float
```

## 5. Network and Fusion

```yaml
NetworkComponent:
  network_membership: string
  datalink_band: string
  message_latency_ms: int
  dropout_probability: float
  relay_dependency_score: float
  fusion_authority: enum[NONE, LOCAL_ONLY, NODE_FUSION, C2_FUSION]
  remote_cue_eligibility: bool
```

```yaml
FusionInputRecord:
  source_track_id: string
  source_sensor_id: string
  source_type: enum[RADAR, PASSIVE_RF, IRST, VISUAL, REMOTE]
  source_time_s: float
  source_trust: float
  source_covariance_position: matrix3
  source_covariance_velocity: matrix3
```

## 6. Weapons and Guidance

```yaml
WeaponComponent:
  weapon_type: string
  seeker_type: enum[ACTIVE_RADAR, SEMI_ACTIVE_RADAR, PASSIVE_ARH, IR, COMMAND]
  launch_track_quality_min: float
  midcourse_support_required: bool
  seeker_anti_jam_score: float
  home_on_jam_capable: bool
```

```yaml
GuidanceState:
  phase: enum[LAUNCH, MIDCOURSE, TERMINAL, ENDGAME]
  support_quality: float
  lock_confidence: float
  terminal_acquired: bool
  support_lost: bool
```

## 7. Local Superiority Snapshot

```yaml
LocalSuperioritySnapshot:
  region_id: string
  timestamp_s: float
  side_id: string
  avg_track_quality: float
  avg_network_integrity: float
  avg_own_exposure: float
  avg_weapon_support_quality: float
  jammer_pressure_imposed: float
  jammer_pressure_suffered: float
  key_node_survival_score: float
  local_info_advantage: float
  local_spectrum_advantage: float
  engagement_readiness: float
```

## 8. Global Tunable Config

Use data files for all tuning:

```yaml
BalanceConfig:
  radar:
    detect_threshold: float
    track_threshold: float
    fire_control_threshold: float
  track:
    staleness_growth_rate: float
    quality_decay_rate: float
    fusion_gain_scale: float
  ew:
    jamming_penalty_scale: float
    deception_penalty_scale: float
    ep_mitigation_scale: float
  network:
    base_latency_ms: int
    congestion_scale: float
    dropout_floor: float
  missile:
    support_chain_penalty_scale: float
    seeker_terminal_gate: float
```

## 9. Event Log Schema

```yaml
EventLogRecord:
  timestamp_s: float
  event_type: enum[
    TRACK_BIRTH,
    TRACK_UPDATE,
    TRACK_DROP,
    TRACK_SWAP_SUSPECTED,
    FIRE_CONTROL_GAINED,
    FIRE_CONTROL_LOST,
    DATALINK_DELAY,
    DATALINK_DROPOUT,
    MISSILE_SUPPORT_LOST,
    LOCAL_ADVANTAGE_SHIFT
  ]
  actor_entity_id: string
  related_track_id: string
  details: map<string, string>
```

These contracts are intentionally minimal and should evolve by versioned schema changes.
