/*
 * EN: Missile launch gating and support-chain-driven in-flight missile state machine.
 * 中文：导弹发射门限与支持链驱动的在途导弹状态机。
 */
package airbattle.model;

import static airbattle.Math3D.Vec3;
import static airbattle.Math3D.add;
import static airbattle.Math3D.clamp;
import static airbattle.Math3D.distance;
import static airbattle.Math3D.magnitude;
import static airbattle.Math3D.scale;
import static airbattle.Math3D.sub;

import airbattle.Config;
import java.util.Random;

final class Weapons {
    private Weapons() {}

    private static final double MISSILE_MIN_SPEED_MPS = 320.0;
    private static final double MISSILE_LAUNCH_BOOST_MPS = 220.0;
    private static final double MISSILE_ENDGAME_RADIUS_M = 180.0;
    private static final double MISSILE_MAX_LEAD_TIME_S = 4.0;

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
            Entity target = state.entities.get(track.targetEntityId);
            Vec3 targetPos = target == null ? shooter.transform.positionM : target.transform.positionM;
            Vec3 launchDir = normalizeOr(
                    sub(targetPos, shooter.transform.positionM),
                    normalizeOr(shooter.kinematics.velocityMps, new Vec3(1.0, 0.0, 0.0)));
            double shooterSpeed = magnitude(shooter.kinematics.velocityMps);
            double launchSpeed = Math.max(MISSILE_MIN_SPEED_MPS, shooterSpeed + MISSILE_LAUNCH_BOOST_MPS);
            missile.positionM = shooter.transform.positionM;
            missile.velocityMps = scale(launchDir, launchSpeed);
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

            updateMissileKinematics(missile, target, config.dt());
            double rangeToTargetM = distance(missile.positionM, target.transform.positionM);
            if (rangeToTargetM <= MISSILE_ENDGAME_RADIUS_M && missile.phase != MissilePhase.LAUNCH) {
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

    private static void updateMissileKinematics(MissileState missile, Entity target, double dt) {
        double currentSpeed = magnitude(missile.velocityMps);
        if (currentSpeed < MISSILE_MIN_SPEED_MPS) {
            currentSpeed = MISSILE_MIN_SPEED_MPS;
        }
        double desiredSpeed = switch (missile.phase) {
            case LAUNCH -> 680.0;
            case MIDCOURSE -> 930.0;
            case TERMINAL -> 1050.0;
            case ENDGAME -> 980.0;
        };
        double speedAlpha = clamp(dt * 2.2, 0.02, 1.0);
        double nextSpeed = currentSpeed + (desiredSpeed - currentSpeed) * speedAlpha;

        Vec3 targetPos = target.transform.positionM;
        Vec3 targetVel = target.kinematics.velocityMps;
        double rangeM = Math.max(1.0, distance(missile.positionM, targetPos));
        double leadTimeS = clamp(rangeM / Math.max(MISSILE_MIN_SPEED_MPS, nextSpeed), 0.0, MISSILE_MAX_LEAD_TIME_S);
        Vec3 aimPoint = add(targetPos, scale(targetVel, leadTimeS));

        Vec3 desiredDir = normalizeOr(
                sub(aimPoint, missile.positionM),
                normalizeOr(targetVel, new Vec3(1.0, 0.0, 0.0)));
        Vec3 currentDir = normalizeOr(missile.velocityMps, desiredDir);

        double guidanceGain = guidanceGainForPhase(missile.phase);
        if (missile.supportLost && missile.phase == MissilePhase.MIDCOURSE) {
            guidanceGain *= 0.55;
        }
        Vec3 blendedDir = normalizeOr(
                add(scale(currentDir, 1.0 - guidanceGain), scale(desiredDir, guidanceGain)),
                desiredDir);
        Vec3 nextVel = scale(blendedDir, nextSpeed);
        Vec3 nextPos = add(missile.positionM, scale(nextVel, dt));
        if (nextPos.z() < 0.0) {
            nextPos = new Vec3(nextPos.x(), nextPos.y(), 0.0);
            nextVel = new Vec3(nextVel.x(), nextVel.y(), Math.max(0.0, nextVel.z()));
        }
        missile.velocityMps = nextVel;
        missile.positionM = nextPos;
    }

    private static double guidanceGainForPhase(MissilePhase phase) {
        return switch (phase) {
            case LAUNCH -> 0.18;
            case MIDCOURSE -> 0.30;
            case TERMINAL -> 0.56;
            case ENDGAME -> 0.82;
        };
    }

    private static Vec3 normalizeOr(Vec3 vector, Vec3 fallback) {
        double m = magnitude(vector);
        if (m < 1e-6) {
            double fallbackM = magnitude(fallback);
            if (fallbackM < 1e-6) {
                return new Vec3(1.0, 0.0, 0.0);
            }
            return scale(fallback, 1.0 / fallbackM);
        }
        return scale(vector, 1.0 / m);
    }
}
