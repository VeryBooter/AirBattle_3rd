/*
 * EN: Stable façade for assembling live frame snapshots from simulation state.
 * 中文：实时帧快照组装门面，提供稳定调用入口。
 */
package airbattle.model;

import airbattle.Config;
import java.util.Map;

final class SnapshotAssembler {
    private SnapshotAssembler() {}

    static LiveSnapshotAssembler.AssembledFrame assemble(
            SimulationState state,
            Config config,
            String scenario,
            String playerSide,
            double missionDurationS,
            int maxRecentEvents,
            int eventCursor,
            Map<String, Integer> initialSideAlive) {
        return LiveSnapshotAssembler.assemble(
                state, config, scenario, playerSide, missionDurationS, maxRecentEvents, eventCursor, initialSideAlive);
    }
}
