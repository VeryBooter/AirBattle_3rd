# Tuning Guide

This guide explains how to tune simulation behavior through [`configs/default.properties`](/Users/kevinli/Documents/GitHub/AirBattle_3rd/configs/default.properties#L1).

## Workflow

1. change one parameter group at a time
2. run `./scripts/run_tests.sh`
3. run one scenario manually with `--show-events`
4. compare event patterns before and after

## Radar Parameters

- `radar.max_range_m`
  Impact: expands or shrinks active detection envelope.
- `radar.detect_threshold`
  Impact: higher means fewer detections and slower track birth.
- `radar.track_threshold`
  Impact: controls transition from tentative to stable track behavior.
- `radar.fire_control_threshold`
  Impact: launch gate strictness.
- `radar.mode_bonus_search|track|tws`
  Impact: relative strength of each radar mode.

Practical tip:

- raise `detect_threshold` and `fire_control_threshold` together to prevent easy lock-and-shoot dynamics.

## Track Parameters

- `track.staleness_growth_rate`
  Impact: how quickly stale tracks degrade confidence.
- `track.quality_decay_rate`
  Impact: passive decay even without heavy EW pressure.
- `track.fusion_gain_scale`
  Impact: how much each measurement improves quality.
- `track.jamming_penalty_scale`
  Impact: sensitivity of track quality to jammer pressure.
- `track.deception_penalty_scale`
  Impact: sensitivity to deception suspicion.

Practical tip:

- if tracks never collapse, increase `staleness_growth_rate` and `quality_decay_rate`.

## EW / Exposure Parameters

- `ew.radar_exposure_cost`
- `ew.datalink_exposure_cost`
- `ew.jamming_exposure_cost`
  Impact: emission tradeoff intensity.
- `ew.emcon_reduced_bonus`, `ew.emcon_silent_bonus`
  Impact: how much EMCON reduces exposure growth.
- `ew.passive_detect_threshold`, `ew.passive_range_m`
  Impact: passive detection viability.
- `ew.jamming_range_m`
  Impact: geometric reach of jamming influence.
- `ew.deception_false_target_base_probability`
  Impact: base chance that deception injects radar false targets.
- `ew.track_confusion_base_probability`
  Impact: base chance of radar target-ID confusion/track swap.
- `ew.intrusion_range_m`
  Impact: geometric envelope for probing/intrusion against hostile datalink trust.
- `ew.intrusion_trust_decay_rate`
  Impact: rate that successful intrusion degrades remote-track trust integrity.
- `ew.probing_suspicion_gain_rate`
  Impact: speed of probe suspicion buildup before/while intrusion.
- `ew.network_trust_recovery_rate`
  Impact: natural trust recovery speed under reduced intrusion pressure.
- `ew.intrusion_min_trust_floor`
  Impact: lower bound preventing trust from collapsing to impossible zero.
- `ew.remote_spoof_probability`
  Impact: likelihood of remote spoof track artifacts under severe trust compromise.

Practical tip:

- if jammer escort feels overpowered, lower `ew.jamming_range_m` or raise `track.jamming_penalty_scale` only slightly while increasing jammer exposure cost.

## Network Parameters

- `network.base_latency_ms`
  Impact: minimum shared-track delay.
- `network.latency_jitter_ms`
  Impact: variability in datalink timing.
- `network.congestion_scale`
  Impact: stronger penalties when many nodes emit heavily.
- `network.dropout_floor`
  Impact: baseline chance of message loss.

Practical tip:

- tune latency first, then dropout. Heavy dropout alone can make outcomes feel random.

## Missile Parameters

- `missile.support_quality_min_midcourse`
  Impact: strictness of support continuity requirement.
- `missile.support_chain_penalty_scale`
  Impact: collapse speed when support degrades.
- `missile.terminal_time_s`, `missile.endgame_time_s`
  Impact: engagement timeline pacing.

Practical tip:

- if missiles feel too independent after launch, increase `support_chain_penalty_scale`.

## Flight / Energy Parameters

- `flight.air_density_scale_height_m`
  Impact: altitude-to-density falloff speed.
- `flight.min_density_ratio`
  Impact: lower bound of aerodynamic/thrust authority at very high altitude.
- `flight.thrust_altitude_exponent`
  Impact: how strongly altitude reduces available thrust.
- `flight.turn_authority_density_exponent`
  Impact: altitude penalty on turn authority and g-envelope.
- `flight.parasitic_drag_quadratic_scale`
  Impact: high-speed drag curvature.
- `flight.induced_drag_factor`
  Impact: drag rise under high normal-load maneuvers.
- `flight.turn_response_rate_per_s`
  Impact: how quickly actual turn follows commanded turn.
- `flight.throttle_response_rate_per_s`
  Impact: throttle spool speed from commanded to effective thrust.
- `flight.climb_energy_cost_scale`
  Impact: speed loss while converting energy into climb.
- `flight.descent_energy_recovery_scale`
  Impact: speed recovery while descending.
- `flight.envelope_floor`
  Impact: minimum turn-envelope authority away from corner speed.
- `flight.g_onset_limit_per_s`
  Impact: maximum G-per-second build rate to prevent instant over-G response.
- `flight.roll_rate_limit_deg_per_s`
  Impact: how quickly bank angle can respond to turn command.
- `flight.pitch_rate_limit_deg_per_s`
  Impact: pitch-attitude response speed to climb/energy command.
- `flight.yaw_rate_limit_deg_per_s`
  Impact: yaw/heading-rate authority cap in coordinated-turn response.
- `flight.max_pitch_deg`
  Impact: hard pitch attitude bound for current 6DOF-lite regime.
- `flight.stall_onset_speed_scale`
  Impact: where low-speed stall penalties begin relative to `minSpeed`.
- `flight.stall_turn_authority_exponent`
  Impact: nonlinearity of turn-authority collapse near stall.
- `flight.stall_induced_drag_scale`
  Impact: extra induced drag growth in stall-edge maneuvering.
- `flight.stall_sink_rate_mps`
  Impact: additional sink tendency under stall-edge climb attempts.
- `flight.speed_of_sound_mps`
  Impact: Mach conversion baseline for transonic drag logic.
- `flight.transonic_mach_start`, `flight.transonic_mach_end`
  Impact: Mach window where compressibility drag rises.
- `flight.transonic_drag_scale`
  Impact: strength of transonic drag rise.
- `flight.aoa_drag_scale`
  Impact: extra drag growth with angle-of-attack proxy magnitude.
- `flight.sideslip_drag_scale`
  Impact: extra drag growth with sideslip proxy magnitude.
- `flight.inertia_xx_kgm2`, `flight.inertia_yy_kgm2`, `flight.inertia_zz_kgm2`
  Impact: rigid-body angular inertia around roll/pitch/yaw axes.
- `flight.control_moment_roll_nm`, `flight.control_moment_pitch_nm`, `flight.control_moment_yaw_nm`
  Impact: control-surface authority for p/q/r angular acceleration.
- `flight.moment_damping_roll_nms`, `flight.moment_damping_pitch_nms`, `flight.moment_damping_yaw_nms`
  Impact: rotational damping strength for angular-rate stabilization.
- `flight.alpha_stability_moment_nm_per_rad`, `flight.beta_stability_moment_nm_per_rad`
  Impact: restoring moments against excessive AoA/sideslip.
- `flight.side_force_beta_scale`, `flight.side_force_rudder_scale`
  Impact: lateral body-axis acceleration from slip and rudder command.
- `flight.high_mach_g_limit_start`, `flight.high_mach_g_limit_end`
  Impact: Mach window where available G authority is compressed.
- `flight.high_mach_min_g_factor`
  Impact: lower bound of turn/load authority factor in high-Mach regime.

Practical tip:

- if high-altitude fighters still turn unrealistically hard, raise `turn_authority_density_exponent` or lower `min_density_ratio`.
- if climb feels too cheap, raise `climb_energy_cost_scale` or `induced_drag_factor`.
- if turn feels too “snappy”, lower `roll_rate_limit_deg_per_s`.
- if nose-up/down response feels too abrupt, lower `pitch_rate_limit_deg_per_s`.
- if heading changes too aggressively, lower `yaw_rate_limit_deg_per_s`.
- if throttle feels too twitchy, lower `throttle_response_rate_per_s`.
- if initial pull feels unrealistically instant, lower `g_onset_limit_per_s`.
- if low-speed handling is too forgiving, raise `stall_onset_speed_scale` or `stall_induced_drag_scale`.
- if high-alpha handling is too forgiving, raise `aoa_drag_scale`.
- if skid/slip behavior has too little energy penalty, raise `sideslip_drag_scale`.
- if roll/pitch/yaw response feels too sluggish, raise corresponding `control_moment_*` or reduce `inertia_*`.
- if oscillation appears in attitude rates, raise corresponding `moment_damping_*`.
- if near-Mach acceleration is too strong, raise `transonic_drag_scale` or lower `transonic_mach_start`.
- if high-Mach turning is too strong, lower `high_mach_min_g_factor` or reduce `high_mach_g_limit_start`.

## Suggested Tuning Presets

`Training / Lower uncertainty`:

- lower `radar.detect_threshold`
- lower `network.dropout_floor`
- lower `track.quality_decay_rate`

`Contested / Higher uncertainty`:

- raise `radar.detect_threshold`
- raise `track.staleness_growth_rate`
- raise `network.latency_jitter_ms`
- raise `network.dropout_floor`
