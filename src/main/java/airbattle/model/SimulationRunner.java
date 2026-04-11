/*
 * EN: Public facade exposing batch runs, live sessions, snapshots, and control APIs.
 * 中文：对外门面层，提供批量运行、实时会话、快照与控制接口。
 */
package airbattle.model;

import airbattle.Config;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SimulationRunner {
    private SimulationRunner() {}

    public static boolean hasScenario(String name) {
        return ScenarioCatalogService.hasScenario(name);
    }

    public static List<String> listScenarioNames() {
        return ScenarioCatalogService.listScenarioNames();
    }

    public static List<ScenarioInfo> listScenarioInfos() {
        return ScenarioCatalogService.listScenarioInfos();
    }

    public static ScenarioInfo getScenarioInfo(String name) {
        return ScenarioCatalogService.getScenarioInfo(name);
    }

    public static double defaultDurationForScenario(String name) {
        return ScenarioCatalogService.defaultDurationForScenario(name);
    }

    public static RunResult runScenario(
            Config config, String scenario, double duration, long seed, boolean includeEvents, int maxEvents) {
        SimulationEngine engine = new SimulationEngine(config, Scenarios.buildScenario(scenario), seed);
        SimulationState state = engine.run(duration);

        List<String> recentEvents = includeEvents ? EventLogFormatter.tail(state.eventLog, maxEvents) : List.of();
        return new RunResult(SimulationEngine.summarizeState(state), recentEvents);
    }

    public static RunReport runScenarioReport(
            Config config,
            String scenario,
            double duration,
            long seed,
            String playerSideRaw,
            int maxRecentEvents) {
        return RunReportService.assemble(config, scenario, duration, seed, playerSideRaw, maxRecentEvents);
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
            this.initialSideAlive.putAll(LiveSessionService.countInitialAliveBySide(state));
        }

        public synchronized void stepTicks(int ticks) {
            LiveSessionService.stepTicks(engine, ticks);
        }

        public synchronized FrameSnapshot snapshot(String playerSide, double missionDurationS, int maxRecentEvents) {
            LiveSessionService.SnapshotResult assembled = LiveSessionService.snapshot(
                    state,
                    config,
                    scenario,
                    playerSide,
                    missionDurationS,
                    maxRecentEvents,
                    eventCursor,
                    initialSideAlive);
            eventCursor = assembled.nextEventCursor();
            return assembled.snapshot();
        }

        public synchronized void setFlightModel(String entityId, boolean enabled) {
            LiveControlService.setFlightModel(state, entityId, enabled);
        }

        public synchronized void setThrottle(String entityId, double throttle) {
            LiveControlService.setThrottle(state, entityId, throttle);
        }

        public synchronized void setTurnRate(String entityId, double turnRateDegPerS) {
            LiveControlService.setTurnRate(state, entityId, turnRateDegPerS);
        }

        public synchronized void setClimbRate(String entityId, double climbRateMps) {
            LiveControlService.setClimbRate(state, entityId, climbRateMps);
        }

        public synchronized void setFlightPreset(String entityId, String preset) {
            LiveControlService.setFlightPreset(state, entityId, preset);
        }

        public synchronized void setRadar(String entityId, boolean on) {
            LiveControlService.setRadar(state, entityId, on);
        }

        public synchronized void setJammer(String entityId, boolean on) {
            LiveControlService.setJammer(state, entityId, on);
        }

        public synchronized List<String> listEntitiesForSide(String sideId) {
            return LiveControlService.listEntitiesForSide(state, sideId);
        }

        public synchronized boolean isAlive(String entityId) {
            return LiveControlService.isAlive(state, entityId);
        }
    }

    public record CoreFrameSnapshot(
            double timeS,
            List<EntitySnapshot> entities,
            List<TrackSnapshot> tracks,
            List<MissileSnapshot> missiles,
            List<SideSnapshot> sides) {}

    public record DerivedFrameSnapshot(
            double missionScore,
            double victoryThreshold,
            double defeatThreshold,
            int friendlyAlive,
            int enemyAlive,
            int friendlyLost,
            int enemyKilled,
            String missionPreset,
            List<ObjectiveSnapshot> objectives) {}

    public record DebugFrameSnapshot(List<String> recentEvents) {}

    public record FrameSnapshot(CoreFrameSnapshot core, DerivedFrameSnapshot derived, DebugFrameSnapshot debug) {
        public double timeS() {
            return core.timeS();
        }

        public List<EntitySnapshot> entities() {
            return core.entities();
        }

        public List<TrackSnapshot> tracks() {
            return core.tracks();
        }

        public List<MissileSnapshot> missiles() {
            return core.missiles();
        }

        public List<SideSnapshot> sides() {
            return core.sides();
        }

        public List<String> recentEvents() {
            return debug.recentEvents();
        }

        public double missionScore() {
            return derived.missionScore();
        }

        public double victoryThreshold() {
            return derived.victoryThreshold();
        }

        public double defeatThreshold() {
            return derived.defeatThreshold();
        }

        public int friendlyAlive() {
            return derived.friendlyAlive();
        }

        public int enemyAlive() {
            return derived.enemyAlive();
        }

        public int friendlyLost() {
            return derived.friendlyLost();
        }

        public int enemyKilled() {
            return derived.enemyKilled();
        }

        public String missionPreset() {
            return derived.missionPreset();
        }

        public List<ObjectiveSnapshot> objectives() {
            return derived.objectives();
        }
    }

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
