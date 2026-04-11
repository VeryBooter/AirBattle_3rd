/*
 * EN: Stable façade for batch run-report assembly.
 * 中文：批处理运行报告组装的稳定服务门面。
 */
package airbattle.model;

import airbattle.Config;

final class RunReportService {
    private RunReportService() {}

    static SimulationRunner.RunReport assemble(
            Config config,
            String scenario,
            double duration,
            long seed,
            String playerSideRaw,
            int maxRecentEvents) {
        return RunReportAssembler.assemble(config, scenario, duration, seed, playerSideRaw, maxRecentEvents);
    }
}
