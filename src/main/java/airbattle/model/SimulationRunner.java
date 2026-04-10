/*
 * EN: Public facade exposing batch runs, live sessions, snapshots, and control APIs.
 * 中文：对外门面层，提供批量运行、实时会话、快照与控制接口。
 */
package airbattle.model;

import airbattle.Config;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

public final class SimulationRunner {
    private SimulationRunner() {}

    public static boolean hasScenario(String name) {
        return Scenarios.SCENARIOS.containsKey(name);
    }

    public static List<String> listScenarioNames() {
        return Scenarios.listScenarioNames();
    }

    public static List<ScenarioInfo> listScenarioInfos() {
        List<ScenarioInfo> out = new ArrayList<>();
        for (Scenarios.ScenarioMeta meta : Scenarios.listScenarioMetadata()) {
            out.add(toScenarioInfo(meta));
        }
        return out;
    }

    public static ScenarioInfo getScenarioInfo(String name) {
        Scenarios.ScenarioMeta meta = Scenarios.metadata(name);
        return meta == null ? null : toScenarioInfo(meta);
    }

    public static double defaultDurationForScenario(String name) {
        return Scenarios.defaultDurationForScenario(name);
    }

    private static ScenarioInfo toScenarioInfo(Scenarios.ScenarioMeta meta) {
        return new ScenarioInfo(
                meta.key,
                meta.titleEn,
                meta.titleZh,
                meta.briefEn,
                meta.briefZh,
                meta.recommendedSide,
                meta.difficulty,
                meta.defaultDurationS,
                meta.missionPreset.name(),
                new ArrayList<>(meta.tags));
    }

    public static RunResult runScenario(
            Config config, String scenario, double duration, long seed, boolean includeEvents, int maxEvents) {
        SimulationEngine engine = new SimulationEngine(config, Scenarios.buildScenario(scenario), seed);
        SimulationState state = engine.run(duration);

        List<String> recentEvents = includeEvents ? formatRecentEvents(state.eventLog, maxEvents) : List.of();
        return new RunResult(SimulationEngine.summarizeState(state), recentEvents);
    }

    public static RunReport runScenarioReport(
            Config config,
            String scenario,
            double duration,
            long seed,
            String playerSideRaw,
            int maxRecentEvents) {
        List<Entity> initialEntities = Scenarios.buildScenario(scenario);
        Map<String, Integer> initialAliveBySide = new HashMap<>();
        for (Entity entity : initialEntities) {
            initialAliveBySide.merge(entity.sideId, 1, Integer::sum);
        }

        SimulationEngine engine = new SimulationEngine(config, initialEntities, seed);
        SimulationState state = engine.run(duration);
        String playerSide = playerSideRaw == null || playerSideRaw.isBlank() ? "BLUE" : playerSideRaw.trim().toUpperCase();

        int friendlyInitial = initialAliveBySide.getOrDefault(playerSide, 0);
        int enemyInitial = 0;
        for (Map.Entry<String, Integer> entry : initialAliveBySide.entrySet()) {
            if (!entry.getKey().equals(playerSide)) {
                enemyInitial += entry.getValue();
            }
        }
        MissionScoring.MissionScore missionScore =
                MissionScoring.evaluate(state, playerSide, friendlyInitial, enemyInitial, duration, scenario);

        Map<String, LocalSuperioritySnapshot> latestSuperiorityBySide = new HashMap<>();
        for (LocalSuperioritySnapshot snapshot : state.superiority) {
            latestSuperiorityBySide.put(snapshot.sideId, snapshot);
        }

        Map<String, Integer> sideTotals = new HashMap<>();
        Map<String, Integer> sideAlive = new HashMap<>();
        Map<String, Double> sideExposure = new HashMap<>();
        Map<String, Double> sideTrackQualitySum = new HashMap<>();
        Map<String, Double> sideFireControlSum = new HashMap<>();
        Map<String, Integer> sideTrackCount = new HashMap<>();
        Map<String, Double> sideNetworkIntegritySum = new HashMap<>();
        Map<String, Integer> sideNetworkCount = new HashMap<>();
        for (Entity entity : state.entities.values()) {
            sideTotals.merge(entity.sideId, 1, Integer::sum);
            if (!entity.alive) {
                continue;
            }
            sideAlive.merge(entity.sideId, 1, Integer::sum);
            sideExposure.merge(entity.sideId, entity.emission.exposureScore, Double::sum);
            if (entity.network != null) {
                sideNetworkIntegritySum.merge(entity.sideId, entity.network.trustIntegrity, Double::sum);
                sideNetworkCount.merge(entity.sideId, 1, Integer::sum);
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                Entity target = state.entities.get(track.targetEntityId);
                if (target != null && target.alive) {
                    sideTrackQualitySum.merge(entity.sideId, track.trackQuality, Double::sum);
                    sideFireControlSum.merge(entity.sideId, track.fireControlQuality, Double::sum);
                    sideTrackCount.merge(entity.sideId, 1, Integer::sum);
                }
            }
        }

        List<SideReport> sideReports = new ArrayList<>();
        for (String side : new TreeSet<>(sideTotals.keySet())) {
            int total = sideTotals.getOrDefault(side, 0);
            int alive = sideAlive.getOrDefault(side, 0);
            int tracks = sideTrackCount.getOrDefault(side, 0);
            double avgExposure = alive <= 0 ? 0.0 : sideExposure.getOrDefault(side, 0.0) / alive;
            double avgTrackQ = tracks <= 0 ? 0.0 : sideTrackQualitySum.getOrDefault(side, 0.0) / tracks;
            double avgFc = tracks <= 0 ? 0.0 : sideFireControlSum.getOrDefault(side, 0.0) / tracks;
            int networkN = sideNetworkCount.getOrDefault(side, 0);
            double avgNetworkIntegrity =
                    networkN <= 0 ? 0.0 : sideNetworkIntegritySum.getOrDefault(side, 0.0) / networkN;
            LocalSuperioritySnapshot superiority = latestSuperiorityBySide.get(side);
            sideReports.add(new SideReport(
                    side,
                    alive,
                    total,
                    tracks,
                    avgTrackQ,
                    avgFc,
                    avgExposure,
                    avgNetworkIntegrity,
                    superiority == null ? 0.0 : superiority.localInfoAdvantage,
                    superiority == null ? 0.0 : superiority.localSpectrumAdvantage,
                    superiority == null ? 0.0 : superiority.engagementReadiness));
        }

        Map<EventType, Integer> eventCounts = new EnumMap<>(EventType.class);
        for (EventLogRecord event : state.eventLog) {
            eventCounts.merge(event.eventType, 1, Integer::sum);
        }
        List<EventCount> eventTypeCounts = new ArrayList<>();
        for (EventType type : EventType.values()) {
            Integer count = eventCounts.get(type);
            if (count != null && count > 0) {
                eventTypeCounts.add(new EventCount(type.name(), count));
            }
        }

        long missilesHit = state.missiles.stream().filter(m -> "hit".equals(m.result)).count();
        long missilesMiss = state.missiles.stream().filter(m -> "miss".equals(m.result)).count();
        int totalEntities = state.entities.size();
        int aliveEntities = (int) state.entities.values().stream().filter(e -> e.alive).count();
        int missilesLaunched = eventCounts.getOrDefault(EventType.MISSILE_LAUNCH, 0);
        List<String> recentEvents = formatRecentEvents(state.eventLog, maxRecentEvents);

        return new RunReport(
                scenario,
                seed,
                duration,
                state.simulationTimeS,
                playerSide,
                SimulationEngine.summarizeState(state),
                totalEntities,
                aliveEntities,
                missilesLaunched,
                (int) missilesHit,
                (int) missilesMiss,
                missionScore.totalScore(),
                missionScore.victoryThreshold(),
                missionScore.defeatThreshold(),
                missionScore.presetName(),
                missionScore.friendlyAlive(),
                missionScore.enemyAlive(),
                missionScore.friendlyLost(),
                missionScore.enemyKilled(),
                sideReports,
                eventTypeCounts,
                state.eventLog.size(),
                recentEvents);
    }

    private static List<String> formatRecentEvents(List<EventLogRecord> eventLog, int maxEvents) {
        List<String> recentEvents = new ArrayList<>();
        int limit = Math.max(0, maxEvents);
        int start = Math.max(0, eventLog.size() - limit);
        for (int i = start; i < eventLog.size(); i++) {
            EventLogRecord e = eventLog.get(i);
            recentEvents.add(String.format(
                    "%6.2fs %-20s actor=%s track=%s details=%s",
                    e.timestampS, e.eventType, e.actorEntityId, e.relatedTrackId, e.details));
        }
        return recentEvents;
    }

    public static void playScenarioInteractive(
            Config config,
            String scenario,
            long seed,
            String playerSide,
            double missionDurationS,
            double turnSeconds,
            int recentEventsLimit)
            throws IOException {
        PlayableLoop.run(config, scenario, seed, playerSide, missionDurationS, turnSeconds, recentEventsLimit);
    }

    public static LiveSession createLiveSession(Config config, String scenario, long seed) {
        return new LiveSession(config, scenario, seed);
    }

    public static final class LiveSession {
        private final Config config;
        private final String scenario;
        private final SimulationEngine engine;
        private final SimulationState state;
        private int eventCursor;
        private final Map<String, Integer> initialSideAlive = new HashMap<>();

        private LiveSession(Config config, String scenario, long seed) {
            this.config = config;
            this.scenario = scenario;
            this.engine = new SimulationEngine(config, Scenarios.buildScenario(scenario), seed);
            this.state = engine.getState();
            this.eventCursor = state.eventLog.size();
            for (Entity entity : state.entities.values()) {
                initialSideAlive.merge(entity.sideId, 1, Integer::sum);
            }
        }

        public synchronized void stepTicks(int ticks) {
            int safe = Math.max(1, ticks);
            for (int i = 0; i < safe; i++) {
                engine.step();
            }
        }

        public synchronized FrameSnapshot snapshot(String playerSide, double missionDurationS, int maxRecentEvents) {
            List<EntitySnapshot> entities = new ArrayList<>();
            for (Entity entity : state.entities.values()) {
                int missiles = entity.weapon == null ? 0 : entity.weapon.missilesAvailable;
                String radarMode = entity.radarSensor == null ? "N/A" : entity.radarSensor.mode.name();
                entities.add(new EntitySnapshot(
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

            List<TrackSnapshot> tracks = new ArrayList<>();
            for (Entity entity : state.entities.values()) {
                if (!entity.alive) {
                    continue;
                }
                for (Track track : entity.trackManager.tracksByTarget.values()) {
                    tracks.add(new TrackSnapshot(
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

            List<MissileSnapshot> missiles = new ArrayList<>();
            for (MissileState missile : state.missiles) {
                Entity shooter = state.entities.get(missile.shooterEntityId);
                Entity target = state.entities.get(missile.targetEntityId);
                if (shooter == null || target == null) {
                    continue;
                }
                double duration =
                        Math.max(config.missile.endgameTimeS(), config.missile.terminalTimeS()) + 0.5;
                double elapsed = Math.max(0.0, state.simulationTimeS - missile.launchTimeS);
                double progress = airbattle.Math3D.clamp(elapsed / duration);
                double x = shooter.transform.positionM.x()
                        + (target.transform.positionM.x() - shooter.transform.positionM.x()) * progress;
                double y = shooter.transform.positionM.y()
                        + (target.transform.positionM.y() - shooter.transform.positionM.y()) * progress;
                double zLinear = shooter.transform.positionM.z()
                        + (target.transform.positionM.z() - shooter.transform.positionM.z()) * progress;
                double arc = 2000.0 * 4.0 * progress * (1.0 - progress);
                double z = Math.max(0.0, zLinear + arc);
                missiles.add(new MissileSnapshot(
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
                        x,
                        y,
                        z));
            }

            Map<String, LocalSuperioritySnapshot> latestBySide = new LinkedHashMap<>();
            for (LocalSuperioritySnapshot snapshot : state.superiority) {
                latestBySide.put(snapshot.sideId, snapshot);
            }
            List<SideSnapshot> sides = new ArrayList<>();
            for (String sideId : new TreeSet<>(latestBySide.keySet())) {
                LocalSuperioritySnapshot snapshot = latestBySide.get(sideId);
                sides.add(new SideSnapshot(
                        sideId,
                        snapshot.avgTrackQuality,
                        snapshot.avgWeaponSupportQuality,
                        snapshot.avgNetworkIntegrity,
                        snapshot.avgOwnExposure,
                        snapshot.localInfoAdvantage,
                        snapshot.localSpectrumAdvantage,
                        snapshot.engagementReadiness));
            }

            List<String> recentEvents = new ArrayList<>();
            int limit = Math.max(0, maxRecentEvents);
            if (limit > 0) {
                int totalNew = state.eventLog.size() - eventCursor;
                int start = eventCursor;
                if (totalNew > limit) {
                    start = state.eventLog.size() - limit;
                }
                for (int i = Math.max(0, start); i < state.eventLog.size(); i++) {
                    EventLogRecord e = state.eventLog.get(i);
                    recentEvents.add(String.format(
                            "%6.2fs %-20s actor=%s track=%s details=%s",
                            e.timestampS, e.eventType, e.actorEntityId, e.relatedTrackId, e.details));
                }
            }
            eventCursor = state.eventLog.size();

            int initialFriendly = initialSideAlive.getOrDefault(playerSide, 0);
            int initialEnemy = 0;
            for (Map.Entry<String, Integer> e : initialSideAlive.entrySet()) {
                if (!e.getKey().equals(playerSide)) {
                    initialEnemy += e.getValue();
                }
            }

            MissionScoring.MissionScore missionScore =
                    MissionScoring.evaluate(state, playerSide, initialFriendly, initialEnemy, missionDurationS, scenario);
            List<ObjectiveSnapshot> objectives = new ArrayList<>();
            for (MissionScoring.ObjectiveProgress objective : missionScore.objectives()) {
                objectives.add(new ObjectiveSnapshot(
                        objective.key(),
                        objective.label(),
                        objective.value(),
                        objective.target(),
                        objective.normalized(),
                        objective.weight(),
                        objective.contribution(),
                        objective.met()));
            }

            return new FrameSnapshot(
                    state.simulationTimeS,
                    entities,
                    tracks,
                    missiles,
                    sides,
                    recentEvents,
                    missionScore.totalScore(),
                    missionScore.victoryThreshold(),
                    missionScore.defeatThreshold(),
                    missionScore.friendlyAlive(),
                    missionScore.enemyAlive(),
                    missionScore.friendlyLost(),
                    missionScore.enemyKilled(),
                    missionScore.presetName(),
                    objectives);
        }

        public synchronized void setFlightModel(String entityId, boolean enabled) {
            Entity entity = state.entities.get(entityId);
            if (entity == null) {
                return;
            }
            entity.flightModelEnabled = enabled;
            if (!enabled) {
                entity.turnRateCommandDegPerS = 0.0;
                entity.throttleCommand = 0.5;
                entity.climbRateCommandMps = 0.0;
                entity.lastThrottleActual = 0.5;
                entity.lastNormalLoadG = 1.0;
                entity.lastMachGAuthority = 1.0;
                entity.lastRollRateDegPerS = 0.0;
                entity.lastPitchRateDegPerS = 0.0;
                entity.lastYawRateDegPerS = 0.0;
                entity.lastAileronCommand = 0.0;
                entity.lastElevatorCommand = 0.0;
                entity.lastRudderCommand = 0.0;
                entity.lastAngleOfAttackDeg = 0.0;
                entity.lastSideslipDeg = 0.0;
                entity.attitudeInitialized = false;
            }
        }

        public synchronized void setThrottle(String entityId, double throttle) {
            Entity entity = state.entities.get(entityId);
            if (entity == null) {
                return;
            }
            entity.flightModelEnabled = true;
            entity.throttleCommand = airbattle.Math3D.clamp(throttle);
        }

        public synchronized void setTurnRate(String entityId, double turnRateDegPerS) {
            Entity entity = state.entities.get(entityId);
            if (entity == null) {
                return;
            }
            entity.flightModelEnabled = true;
            entity.turnRateCommandDegPerS = Math.max(-60.0, Math.min(60.0, turnRateDegPerS));
        }

        public synchronized void setClimbRate(String entityId, double climbRateMps) {
            Entity entity = state.entities.get(entityId);
            if (entity == null) {
                return;
            }
            entity.flightModelEnabled = true;
            entity.climbRateCommandMps = Math.max(-100.0, Math.min(100.0, climbRateMps));
        }

        public synchronized void setFlightPreset(String entityId, String preset) {
            Entity entity = state.entities.get(entityId);
            if (entity == null) {
                return;
            }
            applyFlightPreset(entity, preset);
        }

        public synchronized void setRadar(String entityId, boolean on) {
            Entity entity = state.entities.get(entityId);
            if (entity == null || entity.radarSensor == null) {
                return;
            }
            entity.emission.radarEmitting = on;
            if (!on) {
                entity.radarSensor.mode = RadarMode.SEARCH;
            }
        }

        public synchronized void setJammer(String entityId, boolean on) {
            Entity entity = state.entities.get(entityId);
            if (entity == null) {
                return;
            }
            entity.emission.jammerTransmitting = on;
            if (!on) {
                entity.ew.jamMode = JamMode.NONE;
            } else if (entity.ew.jamMode == JamMode.NONE) {
                entity.ew.jamMode = JamMode.ESCORT;
            }
        }

        public synchronized List<String> listEntitiesForSide(String sideId) {
            List<String> ids = new ArrayList<>();
            for (Entity entity : state.entities.values()) {
                if (entity.sideId.equals(sideId)) {
                    ids.add(entity.entityId);
                }
            }
            ids.sort(String::compareTo);
            return ids;
        }

        public synchronized boolean isAlive(String entityId) {
            Entity entity = state.entities.get(entityId);
            return entity != null && entity.alive;
        }

        private static void applyFlightPreset(Entity entity, String presetRaw) {
            String preset = presetRaw == null ? "" : presetRaw.trim().toLowerCase();
            entity.flightModelEnabled = true;
            switch (preset) {
                case "cruise" -> {
                    entity.throttleCommand = 0.62;
                    entity.turnRateCommandDegPerS = 0.0;
                    entity.climbRateCommandMps = 0.0;
                }
                case "intercept" -> {
                    entity.throttleCommand = 0.88;
                    entity.turnRateCommandDegPerS = 5.0;
                    entity.climbRateCommandMps = 8.0;
                }
                case "energy" -> {
                    entity.throttleCommand = 1.0;
                    entity.turnRateCommandDegPerS = 0.0;
                    entity.climbRateCommandMps = 15.0;
                }
                case "defensive" -> {
                    entity.throttleCommand = 0.84;
                    entity.turnRateCommandDegPerS = 18.0;
                    entity.climbRateCommandMps = 6.0;
                }
                default -> {
                    entity.throttleCommand = 0.75;
                    entity.turnRateCommandDegPerS = 0.0;
                    entity.climbRateCommandMps = 0.0;
                }
            }
        }
    }

    public record FrameSnapshot(
            double timeS,
            List<EntitySnapshot> entities,
            List<TrackSnapshot> tracks,
            List<MissileSnapshot> missiles,
            List<SideSnapshot> sides,
            List<String> recentEvents,
            double missionScore,
            double victoryThreshold,
            double defeatThreshold,
            int friendlyAlive,
            int enemyAlive,
            int friendlyLost,
            int enemyKilled,
            String missionPreset,
            List<ObjectiveSnapshot> objectives) {}

    public record EntitySnapshot(
            String entityId,
            String sideId,
            String category,
            boolean alive,
            double x,
            double y,
            double z,
            double vx,
            double vy,
            double vz,
            double exposure,
            boolean radarOn,
            String radarMode,
            boolean jammerOn,
            boolean flightModelEnabled,
            double throttle,
            double throttleActual,
            double turnRateDegPerS,
            double actualTurnRateDegPerS,
            double turnEnvelope,
            double normalLoadG,
            double specificExcessAccelMps2,
            double airDensityRatio,
            double bankAngleDeg,
            double mach,
            double stallFactor,
            double machGAuthority,
            double yawDeg,
            double pitchDeg,
            double rollDeg,
            double rollRateDegPerS,
            double pitchRateDegPerS,
            double yawRateDegPerS,
            double aileronCommand,
            double elevatorCommand,
            double rudderCommand,
            double angleOfAttackDeg,
            double sideslipDeg,
            double climbRateMps,
            int missiles,
            double networkTrust,
            double networkProbeSuspicion,
            String networkIntrusionStage,
            String ewProfileCurrent,
            String ewCoopRole,
            double ewCoopSyncScore) {}

    public record TrackSnapshot(
            String ownerEntityId,
            String ownerSideId,
            String targetEntityId,
            double x,
            double y,
            double z,
            double trackQuality,
            double fireControlQuality,
            double staleness,
            String state,
            double positionSigmaM,
            double velocitySigmaMps,
            double jammingContamination,
            String sourceSummary) {}

    public record MissileSnapshot(
            String missileId,
            String shooterEntityId,
            String targetEntityId,
            String sideId,
            String phase,
            boolean active,
            double supportQuality,
            double lockConfidence,
            boolean supportLost,
            boolean terminalAcquired,
            String result,
            double progress,
            double x,
            double y,
            double z) {}

    public record SideSnapshot(
            String sideId,
            double avgTrackQuality,
            double avgSupportQuality,
            double avgNetworkIntegrity,
            double avgExposure,
            double infoAdvantage,
            double spectrumAdvantage,
            double readiness) {}

    public record ObjectiveSnapshot(
            String key,
            String label,
            double value,
            double target,
            double normalized,
            double weight,
            double contribution,
            boolean met) {}

    public record ScenarioInfo(
            String key,
            String titleEn,
            String titleZh,
            String briefEn,
            String briefZh,
            String recommendedSide,
            int difficulty,
            double defaultDurationS,
            String missionPreset,
            List<String> tags) {}

    public record SideReport(
            String sideId,
            int aliveEntities,
            int totalEntities,
            int activeTracks,
            double avgTrackQuality,
            double avgFireControlQuality,
            double avgExposure,
            double avgNetworkIntegrity,
            double infoAdvantage,
            double spectrumAdvantage,
            double readiness) {}

    public record EventCount(String eventType, int count) {}

    public record RunReport(
            String scenario,
            long seed,
            double requestedDurationS,
            double simulatedTimeS,
            String playerSide,
            String summary,
            int totalEntities,
            int aliveEntities,
            int missilesLaunched,
            int missilesHit,
            int missilesMiss,
            double missionScore,
            double victoryThreshold,
            double defeatThreshold,
            String missionPreset,
            int friendlyAlive,
            int enemyAlive,
            int friendlyLost,
            int enemyKilled,
            List<SideReport> sides,
            List<EventCount> eventCounts,
            int totalEvents,
            List<String> recentEvents) {}

    public record RunResult(String summary, List<String> recentEvents) {}
}
