/*
 * EN: Scenario catalog query helpers (availability, listing, metadata conversion, and default duration lookup).
 * 中文：场景目录查询服务（可用性、列表、元数据转换与默认时长查询）。
 */
package airbattle.model;

import java.util.ArrayList;
import java.util.List;

final class ScenarioCatalogService {
    private ScenarioCatalogService() {}

    static boolean hasScenario(String name) {
        return Scenarios.SCENARIOS.containsKey(name);
    }

    static List<String> listScenarioNames() {
        return Scenarios.listScenarioNames();
    }

    static List<SimulationRunner.ScenarioInfo> listScenarioInfos() {
        List<SimulationRunner.ScenarioInfo> out = new ArrayList<>();
        for (Scenarios.ScenarioMeta meta : Scenarios.listScenarioMetadata()) {
            out.add(toScenarioInfo(meta));
        }
        return out;
    }

    static SimulationRunner.ScenarioInfo getScenarioInfo(String name) {
        Scenarios.ScenarioMeta meta = Scenarios.metadata(name);
        return meta == null ? null : toScenarioInfo(meta);
    }

    static double defaultDurationForScenario(String name) {
        return Scenarios.defaultDurationForScenario(name);
    }

    private static SimulationRunner.ScenarioInfo toScenarioInfo(Scenarios.ScenarioMeta meta) {
        return new SimulationRunner.ScenarioInfo(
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
}
