/*
 * EN: Command-line entry point for scenario run, terminal play, and 3D play modes.
 * 中文：命令行总入口，负责批量场景运行、终端可玩模式和 3D 可玩模式的启动。
 */
package airbattle;

import airbattle.campaign.CampaignStateStore;
import airbattle.model.SimulationRunner;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        Map<String, String> flags = parseFlags(args);
        if (flags.containsKey("help")) {
            printUsage();
            return;
        }
        if (flags.containsKey("validate-assets")) {
            String manifestPath = flags.getOrDefault("asset-manifest", AssetManager.DEFAULT_MANIFEST_PATH);
            validateAssets(Path.of(manifestPath));
            return;
        }
        if (flags.containsKey("list-scenarios")) {
            printScenarioList();
            return;
        }
        if (flags.containsKey("scenario-info")) {
            String scenarioInfoKey = flags.get("scenario-info");
            if (scenarioInfoKey == null || scenarioInfoKey.isBlank() || "true".equalsIgnoreCase(scenarioInfoKey)) {
                System.err.println("scenario-info requires a scenario key.");
                System.exit(2);
            }
            printScenarioInfo(scenarioInfoKey);
            return;
        }
        String catalogExportPath = optionalPathArg(flags, "export-catalog-json");
        if (catalogExportPath != null) {
            Path output = Path.of(catalogExportPath);
            ReportWriters.writeScenarioCatalogJson(output, SimulationRunner.listScenarioInfos());
            System.out.println("scenario_catalog_json=" + output.toAbsolutePath());
            if (!hasExplicitRunIntent(flags)) {
                return;
            }
        }
        Path userDataDir = Path.of(flags.getOrDefault("user-data-dir", "user_data"));
        String campaignProfile = flags.getOrDefault("campaign-profile", "default");
        if (flags.containsKey("campaign-init")) {
            CampaignStateStore.MigrationResult result =
                    CampaignStateStore.initializeOrMigrate(userDataDir, campaignProfile);
            System.out.printf(
                    "campaign_migration profile=%s dir=%s before=%d after=%d migrated=%s note=%s%n",
                    campaignProfile,
                    result.profileDir(),
                    result.schemaBefore(),
                    result.schemaAfter(),
                    result.migrated(),
                    result.note());
            return;
        }
        if (flags.containsKey("campaign-status")) {
            CampaignStateStore.CampaignSnapshot snapshot = CampaignStateStore.loadSnapshot(userDataDir, campaignProfile);
            System.out.println(CampaignStateStore.renderStatus(snapshot));
            int historyLimit = parsePositiveIntOrDefault(flags.get("campaign-history"), 8);
            List<String> lines = CampaignStateStore.tailHistory(userDataDir, campaignProfile, historyLimit);
            System.out.printf("campaign_history profile=%s lines=%d%n", campaignProfile, lines.size());
            for (String line : lines) {
                System.out.println(line);
            }
            return;
        }
        if (flags.containsKey("campaign-next")) {
            CampaignStateStore.NextMissionPlan plan = CampaignStateStore.planNextMission(userDataDir, campaignProfile);
            System.out.println(CampaignStateStore.renderNextMission(plan));
            return;
        }
        if (flags.containsKey("campaign-roadmap")) {
            CampaignStateStore.CampaignSnapshot snapshot = CampaignStateStore.loadSnapshot(userDataDir, campaignProfile);
            System.out.println(CampaignStateStore.renderRoadmap(snapshot));
            return;
        }
        if (flags.containsKey("campaign-roadmap-mermaid")) {
            CampaignStateStore.CampaignSnapshot snapshot = CampaignStateStore.loadSnapshot(userDataDir, campaignProfile);
            System.out.println(CampaignStateStore.renderRoadmapMermaid(snapshot));
            return;
        }
        if (flags.containsKey("campaign-path")) {
            int pathLines = parsePositiveIntOrDefault(flags.get("campaign-path"), 12);
            System.out.println(CampaignStateStore.renderPathReplay(userDataDir, campaignProfile, pathLines));
            return;
        }
        if (flags.containsKey("migrate-user-data")) {
            UserDataStore.MigrationResult result = UserDataStore.initializeOrMigrate(userDataDir);
            System.out.printf(
                    "user_data_migration dir=%s before=%d after=%d migrated=%s note=%s%n",
                    result.userDataDir(),
                    result.schemaBefore(),
                    result.schemaAfter(),
                    result.migrated(),
                    result.note());
            return;
        }
        if (flags.containsKey("history")) {
            int limit = parsePositiveIntOrDefault(flags.get("history"), 20);
            List<String> lines = UserDataStore.tailHistory(userDataDir, limit);
            System.out.printf("run_history dir=%s lines=%d%n", userDataDir.toAbsolutePath(), lines.size());
            for (String line : lines) {
                System.out.println(line);
            }
            return;
        }
        boolean campaignRecord = flags.containsKey("campaign");
        boolean campaignAuto = flags.containsKey("campaign-auto") || (campaignRecord && !flags.containsKey("scenario"));
        CampaignStateStore.NextMissionPlan autoPlan = null;
        String scenario;
        if (campaignAuto) {
            autoPlan = CampaignStateStore.planNextMission(userDataDir, campaignProfile);
            scenario = autoPlan.scenario();
            System.out.printf(
                    "campaign_auto profile=%s scenario=%s rationale=%s%n",
                    campaignProfile,
                    autoPlan.scenario(),
                    autoPlan.rationaleEn());
        } else {
            scenario = flags.getOrDefault("scenario", "clean_intercept");
        }
        double duration;
        if (flags.containsKey("duration")) {
            duration = Double.parseDouble(flags.get("duration"));
        } else if (autoPlan != null) {
            duration = autoPlan.defaultDurationS();
        } else {
            duration = SimulationRunner.defaultDurationForScenario(scenario);
        }
        long seed = Long.parseLong(flags.getOrDefault("seed", "42"));
        String configPath = flags.getOrDefault("config", "configs/default.properties");
        boolean showEvents = flags.containsKey("show-events");
        boolean play = flags.containsKey("play");
        boolean play3d = flags.containsKey("play-3d");
        String playerSide = flags.getOrDefault("player-side", "BLUE");
        double turnSeconds = Double.parseDouble(flags.getOrDefault("turn-seconds", "2.0"));
        int recentEvents = Integer.parseInt(flags.getOrDefault("recent-events", "8"));
        int reportEvents = Integer.parseInt(flags.getOrDefault("report-events", "80"));
        String reportJsonPath = optionalPathArg(flags, "report-json");
        String reportMdPath = optionalPathArg(flags, "report-md");
        boolean persistRunHistory = !flags.containsKey("no-run-history");

        if (!SimulationRunner.hasScenario(scenario)) {
            System.err.println("unknown scenario: " + scenario);
            System.err.println("valid: " + String.join(", ", SimulationRunner.listScenarioNames()));
            System.exit(2);
        }

        Config config = Config.load(Path.of(configPath));
        if (play3d) {
            Battle3DViewer.run(config, scenario, seed, playerSide, duration, recentEvents);
            return;
        }
        if (play) {
            SimulationRunner.playScenarioInteractive(
                    config, scenario, seed, playerSide, duration, turnSeconds, recentEvents);
            return;
        }

        SimulationRunner.RunReport report =
                SimulationRunner.runScenarioReport(config, scenario, duration, seed, playerSide, reportEvents);
        System.out.println("scenario=" + scenario);
        System.out.println(report.summary());
        if (showEvents) {
            System.out.println("events:");
            for (String line : report.recentEvents()) {
                System.out.println(line);
            }
        }
        if (reportJsonPath != null) {
            Path output = Path.of(reportJsonPath);
            ReportWriters.writeRunReportJson(output, report);
            System.out.println("report_json=" + output.toAbsolutePath());
        }
        if (reportMdPath != null) {
            Path output = Path.of(reportMdPath);
            ReportWriters.writeRunReportMarkdown(output, report);
            System.out.println("report_md=" + output.toAbsolutePath());
        }
        if (persistRunHistory) {
            UserDataStore.appendRunReport(userDataDir, report);
        }
        if (campaignRecord) {
            CampaignStateStore.CampaignSnapshot snapshot =
                    CampaignStateStore.recordMission(userDataDir, campaignProfile, report);
            System.out.printf(
                    "campaign_updated profile=%s missions=%d W/D/L=%d/%d/%d avg_score=%.3f last_outcome=%s%n",
                    snapshot.profile(),
                    snapshot.missionsPlayed(),
                    snapshot.victories(),
                    snapshot.draws(),
                    snapshot.defeats(),
                    snapshot.averageScore(),
                    snapshot.lastOutcome());
        }
    }

    private static Map<String, String> parseFlags(String[] args) {
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String token = args[i];
            if (!token.startsWith("--")) {
                continue;
            }
            String key = token.substring(2);
            if (isBooleanFlag(key)) {
                out.put(key, "true");
                continue;
            }
            if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                out.put(key, args[i + 1]);
                i += 1;
            } else {
                out.put(key, "true");
            }
        }
        return out;
    }

    private static boolean isBooleanFlag(String key) {
        return "show-events".equals(key)
                || "play".equals(key)
                || "play-3d".equals(key)
                || "help".equals(key)
                || "list-scenarios".equals(key)
                || "validate-assets".equals(key)
                || "migrate-user-data".equals(key)
                || "no-run-history".equals(key)
                || "campaign".equals(key)
                || "campaign-init".equals(key)
                || "campaign-status".equals(key)
                || "campaign-next".equals(key)
                || "campaign-roadmap".equals(key)
                || "campaign-roadmap-mermaid".equals(key)
                || "campaign-auto".equals(key);
    }

    private static void printUsage() {
        System.out.println("AirBattle CLI usage:");
        System.out.println("--scenario <name>          scenario name");
        System.out.println("--list-scenarios           print all scenario catalog entries (CN+EN)");
        System.out.println("--scenario-info <name>     print one scenario briefing/details (CN+EN)");
        System.out.println("--export-catalog-json <p>  export scenario catalog JSON (CN+EN metadata)");
        System.out.println("--duration <seconds>       mission duration");
        System.out.println("--seed <long>              random seed");
        System.out.println("--config <path>            config properties path");
        System.out.println("--show-events              print recent events (batch mode)");
        System.out.println("--report-events <n>        event lines included in report/show-events (default 80)");
        System.out.println("--report-json <path>       write structured run report JSON");
        System.out.println("--report-md <path>         write readable run report Markdown");
        System.out.println("--user-data-dir <path>     user data directory (default: user_data)");
        System.out.println("--migrate-user-data        initialize/migrate user data schema and exit");
        System.out.println("--history [n]              print latest run-history records from user data");
        System.out.println("--no-run-history           do not append this run to user history");
        System.out.println("--campaign                 record this run into campaign profile");
        System.out.println("--campaign-profile <name>  campaign profile id (default: default)");
        System.out.println("--campaign-init            initialize/migrate campaign savegraph and exit");
        System.out.println("--campaign-next            print suggested next campaign mission and exit");
        System.out.println("--campaign-roadmap         print campaign branch unlock map (CN+EN)");
        System.out.println("--campaign-roadmap-mermaid print campaign roadmap as mermaid graph text");
        System.out.println("--campaign-path [n]        print campaign mission replay path (default 12)");
        System.out.println("--campaign-auto            auto-select scenario from campaign progression");
        System.out.println("--campaign-status          print campaign status + recent campaign history");
        System.out.println("--campaign-history [n]     campaign-history lines shown with --campaign-status");
        System.out.println("--play                     interactive playable loop");
        System.out.println("--play-3d                  3D tactical viewer with live controls");
        System.out.println("--player-side <side>       player-controlled side in play mode");
        System.out.println("--turn-seconds <seconds>   play-mode command tick span");
        System.out.println("--recent-events <n>        default event lines per update in play mode");
        System.out.println("--validate-assets          validate manifest + LOD + mesh/polygon renderability");
        System.out.println("--asset-manifest <path>    manifest path used by --validate-assets");
        System.out.println("--help                     show this message");
    }

    private static void printScenarioList() {
        List<SimulationRunner.ScenarioInfo> infos = new ArrayList<>(SimulationRunner.listScenarioInfos());
        infos.sort((a, b) -> a.key().compareToIgnoreCase(b.key()));
        System.out.println("scenarios:");
        for (SimulationRunner.ScenarioInfo info : infos) {
            System.out.printf(
                    "- %s | %s / %s | diff=%d/5 | default=%.0fs | side=%s | preset=%s | tags=%s%n",
                    info.key(),
                    info.titleEn(),
                    info.titleZh(),
                    info.difficulty(),
                    info.defaultDurationS(),
                    info.recommendedSide(),
                    info.missionPreset(),
                    String.join(",", info.tags()));
        }
    }

    private static void printScenarioInfo(String key) {
        SimulationRunner.ScenarioInfo info = SimulationRunner.getScenarioInfo(key);
        if (info == null) {
            System.err.println("unknown scenario: " + key);
            System.err.println("valid: " + String.join(", ", SimulationRunner.listScenarioNames()));
            System.exit(2);
        }
        System.out.printf("scenario=%s%n", info.key());
        System.out.printf("title_en=%s%n", info.titleEn());
        System.out.printf("title_zh=%s%n", info.titleZh());
        System.out.printf("recommended_side=%s%n", info.recommendedSide());
        System.out.printf("difficulty=%d/5%n", info.difficulty());
        System.out.printf("default_duration_s=%.1f%n", info.defaultDurationS());
        System.out.printf("mission_preset=%s%n", info.missionPreset());
        System.out.printf("tags=%s%n", String.join(",", info.tags()));
        System.out.println("brief_en:");
        System.out.println(info.briefEn());
        System.out.println("brief_zh:");
        System.out.println(info.briefZh());
    }

    private static String optionalPathArg(Map<String, String> flags, String key) {
        if (!flags.containsKey(key)) {
            return null;
        }
        String value = flags.get(key);
        if (value == null || value.isBlank() || "true".equalsIgnoreCase(value)) {
            System.err.println(key + " requires a path value.");
            System.exit(2);
        }
        return value;
    }

    private static boolean hasExplicitRunIntent(Map<String, String> flags) {
        return flags.containsKey("scenario")
                || flags.containsKey("duration")
                || flags.containsKey("seed")
                || flags.containsKey("show-events")
                || flags.containsKey("play")
                || flags.containsKey("play-3d")
                || flags.containsKey("player-side")
                || flags.containsKey("turn-seconds")
                || flags.containsKey("recent-events")
                || flags.containsKey("report-json")
                || flags.containsKey("report-md")
                || flags.containsKey("campaign")
                || flags.containsKey("campaign-init")
                || flags.containsKey("campaign-status")
                || flags.containsKey("campaign-next")
                || flags.containsKey("campaign-roadmap")
                || flags.containsKey("campaign-roadmap-mermaid")
                || flags.containsKey("campaign-path")
                || flags.containsKey("campaign-auto")
                || flags.containsKey("history")
                || flags.containsKey("migrate-user-data");
    }

    private static int parsePositiveIntOrDefault(String raw, int fallback) {
        if (raw == null || raw.isBlank() || "true".equalsIgnoreCase(raw)) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return parsed > 0 ? parsed : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static void validateAssets(Path manifestPath) throws Exception {
        AssetManager manager = AssetManager.load(manifestPath);
        String[] categories = {"default", "aircraft", "awacs", "jammer", "decoy"};
        double[] depths = {20_000.0, 140_000.0, 300_000.0};
        for (String category : categories) {
            for (double depth : depths) {
                AssetManager.AssetSpec spec = manager.resolveEntityAsset(category, depth);
                assertRenderable(category + "@" + (int) depth, spec);
            }
        }
        AssetManager.AssetSpec missileNear = manager.resolveMissileAsset(25_000.0);
        AssetManager.AssetSpec missileMid = manager.resolveMissileAsset(120_000.0);
        AssetManager.AssetSpec missileFar = manager.resolveMissileAsset(280_000.0);
        assertRenderable("missile@near", missileNear);
        assertRenderable("missile@mid", missileMid);
        assertRenderable("missile@far", missileFar);
        System.out.printf(
                "asset_manifest_ok source=%s assets=%d near=%s mid=%s far=%s%n",
                manager.sourcePath(),
                manager.assetIds().size(),
                missileNear.assetId(),
                missileMid.assetId(),
                missileFar.assetId());
    }

    private static void assertRenderable(String key, AssetManager.AssetSpec spec) {
        if (spec == null) {
            throw new IllegalStateException("missing asset spec for " + key);
        }
        boolean hasMesh = spec.meshData() != null && !spec.meshData().faces().isEmpty();
        boolean hasPolygon = spec.points() != null && spec.points().size() >= 3;
        if (!hasMesh && !hasPolygon) {
            throw new IllegalStateException("asset " + spec.assetId() + " not renderable for " + key);
        }
        if (spec.sizeM() < 10.0) {
            throw new IllegalStateException("asset " + spec.assetId() + " has invalid size for " + key);
        }
    }
}
