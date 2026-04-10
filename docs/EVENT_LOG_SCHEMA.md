# Event Log Schema

This project emits structured events through `SimulationState.eventLog`.

Core type:

- [`EventLogRecord`](/Users/kevinli/Documents/GitHub/AirBattle_3rd/src/main/java/airbattle/model/Contacts.java#L85)

## Event Record Fields

- `timestampS` (`double`)
  Simulation time in seconds.
- `eventType` (`EventType`)
  Typed event category enum.
- `actorEntityId` (`String`)
  Source entity that emitted the event.
- `relatedTrackId` (`String`)
  Related track or entity identifier.
- `details` (`Map<String, String>`)
  Extra key-value metadata.

## Event Types In Current Baseline

- `TRACK_BIRTH`
- `TRACK_UPDATE`
- `TRACK_DROP`
- `EW_FALSE_TARGET_INJECTED`
- `EW_TRACK_CONFUSION`
- `EW_PROBING`
- `EW_NETWORK_INTRUSION`
- `EW_REMOTE_TRUST_ATTACK`
- `EW_REMOTE_QUARANTINE`
- `EW_REMOTE_RECOVERY`
- `EW_PROFILE_SWITCH`
- `EW_ECCM_SWITCH`
- `EW_COOP_ROLE_ASSIGN`
- `DATALINK_DELAY`
- `DATALINK_DROPOUT`
- `REMOTE_FUSION_UPDATE`
- `MISSILE_LAUNCH`
- `MISSILE_SUPPORT_LOST`
- `MISSILE_ENDGAME`
- `ENTITY_KILLED`

## Recommended Detail Keys

- Track events:
  `target`, `source`, `quality`, `fire_control`
- Datalink events:
  `receiver`, `latency_ms`
- EW deception events:
  `receiver`, `mode`, `target`, `confidence`, `true_target`, `swapped_target`
- EW intrusion/probing events:
  `receiver`, `probe`, `trust`, `pressure`, `stage`, `stage_prev`, `stage_new`
- EW sender-trust/quarantine events:
  `sender`, `sender_trust`, `sender_suspicion`, `until_s`
- EW doctrine-profile events:
  `profile_prev`, `profile_new`, `manual`
- EW ECCM mode events:
  `mode_prev`, `mode_new`, `manual`, `jam_suffered`, `stage`
- EW cooperative-role events:
  `role_prev`, `role_new`, `manual`
- Missile events:
  `missile_id`, `target`, `result`
- Kill events:
  `target`, `side`, `missile_id`

## Usage Guidelines

1. Keep `eventType` stable; add new types instead of changing old names.
2. Prefer adding new keys in `details` instead of overloading existing keys.
3. Keep values parseable as plain strings (`double/int/enum name`).
4. Emit events only on meaningful state transitions, not every micro-step.

## Example Output

```text
18.20s TRACK_UPDATE actor=RED-DEFENDER track=RED-T0002 details={fire_control=0.949, source=PASSIVE_RF, target=BLUE-JAMMER, quality=1.000}
18.40s DATALINK_DROPOUT actor=BLUE-JAMMER track=BLUE-SHOOTER details={receiver=BLUE-SHOOTER}
19.60s MISSILE_ENDGAME actor=BLUE-SHOOTER track=RED-DEFENDER details={missile_id=M-BLUE-SHOOTER-12, result=hit}
```

## Forward Compatibility

When adding advanced EW or campaign layers, append new event types such as:

- `TRACK_SWAP_SUSPECTED`
- `DECEPTION_FALSE_TARGET`
- `INTRUSION_TRUST_DEGRADED`
- `LOCAL_ADVANTAGE_SHIFT`
