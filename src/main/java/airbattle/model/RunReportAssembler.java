/*
 * EN: Batch run-report assembler that computes side metrics, event counts, and mission score payloads.
 * 中文：批处理运行报告组装器，负责侧别指标、事件统计与任务评分输出组装。
 */
package airbattle.model;

import airbattle.Config;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

final class RunReportAssembler {
    private RunReportAssembler() {}

    static SimulationRunner.RunReport assemble(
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

        List<SimulationRunner.SideReport> sideReports = new ArrayList<>();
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
            sideReports.add(new SimulationRunner.SideReport(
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
        List<SimulationRunner.EventCount> eventTypeCounts = new ArrayList<>();
        for (EventType type : EventType.values()) {
            Integer count = eventCounts.get(type);
            if (count != null && count > 0) {
                eventTypeCounts.add(new SimulationRunner.EventCount(type.name(), count));
            }
        }

        long missilesHit = state.missiles.stream().filter(m -> "hit".equals(m.result)).count();
        long missilesMiss = state.missiles.stream().filter(m -> "miss".equals(m.result)).count();
        int totalEntities = state.entities.size();
        int aliveEntities = (int) state.entities.values().stream().filter(e -> e.alive).count();
        int missilesLaunched = eventCounts.getOrDefault(EventType.MISSILE_LAUNCH, 0);
        List<String> recentEvents = EventLogFormatter.tail(state.eventLog, maxRecentEvents);

        return new SimulationRunner.RunReport(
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
}

