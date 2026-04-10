/*
 * EN: Mission objective presets and weighted score evaluation for victory/defeat decisions.
 * 中文：任务目标模板与加权评分计算，用于任务胜负判定。
 */
package airbattle.model;

import static airbattle.Math3D.clamp;

import java.util.ArrayList;
import java.util.List;

final class MissionScoring {
    private MissionScoring() {}

    enum Preset {
        INTERCEPT_WINDOW,
        EW_ESCORT,
        NETWORK_CONTEST,
        FUSION_SUPERIORITY,
        BALANCED
    }

    record ObjectiveSpec(String key, String label, double target, double weight) {}

    record ObjectiveProgress(
            String key,
            String label,
            double value,
            double target,
            double normalized,
            double weight,
            double contribution,
            boolean met) {}

    record MissionScore(
            String presetName,
            double totalScore,
            double victoryThreshold,
            double defeatThreshold,
            int friendlyAlive,
            int enemyAlive,
            int friendlyLost,
            int enemyKilled,
            List<ObjectiveProgress> objectives) {}

    static Preset presetForScenario(String scenario) {
        return Scenarios.missionPresetForScenario(scenario);
    }

    static MissionScore evaluate(
            SimulationState state,
            String playerSide,
            int initialFriendlyAlive,
            int initialEnemyAlive,
            double missionDurationS,
            String scenario) {
        Preset preset = presetForScenario(scenario);
        return evaluate(state, playerSide, initialFriendlyAlive, initialEnemyAlive, missionDurationS, preset);
    }

    static MissionScore evaluate(
            SimulationState state,
            String playerSide,
            int initialFriendlyAlive,
            int initialEnemyAlive,
            double missionDurationS,
            Preset preset) {
        int friendlyAlive = 0;
        int enemyAlive = 0;
        for (Entity entity : state.entities.values()) {
            if (!entity.alive) {
                continue;
            }
            if (entity.sideId.equals(playerSide)) {
                friendlyAlive += 1;
            } else {
                enemyAlive += 1;
            }
        }
        int friendlyLost = Math.max(0, initialFriendlyAlive - friendlyAlive);
        int enemyKilled = Math.max(0, initialEnemyAlive - enemyAlive);

        double survival = initialFriendlyAlive <= 0 ? 1.0 : clamp((double) friendlyAlive / initialFriendlyAlive);
        double attrition = initialEnemyAlive <= 0 ? 1.0 : clamp((double) enemyKilled / initialEnemyAlive);

        LocalSuperioritySnapshot latest = latestSuperiority(state, playerSide);
        double trackQuality = latest == null ? 0.0 : clamp(latest.avgTrackQuality);
        double supportQuality = latest == null ? 0.0 : clamp(latest.avgWeaponSupportQuality);
        double infoAdvantage = latest == null ? 0.5 : clamp(latest.localInfoAdvantage);
        double spectrumAdvantage = latest == null ? 0.5 : clamp(latest.localSpectrumAdvantage);
        double networkIntegrity = latest == null ? 0.5 : clamp(latest.avgNetworkIntegrity);
        double emconDiscipline = latest == null ? 0.5 : clamp(1.0 - latest.avgOwnExposure);

        List<ObjectiveSpec> specs = objectiveSpecs(preset);
        List<ObjectiveProgress> progress = new ArrayList<>();
        double totalScore = 0.0;
        for (ObjectiveSpec spec : specs) {
            double value = switch (spec.key()) {
                case "SURVIVAL" -> survival;
                case "ATTRITION" -> attrition;
                case "TRACK_QUALITY" -> trackQuality;
                case "SUPPORT_QUALITY" -> supportQuality;
                case "INFO_ADVANTAGE" -> infoAdvantage;
                case "SPECTRUM_ADVANTAGE" -> spectrumAdvantage;
                case "NETWORK_INTEGRITY" -> networkIntegrity;
                case "EMCON_DISCIPLINE" -> emconDiscipline;
                default -> 0.0;
            };
            double normalized = spec.target() <= 0.0 ? 1.0 : clamp(value / spec.target());
            double contribution = normalized * spec.weight();
            totalScore += contribution;
            progress.add(new ObjectiveProgress(
                    spec.key(),
                    spec.label(),
                    value,
                    spec.target(),
                    normalized,
                    spec.weight(),
                    contribution,
                    value >= spec.target()));
        }

        return new MissionScore(
                preset.name(),
                clamp(totalScore),
                victoryThreshold(preset),
                defeatThreshold(preset),
                friendlyAlive,
                enemyAlive,
                friendlyLost,
                enemyKilled,
                progress);
    }

    static double victoryThreshold(Preset preset) {
        return switch (preset) {
            case INTERCEPT_WINDOW -> 0.60;
            case EW_ESCORT -> 0.58;
            case NETWORK_CONTEST -> 0.57;
            case FUSION_SUPERIORITY -> 0.59;
            case BALANCED -> 0.58;
        };
    }

    static double defeatThreshold(Preset preset) {
        return switch (preset) {
            case INTERCEPT_WINDOW -> 0.40;
            case EW_ESCORT -> 0.38;
            case NETWORK_CONTEST -> 0.37;
            case FUSION_SUPERIORITY -> 0.39;
            case BALANCED -> 0.38;
        };
    }

    private static LocalSuperioritySnapshot latestSuperiority(SimulationState state, String playerSide) {
        for (int i = state.superiority.size() - 1; i >= 0; i--) {
            LocalSuperioritySnapshot snapshot = state.superiority.get(i);
            if (snapshot.sideId.equals(playerSide)) {
                return snapshot;
            }
        }
        return null;
    }

    private static List<ObjectiveSpec> objectiveSpecs(Preset preset) {
        return switch (preset) {
            case INTERCEPT_WINDOW -> List.of(
                    new ObjectiveSpec("SURVIVAL", "friendly survival", 0.70, 0.30),
                    new ObjectiveSpec("ATTRITION", "enemy attrition", 0.55, 0.35),
                    new ObjectiveSpec("TRACK_QUALITY", "track quality", 0.60, 0.20),
                    new ObjectiveSpec("SUPPORT_QUALITY", "support quality", 0.50, 0.15));
            case EW_ESCORT -> List.of(
                    new ObjectiveSpec("SURVIVAL", "friendly survival", 0.70, 0.25),
                    new ObjectiveSpec("ATTRITION", "enemy attrition", 0.40, 0.25),
                    new ObjectiveSpec("SPECTRUM_ADVANTAGE", "spectrum advantage", 0.60, 0.30),
                    new ObjectiveSpec("INFO_ADVANTAGE", "info advantage", 0.52, 0.20));
            case NETWORK_CONTEST -> List.of(
                    new ObjectiveSpec("SURVIVAL", "friendly survival", 0.65, 0.20),
                    new ObjectiveSpec("ATTRITION", "enemy attrition", 0.35, 0.20),
                    new ObjectiveSpec("NETWORK_INTEGRITY", "network integrity", 0.62, 0.30),
                    new ObjectiveSpec("SUPPORT_QUALITY", "support quality", 0.45, 0.30));
            case FUSION_SUPERIORITY -> List.of(
                    new ObjectiveSpec("SURVIVAL", "friendly survival", 0.70, 0.20),
                    new ObjectiveSpec("ATTRITION", "enemy attrition", 0.35, 0.20),
                    new ObjectiveSpec("INFO_ADVANTAGE", "info advantage", 0.58, 0.30),
                    new ObjectiveSpec("TRACK_QUALITY", "track quality", 0.64, 0.30));
            case BALANCED -> List.of(
                    new ObjectiveSpec("SURVIVAL", "friendly survival", 0.70, 0.25),
                    new ObjectiveSpec("ATTRITION", "enemy attrition", 0.45, 0.25),
                    new ObjectiveSpec("INFO_ADVANTAGE", "info advantage", 0.55, 0.25),
                    new ObjectiveSpec("EMCON_DISCIPLINE", "emcon discipline", 0.30, 0.25));
        };
    }
}
