/*
 * EN: Missile launch gating and support-chain-driven in-flight missile state machine.
 * 中文：导弹发射门限与支持链驱动的在途导弹状态机。
 */
package airbattle.model;

import static airbattle.Math3D.clamp;

import airbattle.Config;
import java.util.Random;

final class Weapons {
    private Weapons() {}

    private static Track bestTrack(Entity entity, SimulationState state) {
        Track best = null;
        for (Track track : entity.trackManager.tracksByTarget.values()) {
            if (track.state != TrackState.TRACK && track.state != TrackState.FIRE_CONTROL_TRACK) {
                continue;
            }
            Entity target = state.entities.get(track.targetEntityId);
            if (target == null || !target.alive || target.sideId.equals(entity.sideId)) {
                continue;
            }
            if (best == null || track.fireControlQuality > best.fireControlQuality) {
                best = track;
            }
        }
        return best;
    }

    public static void tryLaunchMissiles(SimulationState state, Config config) {
        for (Entity shooter : state.entities.values()) {
            if (!shooter.alive) {
                continue;
            }
            if (shooter.weapon == null || shooter.weapon.missilesAvailable <= 0) {
                continue;
            }
            Track track = bestTrack(shooter, state);
            if (track == null) {
                continue;
            }
            double gate = Math.max(shooter.weapon.launchTrackQualityMin, config.radar.fireControlThreshold());
            if (track.fireControlQuality < gate) {
                continue;
            }
            shooter.weapon.missilesAvailable -= 1;
            MissileState missile = new MissileState();
            missile.missileId = "M-" + shooter.entityId + "-" + (int) (state.simulationTimeS * 10.0);
            missile.shooterEntityId = shooter.entityId;
            missile.targetEntityId = track.targetEntityId;
            missile.sideId = shooter.sideId;
            missile.seekerType = shooter.weapon.seekerType;
            missile.launchTimeS = state.simulationTimeS;
            missile.phase = MissilePhase.LAUNCH;
            missile.supportQuality = track.fireControlQuality;
            missile.lockConfidence = track.fireControlQuality;
            state.missiles.add(missile);
            EventLogs.add(
                    state,
                    EventType.MISSILE_LAUNCH,
                    shooter.entityId,
                    track.trackId,
                    "missile_id",
                    missile.missileId,
                    "target",
                    track.targetEntityId);
        }
    }

    private static double trackSupport(Entity shooter, String targetId) {
        if (!shooter.alive) {
            return 0.0;
        }
        Track t = shooter.trackManager.tracksByTarget.get(targetId);
        return t == null ? 0.0 : t.fireControlQuality;
    }

    public static void updateMissiles(SimulationState state, Config config, Random rng) {
        for (MissileState missile : state.missiles) {
            if (!missile.active) {
                continue;
            }
            Entity shooter = state.entities.get(missile.shooterEntityId);
            Entity target = state.entities.get(missile.targetEntityId);
            if (shooter == null || target == null) {
                missile.active = false;
                missile.result = "orphaned";
                continue;
            }
            if (!target.alive) {
                missile.active = false;
                missile.result = "target_destroyed";
                continue;
            }
            double elapsed = state.simulationTimeS - missile.launchTimeS;
            if (elapsed < 1.0) {
                missile.phase = MissilePhase.LAUNCH;
            } else if (elapsed < config.missile.terminalTimeS()) {
                missile.phase = MissilePhase.MIDCOURSE;
            } else if (elapsed < config.missile.endgameTimeS()) {
                missile.phase = MissilePhase.TERMINAL;
            } else {
                missile.phase = MissilePhase.ENDGAME;
            }

            double support = trackSupport(shooter, missile.targetEntityId);
            double decay = config.missile.supportChainPenaltyScale() * (1.0 - support);
            missile.supportQuality = clamp(missile.supportQuality - decay * config.dt() + 0.3 * support * config.dt());

            if (shooter.weapon != null && shooter.weapon.midcourseSupportRequired
                    && (missile.phase == MissilePhase.MIDCOURSE || missile.phase == MissilePhase.TERMINAL)
                    && support < config.missile.supportQualityMinMidcourse()) {
                if (!missile.supportLost) {
                    EventLogs.add(
                            state,
                            EventType.MISSILE_SUPPORT_LOST,
                            missile.shooterEntityId,
                            missile.targetEntityId,
                            "missile_id",
                            missile.missileId);
                }
                missile.supportLost = true;
            }

            if (missile.phase == MissilePhase.TERMINAL) {
                double jammerPenalty = target.emission.jammerTransmitting ? target.ew.jamPowerScore * 0.25 : 0.0;
                double deceptionPenalty = target.ew.deceptionCapabilityScore * 0.2;
                double antiJam = shooter.weapon != null ? shooter.weapon.seekerAntiJamScore : 0.5;
                double hojBonus = (shooter.weapon != null && shooter.weapon.homeOnJamCapable && target.emission.jammerTransmitting)
                        ? 0.12
                        : 0.0;
                missile.lockConfidence = clamp(missile.supportQuality + antiJam * 0.2 + hojBonus - jammerPenalty - deceptionPenalty);
                missile.terminalAcquired = missile.lockConfidence >= 0.45;
            }

            if (missile.phase == MissilePhase.ENDGAME) {
                double hitP = clamp(missile.lockConfidence * (0.6 + 0.4 * missile.supportQuality));
                missile.result = rng.nextDouble() < hitP ? "hit" : "miss";
                missile.active = false;
                EventLogs.add(
                        state,
                        EventType.MISSILE_ENDGAME,
                        missile.shooterEntityId,
                        missile.targetEntityId,
                        "missile_id",
                        missile.missileId,
                        "result",
                        missile.result);
                if ("hit".equals(missile.result) && target.alive) {
                    target.alive = false;
                    EventLogs.add(
                            state,
                            EventType.ENTITY_KILLED,
                            missile.shooterEntityId,
                            target.entityId,
                            "target",
                            target.entityId,
                            "side",
                            target.sideId,
                            "missile_id",
                            missile.missileId);
                }
            }
        }
    }
}
