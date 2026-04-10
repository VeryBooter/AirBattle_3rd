/*
 * EN: Writers for machine-readable and human-readable run reports and scenario catalog exports.
 * 中文：用于导出机器可读/人工可读运行报告与场景目录的写入工具。
 */
package airbattle;

import airbattle.model.SimulationRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

public final class ReportWriters {
    private ReportWriters() {}

    public static void writeRunReportJson(Path outputPath, SimulationRunner.RunReport report) throws IOException {
        ensureParentDir(outputPath);
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        appendJsonField(sb, "generated_at_utc", Instant.now().toString(), true, 1);
        appendJsonField(sb, "scenario", report.scenario(), true, 1);
        appendJsonField(sb, "player_side", report.playerSide(), true, 1);
        appendJsonField(sb, "seed", report.seed(), false, 1);
        appendJsonField(sb, "requested_duration_s", report.requestedDurationS(), false, 1);
        appendJsonField(sb, "simulated_time_s", report.simulatedTimeS(), false, 1);
        appendJsonField(sb, "summary", report.summary(), true, 1);
        appendJsonField(sb, "total_entities", report.totalEntities(), false, 1);
        appendJsonField(sb, "alive_entities", report.aliveEntities(), false, 1);
        appendJsonField(sb, "missiles_launched", report.missilesLaunched(), false, 1);
        appendJsonField(sb, "missiles_hit", report.missilesHit(), false, 1);
        appendJsonField(sb, "missiles_miss", report.missilesMiss(), false, 1);
        appendJsonField(sb, "mission_score", report.missionScore(), false, 1);
        appendJsonField(sb, "victory_threshold", report.victoryThreshold(), false, 1);
        appendJsonField(sb, "defeat_threshold", report.defeatThreshold(), false, 1);
        appendJsonField(sb, "mission_preset", report.missionPreset(), true, 1);
        appendJsonField(sb, "friendly_alive", report.friendlyAlive(), false, 1);
        appendJsonField(sb, "enemy_alive", report.enemyAlive(), false, 1);
        appendJsonField(sb, "friendly_lost", report.friendlyLost(), false, 1);
        appendJsonField(sb, "enemy_killed", report.enemyKilled(), false, 1);
        appendJsonField(sb, "total_events", report.totalEvents(), false, 1);

        indent(sb, 1).append("\"sides\": [\n");
        for (int i = 0; i < report.sides().size(); i++) {
            SimulationRunner.SideReport side = report.sides().get(i);
            indent(sb, 2).append("{\n");
            appendJsonField(sb, "side_id", side.sideId(), true, 3);
            appendJsonField(sb, "alive_entities", side.aliveEntities(), false, 3);
            appendJsonField(sb, "total_entities", side.totalEntities(), false, 3);
            appendJsonField(sb, "active_tracks", side.activeTracks(), false, 3);
            appendJsonField(sb, "avg_track_quality", side.avgTrackQuality(), false, 3);
            appendJsonField(sb, "avg_fire_control_quality", side.avgFireControlQuality(), false, 3);
            appendJsonField(sb, "avg_exposure", side.avgExposure(), false, 3);
            appendJsonField(sb, "avg_network_integrity", side.avgNetworkIntegrity(), false, 3);
            appendJsonField(sb, "info_advantage", side.infoAdvantage(), false, 3);
            appendJsonField(sb, "spectrum_advantage", side.spectrumAdvantage(), false, 3);
            appendJsonField(sb, "readiness", side.readiness(), false, 3, false);
            indent(sb, 2).append("}");
            if (i + 1 < report.sides().size()) {
                sb.append(",");
            }
            sb.append("\n");
        }
        indent(sb, 1).append("],\n");

        indent(sb, 1).append("\"event_counts\": [\n");
        for (int i = 0; i < report.eventCounts().size(); i++) {
            SimulationRunner.EventCount event = report.eventCounts().get(i);
            indent(sb, 2).append("{\n");
            appendJsonField(sb, "event_type", event.eventType(), true, 3);
            appendJsonField(sb, "count", event.count(), false, 3, false);
            indent(sb, 2).append("}");
            if (i + 1 < report.eventCounts().size()) {
                sb.append(",");
            }
            sb.append("\n");
        }
        indent(sb, 1).append("],\n");

        indent(sb, 1).append("\"recent_events\": [\n");
        for (int i = 0; i < report.recentEvents().size(); i++) {
            indent(sb, 2).append("\"").append(escapeJson(report.recentEvents().get(i))).append("\"");
            if (i + 1 < report.recentEvents().size()) {
                sb.append(",");
            }
            sb.append("\n");
        }
        indent(sb, 1).append("]\n");
        sb.append("}\n");
        Files.writeString(outputPath, sb.toString());
    }

    public static void writeRunReportMarkdown(Path outputPath, SimulationRunner.RunReport report) throws IOException {
        ensureParentDir(outputPath);
        StringBuilder sb = new StringBuilder();
        sb.append("# AirBattle Run Report\n\n");
        sb.append("- scenario: `").append(report.scenario()).append("`\n");
        sb.append("- player_side: `").append(report.playerSide()).append("`\n");
        sb.append("- seed: `").append(report.seed()).append("`\n");
        sb.append("- requested_duration_s: `")
                .append(format(report.requestedDurationS()))
                .append("`\n");
        sb.append("- simulated_time_s: `").append(format(report.simulatedTimeS())).append("`\n");
        sb.append("- mission_preset: `").append(report.missionPreset()).append("`\n");
        sb.append("- mission_score: `")
                .append(format(report.missionScore()))
                .append("` (V>=")
                .append(format(report.victoryThreshold()))
                .append(", D<=")
                .append(format(report.defeatThreshold()))
                .append(")\n");
        sb.append("- friendly_alive/enemy_alive: `")
                .append(report.friendlyAlive())
                .append("/")
                .append(report.enemyAlive())
                .append("`\n");
        sb.append("- friendly_lost/enemy_killed: `")
                .append(report.friendlyLost())
                .append("/")
                .append(report.enemyKilled())
                .append("`\n");
        sb.append("- missiles launched/hit/miss: `")
                .append(report.missilesLaunched())
                .append("/")
                .append(report.missilesHit())
                .append("/")
                .append(report.missilesMiss())
                .append("`\n");
        sb.append("- total_events: `").append(report.totalEvents()).append("`\n\n");

        sb.append("## Side Snapshot\n\n");
        sb.append("| side | alive/total | tracks | avg_q | avg_fc | exposure | net | info | spectrum | readiness |\n");
        sb.append("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|\n");
        for (SimulationRunner.SideReport side : report.sides()) {
            sb.append("| ")
                    .append(side.sideId())
                    .append(" | ")
                    .append(side.aliveEntities())
                    .append("/")
                    .append(side.totalEntities())
                    .append(" | ")
                    .append(side.activeTracks())
                    .append(" | ")
                    .append(format(side.avgTrackQuality()))
                    .append(" | ")
                    .append(format(side.avgFireControlQuality()))
                    .append(" | ")
                    .append(format(side.avgExposure()))
                    .append(" | ")
                    .append(format(side.avgNetworkIntegrity()))
                    .append(" | ")
                    .append(format(side.infoAdvantage()))
                    .append(" | ")
                    .append(format(side.spectrumAdvantage()))
                    .append(" | ")
                    .append(format(side.readiness()))
                    .append(" |\n");
        }
        sb.append("\n");

        sb.append("## Event Counts\n\n");
        if (report.eventCounts().isEmpty()) {
            sb.append("- (none)\n\n");
        } else {
            for (SimulationRunner.EventCount eventCount : report.eventCounts()) {
                sb.append("- `")
                        .append(eventCount.eventType())
                        .append("`: ")
                        .append(eventCount.count())
                        .append("\n");
            }
            sb.append("\n");
        }

        sb.append("## Recent Events\n\n");
        if (report.recentEvents().isEmpty()) {
            sb.append("- (none)\n");
        } else {
            for (String line : report.recentEvents()) {
                sb.append("- ").append(line).append("\n");
            }
        }

        sb.append("\n## Summary\n\n");
        sb.append("```text\n").append(report.summary()).append("\n```\n");
        Files.writeString(outputPath, sb.toString());
    }

    public static void writeScenarioCatalogJson(Path outputPath, List<SimulationRunner.ScenarioInfo> scenarios)
            throws IOException {
        ensureParentDir(outputPath);
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        appendJsonField(sb, "generated_at_utc", Instant.now().toString(), true, 1);
        appendJsonField(sb, "scenario_count", scenarios.size(), false, 1);
        indent(sb, 1).append("\"scenarios\": [\n");
        for (int i = 0; i < scenarios.size(); i++) {
            SimulationRunner.ScenarioInfo info = scenarios.get(i);
            indent(sb, 2).append("{\n");
            appendJsonField(sb, "key", info.key(), true, 3);
            appendJsonField(sb, "title_en", info.titleEn(), true, 3);
            appendJsonField(sb, "title_zh", info.titleZh(), true, 3);
            appendJsonField(sb, "recommended_side", info.recommendedSide(), true, 3);
            appendJsonField(sb, "difficulty", info.difficulty(), false, 3);
            appendJsonField(sb, "default_duration_s", info.defaultDurationS(), false, 3);
            appendJsonField(sb, "mission_preset", info.missionPreset(), true, 3);
            appendJsonField(sb, "brief_en", info.briefEn(), true, 3);
            appendJsonField(sb, "brief_zh", info.briefZh(), true, 3);
            indent(sb, 3).append("\"tags\": [");
            for (int t = 0; t < info.tags().size(); t++) {
                sb.append("\"").append(escapeJson(info.tags().get(t))).append("\"");
                if (t + 1 < info.tags().size()) {
                    sb.append(", ");
                }
            }
            sb.append("]\n");
            indent(sb, 2).append("}");
            if (i + 1 < scenarios.size()) {
                sb.append(",");
            }
            sb.append("\n");
        }
        indent(sb, 1).append("]\n");
        sb.append("}\n");
        Files.writeString(outputPath, sb.toString());
    }

    private static void ensureParentDir(Path outputPath) throws IOException {
        Path parent = outputPath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }

    private static StringBuilder indent(StringBuilder sb, int level) {
        for (int i = 0; i < level; i++) {
            sb.append("  ");
        }
        return sb;
    }

    private static void appendJsonField(
            StringBuilder sb, String key, String value, boolean stringType, int indentLevel) {
        appendJsonField(sb, key, value, stringType, indentLevel, true);
    }

    private static void appendJsonField(
            StringBuilder sb, String key, String value, boolean stringType, int indentLevel, boolean trailingComma) {
        indent(sb, indentLevel).append("\"").append(escapeJson(key)).append("\": ");
        if (stringType) {
            sb.append("\"").append(escapeJson(value)).append("\"");
        } else {
            sb.append(value);
        }
        if (trailingComma) {
            sb.append(",");
        }
        sb.append("\n");
    }

    private static void appendJsonField(
            StringBuilder sb, String key, long value, boolean stringType, int indentLevel) {
        appendJsonField(sb, key, Long.toString(value), stringType, indentLevel, true);
    }

    private static void appendJsonField(
            StringBuilder sb, String key, int value, boolean stringType, int indentLevel) {
        appendJsonField(sb, key, Integer.toString(value), stringType, indentLevel, true);
    }

    private static void appendJsonField(
            StringBuilder sb, String key, int value, boolean stringType, int indentLevel, boolean trailingComma) {
        appendJsonField(sb, key, Integer.toString(value), stringType, indentLevel, trailingComma);
    }

    private static void appendJsonField(
            StringBuilder sb, String key, double value, boolean stringType, int indentLevel) {
        appendJsonField(sb, key, formatJsonNumber(value), stringType, indentLevel, true);
    }

    private static void appendJsonField(
            StringBuilder sb, String key, double value, boolean stringType, int indentLevel, boolean trailingComma) {
        appendJsonField(sb, key, formatJsonNumber(value), stringType, indentLevel, trailingComma);
    }

    private static String formatJsonNumber(double value) {
        if (Double.isFinite(value)) {
            return String.format(Locale.ROOT, "%.6f", value);
        }
        return "0.0";
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static String escapeJson(String in) {
        if (in == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(in.length() + 8);
        for (int i = 0; i < in.length(); i++) {
            char c = in.charAt(i);
            switch (c) {
                case '\\':
                    out.append("\\\\");
                    break;
                case '"':
                    out.append("\\\"");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                    break;
            }
        }
        return out.toString();
    }
}
