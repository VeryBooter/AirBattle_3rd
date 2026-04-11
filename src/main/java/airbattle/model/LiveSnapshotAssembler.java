/*
 * EN: Live-session snapshot assembler that builds core/derived/debug frame payloads from runtime state.
 * 中文：实时会话快照组装器，从运行时状态构建 core/derived/debug 三层帧数据。
 */
package airbattle.model;

import airbattle.Config;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

final class LiveSnapshotAssembler {
    private LiveSnapshotAssembler() {}

    static AssembledFrame assemble(
            SimulationState state,
            Config config,
            String scenario,
            String playerSide,
            double missionDurationS,
            int maxRecentEvents,
            int eventCursor,
            Map<String, Integer> initialSideAlive) {
        List<SimulationRunner.EntitySnapshot> entities = buildEntitySnapshots(state);
        List<SimulationRunner.TrackSnapshot> tracks = buildTrackSnapshots(state);
        List<SimulationRunner.MissileSnapshot> missiles = buildMissileSnapshots(state, config);
        List<SimulationRunner.SideSnapshot> sides = buildSideSnapshots(state);
        EventLogFormatter.CursorWindow eventsWindow =
                EventLogFormatter.sinceCursor(state.eventLog, eventCursor, maxRecentEvents);

        MissionScoring.MissionScore missionScore =
                evaluateMissionScore(state, scenario, playerSide, missionDurationS, initialSideAlive);
        List<SimulationRunner.ObjectiveSnapshot> objectives = buildObjectiveSnapshots(missionScore.objectives());

        SimulationRunner.CoreFrameSnapshot core =
                new SimulationRunner.CoreFrameSnapshot(state.simulationTimeS, entities, tracks, missiles, sides);
        SimulationRunner.DerivedFrameSnapshot derived = new SimulationRunner.DerivedFrameSnapshot(
                missionScore.totalScore(),
                missionScore.victoryThreshold(),
                missionScore.defeatThreshold(),
                missionScore.friendlyAlive(),
                missionScore.enemyAlive(),
                missionScore.friendlyLost(),
                missionScore.enemyKilled(),
                missionScore.presetName(),
                objectives);
        SimulationRunner.DebugFrameSnapshot debug = new SimulationRunner.DebugFrameSnapshot(eventsWindow.events());
        return new AssembledFrame(new SimulationRunner.FrameSnapshot(core, derived, debug), eventsWindow.nextCursor());
    }

    private static List<SimulationRunner.EntitySnapshot> buildEntitySnapshots(SimulationState state) {
        List<SimulationRunner.EntitySnapshot> entities = new ArrayList<>();
        for (Entity entity : state.entities.values()) {
            int missiles = entity.weapon == null ? 0 : entity.weapon.missilesAvailable;
            String radarMode = entity.radarSensor == null ? "N/A" : entity.radarSensor.mode.name();
            entities.add(new SimulationRunner.EntitySnapshot(
                    entity.entityId,
                    entity.sideId,
                    entity.category,
                    entity.alive,
                    entity.transform.positionM.x(),
                    entity.transform.positionM.y(),
                    entity.transform.positionM.z(),
                    entity.kinematics.velocityMps.x(),
                    entity.kinematics.velocityMps.y(),
                    entity.kinematics.velocityMps.z(),
                    entity.emission.exposureScore,
                    entity.emission.radarEmitting,
                    radarMode,
                    entity.emission.jammerTransmitting,
                    entity.flightModelEnabled,
                    entity.throttleCommand,
                    entity.lastThrottleActual,
                    entity.turnRateCommandDegPerS,
                    entity.lastActualTurnRateDegPerS,
                    entity.lastTurnEnvelope,
                    entity.lastNormalLoadG,
                    entity.lastSpecificExcessAccelMps2,
                    entity.lastAirDensityRatio,
                    entity.lastBankAngleDeg,
                    entity.lastMach,
                    entity.lastStallFactor,
                    entity.lastMachGAuthority,
                    entity.transform.yawDeg,
                    entity.transform.pitchDeg,
                    entity.transform.rollDeg,
                    entity.lastRollRateDegPerS,
                    entity.lastPitchRateDegPerS,
                    entity.lastYawRateDegPerS,
                    entity.lastAileronCommand,
                    entity.lastElevatorCommand,
                    entity.lastRudderCommand,
                    entity.lastAngleOfAttackDeg,
                    entity.lastSideslipDeg,
                    entity.climbRateCommandMps,
                    missiles,
                    entity.network == null ? 1.0 : entity.network.trustIntegrity,
                    entity.network == null ? 0.0 : entity.network.probeSuspicion,
                    entity.network == null ? "CLEAR" : entity.network.intrusionStage,
                    entity.doctrine == null ? "BALANCED" : entity.doctrine.ewProfileCurrent,
                    entity.ew == null ? "SUPPORT" : entity.ew.coopRoleCurrent.name(),
                    entity.ew == null ? 0.0 : entity.ew.coopSyncScore));
        }
        return entities;
    }

    private static List<SimulationRunner.TrackSnapshot> buildTrackSnapshots(SimulationState state) {
        List<SimulationRunner.TrackSnapshot> tracks = new ArrayList<>();
        for (Entity entity : state.entities.values()) {
            if (!entity.alive) {
                continue;
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                tracks.add(new SimulationRunner.TrackSnapshot(
                        entity.entityId,
                        entity.sideId,
                        track.targetEntityId,
                        track.estimatedPositionM.x(),
                        track.estimatedPositionM.y(),
                        track.estimatedPositionM.z(),
                        track.trackQuality,
                        track.fireControlQuality,
                        track.staleness,
                        track.state.name(),
                        track.positionSigmaM,
                        track.velocitySigmaMps,
                        track.jammingContamination,
                        TrackDebugView.sourceSummary(track.sourceTypes)));
            }
        }
        return tracks;
    }

    private static List<SimulationRunner.MissileSnapshot> buildMissileSnapshots(SimulationState state, Config config) {
        List<SimulationRunner.MissileSnapshot> missiles = new ArrayList<>();
        for (MissileState missile : state.missiles) {
            double duration = Math.max(config.missile.endgameTimeS(), config.missile.terminalTimeS()) + 0.5;
            double elapsed = Math.max(0.0, state.simulationTimeS - missile.launchTimeS);
            double progress = airbattle.Math3D.clamp(elapsed / duration);
            airbattle.Math3D.Vec3 position = missile.positionM;
            if (position == null) {
                Entity shooter = state.entities.get(missile.shooterEntityId);
                position =
                        shooter == null ? new airbattle.Math3D.Vec3(0.0, 0.0, 0.0) : shooter.transform.positionM;
            }
            missiles.add(new SimulationRunner.MissileSnapshot(
                    missile.missileId,
                    missile.shooterEntityId,
                    missile.targetEntityId,
                    missile.sideId,
                    missile.phase.name(),
                    missile.active,
                    missile.supportQuality,
                    missile.lockConfidence,
                    missile.supportLost,
                    missile.terminalAcquired,
                    missile.result == null ? "" : missile.result,
                    progress,
                    position.x(),
                    position.y(),
                    position.z()));
        }
        return missiles;
    }

    private static List<SimulationRunner.SideSnapshot> buildSideSnapshots(SimulationState state) {
        Map<String, LocalSuperioritySnapshot> latestBySide = new LinkedHashMap<>();
        for (LocalSuperioritySnapshot snapshot : state.superiority) {
            latestBySide.put(snapshot.sideId, snapshot);
        }
        List<SimulationRunner.SideSnapshot> sides = new ArrayList<>();
        for (String sideId : new TreeSet<>(latestBySide.keySet())) {
            LocalSuperioritySnapshot snapshot = latestBySide.get(sideId);
            sides.add(new SimulationRunner.SideSnapshot(
                    sideId,
                    snapshot.avgTrackQuality,
                    snapshot.avgWeaponSupportQuality,
                    snapshot.avgNetworkIntegrity,
                    snapshot.avgOwnExposure,
                    snapshot.localInfoAdvantage,
                    snapshot.localSpectrumAdvantage,
                    snapshot.engagementReadiness));
        }
        return sides;
    }

    private static MissionScoring.MissionScore evaluateMissionScore(
            SimulationState state,
            String scenario,
            String playerSide,
            double missionDurationS,
            Map<String, Integer> initialSideAlive) {
        int initialFriendly = initialSideAlive.getOrDefault(playerSide, 0);
        int initialEnemy = 0;
        for (Map.Entry<String, Integer> entry : initialSideAlive.entrySet()) {
            if (!entry.getKey().equals(playerSide)) {
                initialEnemy += entry.getValue();
            }
        }
        return MissionScoring.evaluate(state, playerSide, initialFriendly, initialEnemy, missionDurationS, scenario);
    }

    private static List<SimulationRunner.ObjectiveSnapshot> buildObjectiveSnapshots(
            List<MissionScoring.ObjectiveProgress> objectiveProgresses) {
        List<SimulationRunner.ObjectiveSnapshot> objectives = new ArrayList<>();
        for (MissionScoring.ObjectiveProgress objective : objectiveProgresses) {
            objectives.add(new SimulationRunner.ObjectiveSnapshot(
                    objective.key(),
                    objective.label(),
                    objective.value(),
                    objective.target(),
                    objective.normalized(),
                    objective.weight(),
                    objective.contribution(),
                    objective.met()));
        }
        return objectives;
    }

    record AssembledFrame(SimulationRunner.FrameSnapshot snapshot, int nextEventCursor) {}
}

