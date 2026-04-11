/*
 * EN: Live-session orchestration helpers (tick stepping, initial side counts, and snapshot cursor flow).
 * 中文：实时会话编排辅助（步进、初始阵营计数与快照游标流转）。
 */
package airbattle.model;

import airbattle.Config;
import java.util.HashMap;
import java.util.Map;

final class LiveSessionService {
    private LiveSessionService() {}

    static Map<String, Integer> countInitialAliveBySide(SimulationState state) {
        Map<String, Integer> initial = new HashMap<>();
        for (Entity entity : state.entities.values()) {
            initial.merge(entity.sideId, 1, Integer::sum);
        }
        return initial;
    }

    static void stepTicks(SimulationEngine engine, int ticks) {
        int safe = Math.max(1, ticks);
        for (int i = 0; i < safe; i++) {
            engine.step();
        }
    }

    static SnapshotResult snapshot(
            SimulationState state,
            Config config,
            String scenario,
            String playerSide,
            double missionDurationS,
            int maxRecentEvents,
            int eventCursor,
            Map<String, Integer> initialSideAlive) {
        LiveSnapshotAssembler.AssembledFrame assembled = SnapshotAssembler.assemble(
                state, config, scenario, playerSide, missionDurationS, maxRecentEvents, eventCursor, initialSideAlive);
        return new SnapshotResult(assembled.snapshot(), assembled.nextEventCursor());
    }

    record SnapshotResult(SimulationRunner.FrameSnapshot snapshot, int nextEventCursor) {}
}
