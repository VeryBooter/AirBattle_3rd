/*
 * EN: Versioned campaign savegraph storage, migration, progression planning, and mission-record persistence.
 * 中文：版本化战役存档图存储、迁移、进程规划与任务记录持久化。
 */
package airbattle.campaign;

import airbattle.model.SimulationRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class CampaignStateStore {
    public static final int CURRENT_SCHEMA_VERSION = 3;
    private static final int CURRENT_CAMPAIGN_VERSION = 2;
    private static final int MAX_PROGRESSION_TIER = 5;
    private static final int MAX_ADAPTATION_LEVEL = 5;
    private static final String STATE_FILE = "campaign_state.properties";
    private static final String HISTORY_FILE = "campaign_history.jsonl";
    private static final String LEGACY_STATE_FILE = "campaign_v1.properties";
    private static final String DEFAULT_DOCTRINE_KEY = "BALANCED_PRESSURE";

    private CampaignStateStore() {}

    public record MigrationResult(
            Path profileDir, int schemaBefore, int schemaAfter, boolean migrated, String note) {}

    public record CampaignSnapshot(
            String profile,
            int schemaVersion,
            int campaignVersion,
            int missionsPlayed,
            int victories,
            int defeats,
            int draws,
            double averageScore,
            String lastScenario,
            long lastSeed,
            double lastMissionScore,
            String lastOutcome,
            double threatLevel,
            int progressionTier,
            String nextScenarioHint,
            String nextBranchKey,
            String nextRationaleEn,
            String nextRationaleZh,
            String enemyDoctrineKey,
            int enemyAdaptationLevel,
            double networkThreatBias,
            double deceptionThreatBias,
            String updatedAtUtc) {}

    public record NextMissionPlan(
            String scenario,
            double defaultDurationS,
            int suggestedTier,
            double threatLevel,
            String doctrineKey,
            String branchKey,
            String rationaleEn,
            String rationaleZh) {}

    public record CampaignPathEntry(
            int missionNumber,
            String recordedAtUtc,
            String scenario,
            String outcome,
            double missionScore,
            long seed,
            String nextScenario,
            String branchKey,
            String doctrineKey,
            int adaptationLevel,
            double threatLevel) {}

    public static Path profileDir(Path userDataDir, String profileRaw) {
        String profile = sanitizeProfile(profileRaw);
        return userDataDir.toAbsolutePath().normalize().resolve("campaign").resolve(profile);
    }

    public static MigrationResult initializeOrMigrate(Path userDataDir, String profileRaw) throws IOException {
        Path profileDir = profileDir(userDataDir, profileRaw);
        Files.createDirectories(profileDir);

        Path statePath = profileDir.resolve(STATE_FILE);
        Path historyPath = profileDir.resolve(HISTORY_FILE);
        Path legacyPath = profileDir.resolve(LEGACY_STATE_FILE);

        int before = readSchemaVersion(statePath);
        boolean migrated = false;
        String note = "ok";

        if (before <= 0) {
            if (Files.isRegularFile(legacyPath)) {
                CampaignSnapshot legacy = readLegacySnapshot(legacyPath, sanitizeProfile(profileRaw));
                CampaignSnapshot repaired = withPlannedNext(legacy);
                writeSnapshot(statePath, repaired);
                Files.move(
                        legacyPath,
                        legacyPath.resolveSibling(LEGACY_STATE_FILE + ".migrated"),
                        StandardCopyOption.REPLACE_EXISTING);
                migrated = true;
                before = 1;
                note = "migrated_legacy_campaign_v1";
            } else {
                CampaignSnapshot fresh = withPlannedNext(defaultSnapshot(sanitizeProfile(profileRaw)));
                writeSnapshot(statePath, fresh);
                before = CURRENT_SCHEMA_VERSION;
                note = "initialized";
            }
        } else if (before < CURRENT_SCHEMA_VERSION) {
            CampaignSnapshot existing = readSnapshot(statePath, sanitizeProfile(profileRaw));
            CampaignSnapshot upgraded = withPlannedNext(new CampaignSnapshot(
                    existing.profile(),
                    CURRENT_SCHEMA_VERSION,
                    Math.max(existing.campaignVersion(), CURRENT_CAMPAIGN_VERSION),
                    existing.missionsPlayed(),
                    existing.victories(),
                    existing.defeats(),
                    existing.draws(),
                    existing.averageScore(),
                    existing.lastScenario(),
                    existing.lastSeed(),
                    existing.lastMissionScore(),
                    existing.lastOutcome(),
                    existing.threatLevel(),
                    existing.progressionTier(),
                    existing.nextScenarioHint(),
                    existing.nextBranchKey(),
                    existing.nextRationaleEn(),
                    existing.nextRationaleZh(),
                    existing.enemyDoctrineKey(),
                    existing.enemyAdaptationLevel(),
                    existing.networkThreatBias(),
                    existing.deceptionThreatBias(),
                    Instant.now().toString()));
            writeSnapshot(statePath, upgraded);
            migrated = true;
            note = "schema_upgrade";
        } else {
            CampaignSnapshot existing = readSnapshot(statePath, sanitizeProfile(profileRaw));
            CampaignSnapshot repaired = withPlannedNext(existing);
            if (!existing.equals(repaired)) {
                writeSnapshot(statePath, repaired);
                note = "state_repaired";
            }
        }

        if (!Files.isRegularFile(historyPath)) {
            Files.writeString(historyPath, "", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        }
        int after = CURRENT_SCHEMA_VERSION;
        return new MigrationResult(profileDir, before, after, migrated, note);
    }

    public static CampaignSnapshot loadSnapshot(Path userDataDir, String profileRaw) throws IOException {
        MigrationResult migration = initializeOrMigrate(userDataDir, profileRaw);
        Path statePath = migration.profileDir().resolve(STATE_FILE);
        return readSnapshot(statePath, sanitizeProfile(profileRaw));
    }

    public static NextMissionPlan planNextMission(Path userDataDir, String profileRaw) throws IOException {
        CampaignSnapshot snapshot = loadSnapshot(userDataDir, profileRaw);
        return computeNextMission(snapshot);
    }

    public static CampaignSnapshot recordMission(
            Path userDataDir, String profileRaw, SimulationRunner.RunReport report) throws IOException {
        MigrationResult migration = initializeOrMigrate(userDataDir, profileRaw);
        Path statePath = migration.profileDir().resolve(STATE_FILE);
        Path historyPath = migration.profileDir().resolve(HISTORY_FILE);
        CampaignSnapshot before = readSnapshot(statePath, sanitizeProfile(profileRaw));

        String outcome = resolveOutcome(report.missionScore(), report.victoryThreshold(), report.defeatThreshold());
        int missionsPlayed = before.missionsPlayed() + 1;
        int victories = before.victories() + ("VICTORY".equals(outcome) ? 1 : 0);
        int defeats = before.defeats() + ("DEFEAT".equals(outcome) ? 1 : 0);
        int draws = before.draws() + ("DRAW".equals(outcome) ? 1 : 0);
        double averageScore = rollingAverage(before.averageScore(), before.missionsPlayed(), report.missionScore());
        int progressionTier = updateProgressionTier(before.progressionTier(), outcome);
        double threatLevel = updateThreatLevel(before.threatLevel(), outcome, report.missionScore());
        ThreatLibrary.DoctrineState doctrine = ThreatLibrary.adaptDoctrine(before, report, outcome, threatLevel, progressionTier);

        CampaignSnapshot rawAfter = new CampaignSnapshot(
                before.profile(),
                CURRENT_SCHEMA_VERSION,
                Math.max(before.campaignVersion(), CURRENT_CAMPAIGN_VERSION),
                missionsPlayed,
                victories,
                defeats,
                draws,
                averageScore,
                report.scenario(),
                report.seed(),
                report.missionScore(),
                outcome,
                threatLevel,
                progressionTier,
                "",
                "",
                "",
                "",
                doctrine.doctrineKey(),
                doctrine.adaptationLevel(),
                doctrine.networkBias(),
                doctrine.deceptionBias(),
                Instant.now().toString());
        CampaignSnapshot after = withPlannedNext(rawAfter);
        writeSnapshot(statePath, after);

        String historyLine = String.format(
                Locale.ROOT,
                "{\"schema\":%d,\"recorded_at_utc\":\"%s\",\"profile\":\"%s\","
                        + "\"scenario\":\"%s\",\"seed\":%d,\"mission_score\":%.3f,"
                        + "\"victory_threshold\":%.3f,\"defeat_threshold\":%.3f,"
                        + "\"outcome\":\"%s\",\"friendly_alive\":%d,\"enemy_alive\":%d,"
                        + "\"friendly_lost\":%d,\"enemy_killed\":%d,"
                        + "\"threat_level\":%.3f,\"progression_tier\":%d,"
                        + "\"next_scenario\":\"%s\",\"next_branch\":\"%s\","
                        + "\"enemy_doctrine\":\"%s\",\"enemy_adaptation_level\":%d,"
                        + "\"network_bias\":%.3f,\"deception_bias\":%.3f}",
                CURRENT_SCHEMA_VERSION,
                escapeJson(Instant.now().toString()),
                escapeJson(after.profile()),
                escapeJson(report.scenario()),
                report.seed(),
                report.missionScore(),
                report.victoryThreshold(),
                report.defeatThreshold(),
                escapeJson(outcome),
                report.friendlyAlive(),
                report.enemyAlive(),
                report.friendlyLost(),
                report.enemyKilled(),
                after.threatLevel(),
                after.progressionTier(),
                escapeJson(after.nextScenarioHint()),
                escapeJson(after.nextBranchKey()),
                escapeJson(after.enemyDoctrineKey()),
                after.enemyAdaptationLevel(),
                after.networkThreatBias(),
                after.deceptionThreatBias());
        Files.writeString(historyPath, historyLine + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        return after;
    }

    public static List<String> tailHistory(Path userDataDir, String profileRaw, int maxLines) throws IOException {
        MigrationResult migration = initializeOrMigrate(userDataDir, profileRaw);
        Path historyPath = migration.profileDir().resolve(HISTORY_FILE);
        List<String> all = Files.isRegularFile(historyPath) ? Files.readAllLines(historyPath) : List.of();
        int keep = Math.max(0, maxLines);
        if (all.size() <= keep) {
            return all;
        }
        return new ArrayList<>(all.subList(all.size() - keep, all.size()));
    }

    public static String renderStatus(CampaignSnapshot snapshot) {
        return String.format(
                Locale.ROOT,
                "campaign profile=%s schema=%d campaign_version=%d missions=%d W/D/L=%d/%d/%d avg_score=%.3f"
                        + " threat=%.3f tier=%d doctrine=%s adapt=%d net_bias=%.3f dec_bias=%.3f"
                        + "%nlast scenario=%s seed=%d score=%.3f outcome=%s"
                        + "%nnext scenario=%s branch=%s | next_en=%s | next_zh=%s"
                        + "%nupdated=%s",
                snapshot.profile(),
                snapshot.schemaVersion(),
                snapshot.campaignVersion(),
                snapshot.missionsPlayed(),
                snapshot.victories(),
                snapshot.draws(),
                snapshot.defeats(),
                snapshot.averageScore(),
                snapshot.threatLevel(),
                snapshot.progressionTier(),
                snapshot.enemyDoctrineKey(),
                snapshot.enemyAdaptationLevel(),
                snapshot.networkThreatBias(),
                snapshot.deceptionThreatBias(),
                snapshot.lastScenario(),
                snapshot.lastSeed(),
                snapshot.lastMissionScore(),
                snapshot.lastOutcome(),
                snapshot.nextScenarioHint(),
                snapshot.nextBranchKey(),
                snapshot.nextRationaleEn(),
                snapshot.nextRationaleZh(),
                snapshot.updatedAtUtc());
    }

    public static String renderNextMission(NextMissionPlan plan) {
        return String.format(
                Locale.ROOT,
                "campaign_next scenario=%s default_duration_s=%.1f tier=%d threat=%.3f doctrine=%s branch=%s"
                        + "%nnext_en=%s"
                        + "%nnext_zh=%s",
                plan.scenario(),
                plan.defaultDurationS(),
                plan.suggestedTier(),
                plan.threatLevel(),
                plan.doctrineKey(),
                plan.branchKey(),
                plan.rationaleEn(),
                plan.rationaleZh());
    }

    public static String renderRoadmap(CampaignSnapshot snapshot) {
        ThreatLibrary.LibraryView view = ThreatLibrary.describeLibrary();
        StringBuilder out = new StringBuilder(2048);
        out.append(String.format(
                Locale.ROOT,
                "campaign_roadmap profile=%s doctrine=%s tier=%d adapt=%d threat=%.3f next=%s branch=%s%n",
                snapshot.profile(),
                snapshot.enemyDoctrineKey(),
                snapshot.progressionTier(),
                snapshot.enemyAdaptationLevel(),
                snapshot.threatLevel(),
                snapshot.nextScenarioHint(),
                snapshot.nextBranchKey()));
        out.append("base_branch start unlock_en=missions_played==0 unlock_zh=任务数为0 scenario=")
                .append(view.startScenario())
                .append('\n');
        out.append("base_branch recovery_high unlock_en=last_outcome=DEFEAT and threat>=0.65 unlock_zh=上次失败且威胁>=0.65 scenario=")
                .append(view.recoveryHighScenario())
                .append('\n');
        out.append("base_branch recovery_low unlock_en=last_outcome=DEFEAT and threat<0.65 unlock_zh=上次失败且威胁<0.65 scenario=")
                .append(view.recoveryLowScenario())
                .append('\n');
        out.append("base_branch draw_high unlock_en=last_outcome=DRAW and threat>=0.75 unlock_zh=上次平局且威胁>=0.75 scenario=")
                .append(view.drawHighScenario())
                .append('\n');
        out.append("base_branch draw_low unlock_en=last_outcome=DRAW and threat<0.75 unlock_zh=上次平局且威胁<0.75 scenario=")
                .append(view.drawLowScenario())
                .append('\n');
        out.append("base_branch doctrine unlock_en=last_outcome=VICTORY unlock_zh=上次胜利\n");
        out.append("unlock_formula doctrine_tier_slot=min(4, progression_tier + floor(enemy_adaptation_level/2))\n");
        out.append("unlock_formula doctrine_select=NETWORK_ATTACK if net_bias dominates, DECEPTION_HEAVY if dec_bias dominates, MULTI_VECTOR on high threat/adapt, else BALANCED_PRESSURE\n");
        for (ThreatLibrary.DoctrineTierRoute route : view.doctrineRoutes()) {
            out.append(String.format(
                            Locale.ROOT,
                            "doctrine_route doctrine=%s tier_slot=%d scenarios=%s%n",
                            route.doctrineKey(),
                            route.tierSlot(),
                            String.join(",", route.scenarios())))
                    .toString();
        }
        return out.toString().trim();
    }

    public static String renderRoadmapMermaid(CampaignSnapshot snapshot) {
        ThreatLibrary.LibraryView view = ThreatLibrary.describeLibrary();
        StringBuilder out = new StringBuilder(3072);
        out.append("flowchart TD\n");
        out.append("  START[\"start | missions_played==0\"] --> S0[\"").append(escapeMermaid(view.startScenario())).append("\"]\n");
        out.append("  FAILH[\"recovery_high | DEFEAT && threat>=0.65\"] --> FH[\"")
                .append(escapeMermaid(view.recoveryHighScenario()))
                .append("\"]\n");
        out.append("  FAILL[\"recovery_low | DEFEAT && threat<0.65\"] --> FL[\"")
                .append(escapeMermaid(view.recoveryLowScenario()))
                .append("\"]\n");
        out.append("  DRAWH[\"draw_high | DRAW && threat>=0.75\"] --> DH[\"")
                .append(escapeMermaid(view.drawHighScenario()))
                .append("\"]\n");
        out.append("  DRAWL[\"draw_low | DRAW && threat<0.75\"] --> DL[\"")
                .append(escapeMermaid(view.drawLowScenario()))
                .append("\"]\n");
        out.append("  WIN[\"doctrine branch | VICTORY\"] --> DROOT[\"tier_slot=min(4,tier+adapt/2)\"]\n");
        for (ThreatLibrary.DoctrineTierRoute route : view.doctrineRoutes()) {
            String nodeId = "D_" + route.doctrineKey() + "_T" + route.tierSlot();
            out.append("  DROOT --> ")
                    .append(nodeId)
                    .append("[\"")
                    .append(escapeMermaid(route.doctrineKey()))
                    .append(" T")
                    .append(route.tierSlot())
                    .append(" : ")
                    .append(escapeMermaid(String.join("/", route.scenarios())))
                    .append("\"]\n");
        }
        int currentTierSlot = clampDoctrineTierSlot(snapshot.progressionTier() + (snapshot.enemyAdaptationLevel() / 2));
        String currentNode = "D_" + normalizeDoctrine(snapshot.enemyDoctrineKey()) + "_T" + currentTierSlot;
        out.append("  NEXT[[\"next: ")
                .append(escapeMermaid(snapshot.nextScenarioHint()))
                .append(" | branch=")
                .append(escapeMermaid(snapshot.nextBranchKey()))
                .append("\"]]\n");
        out.append("  ").append(currentNode).append(" --> NEXT\n");
        out.append("  classDef active fill:#D6F5D6,stroke:#1F6F1F,color:#000;\n");
        out.append("  class ").append(currentNode).append(",NEXT active;\n");
        return out.toString().trim();
    }

    public static String renderPathReplay(Path userDataDir, String profileRaw, int maxLines) throws IOException {
        CampaignSnapshot snapshot = loadSnapshot(userDataDir, profileRaw);
        List<String> lines = tailHistory(userDataDir, profileRaw, maxLines);
        List<CampaignPathEntry> entries = parsePathEntries(lines, snapshot.missionsPlayed());
        StringBuilder out = new StringBuilder(2048);
        out.append(String.format(
                Locale.ROOT,
                "campaign_path profile=%s total_missions=%d showing=%d%n",
                snapshot.profile(),
                snapshot.missionsPlayed(),
                entries.size()));
        if (entries.isEmpty()) {
            out.append("campaign_path_empty=true");
            return out.toString();
        }
        for (CampaignPathEntry entry : entries) {
            out.append(String.format(
                            Locale.ROOT,
                            "#%d scenario=%s outcome=%s score=%.3f seed=%d next=%s branch=%s doctrine=%s adapt=%d threat=%.3f at=%s%n",
                            entry.missionNumber(),
                            entry.scenario(),
                            entry.outcome(),
                            entry.missionScore(),
                            entry.seed(),
                            entry.nextScenario(),
                            entry.branchKey(),
                            entry.doctrineKey(),
                            entry.adaptationLevel(),
                            entry.threatLevel(),
                            entry.recordedAtUtc()))
                    .toString();
        }
        return out.toString().trim();
    }

    private static CampaignSnapshot withPlannedNext(CampaignSnapshot snapshot) {
        NextMissionPlan plan = computeNextMission(snapshot);
        String doctrine = snapshot.enemyDoctrineKey() == null || snapshot.enemyDoctrineKey().isBlank()
                ? plan.doctrineKey()
                : snapshot.enemyDoctrineKey();
        return new CampaignSnapshot(
                snapshot.profile(),
                snapshot.schemaVersion(),
                snapshot.campaignVersion(),
                snapshot.missionsPlayed(),
                snapshot.victories(),
                snapshot.defeats(),
                snapshot.draws(),
                snapshot.averageScore(),
                snapshot.lastScenario(),
                snapshot.lastSeed(),
                snapshot.lastMissionScore(),
                snapshot.lastOutcome(),
                snapshot.threatLevel(),
                snapshot.progressionTier(),
                plan.scenario(),
                plan.branchKey(),
                plan.rationaleEn(),
                plan.rationaleZh(),
                doctrine,
                clampAdaptation(snapshot.enemyAdaptationLevel()),
                clamp01(snapshot.networkThreatBias()),
                clamp01(snapshot.deceptionThreatBias()),
                snapshot.updatedAtUtc());
    }

    private static NextMissionPlan computeNextMission(CampaignSnapshot snapshot) {
        ThreatLibrary.NextDirective directive = ThreatLibrary.plan(snapshot);
        String scenario = directive.scenario();
        String rationaleEn = directive.rationaleEn();
        String rationaleZh = directive.rationaleZh();
        if (!SimulationRunner.hasScenario(scenario)) {
            scenario = "clean_intercept";
            rationaleEn = "Fallback: selected mission missing, use clean_intercept.";
            rationaleZh = "回退：目标任务不存在，使用 clean_intercept。";
        }
        SimulationRunner.ScenarioInfo info = SimulationRunner.getScenarioInfo(scenario);
        double duration = info == null ? 40.0 : info.defaultDurationS();
        return new NextMissionPlan(
                scenario,
                duration,
                clampTier(snapshot.progressionTier()),
                clamp01(snapshot.threatLevel()),
                normalizeDoctrine(directive.doctrineKey()),
                sanitizeBranch(directive.branchKey()),
                rationaleEn,
                rationaleZh);
    }

    private static int readSchemaVersion(Path statePath) throws IOException {
        if (!Files.isRegularFile(statePath)) {
            return 0;
        }
        Properties properties = new Properties();
        try (var in = Files.newInputStream(statePath)) {
            properties.load(in);
        }
        return parseInt(properties.getProperty("schema_version"), 0);
    }

    private static CampaignSnapshot readLegacySnapshot(Path legacyPath, String profile) throws IOException {
        Properties properties = new Properties();
        try (var in = Files.newInputStream(legacyPath)) {
            properties.load(in);
        }
        int missions = parseInt(properties.getProperty("missions_played"), 0);
        int victories = parseInt(properties.getProperty("victories"), 0);
        int defeats = parseInt(properties.getProperty("defeats"), 0);
        int draws = parseInt(properties.getProperty("draws"), 0);
        double avg = parseDouble(properties.getProperty("average_score"), 0.0);
        String lastScenario = properties.getProperty("last_scenario", "none");
        long lastSeed = parseLong(properties.getProperty("last_seed"), 0L);
        double lastScore = parseDouble(properties.getProperty("last_mission_score"), 0.0);
        String lastOutcome = properties.getProperty("last_outcome", "NONE");
        int tier = clampTier(missions / 2);
        double threat = clamp01(0.40 + 0.08 * tier);
        int adaptation = clampAdaptation(tier / 2);
        return new CampaignSnapshot(
                profile,
                CURRENT_SCHEMA_VERSION,
                CURRENT_CAMPAIGN_VERSION,
                Math.max(0, missions),
                Math.max(0, victories),
                Math.max(0, defeats),
                Math.max(0, draws),
                clamp01(avg),
                lastScenario,
                lastSeed,
                clamp01(lastScore),
                lastOutcome,
                threat,
                tier,
                "clean_intercept",
                "start",
                "",
                "",
                DEFAULT_DOCTRINE_KEY,
                adaptation,
                clamp01(0.30 + 0.05 * tier),
                clamp01(0.32 + 0.04 * tier),
                Instant.now().toString());
    }

    private static CampaignSnapshot readSnapshot(Path statePath, String fallbackProfile) throws IOException {
        Properties properties = new Properties();
        try (var in = Files.newInputStream(statePath)) {
            properties.load(in);
        }
        String profile = properties.getProperty("profile", fallbackProfile);
        int schema = parseInt(properties.getProperty("schema_version"), CURRENT_SCHEMA_VERSION);
        int campaignVersion = parseInt(properties.getProperty("campaign_version"), CURRENT_CAMPAIGN_VERSION);
        int missions = parseInt(properties.getProperty("missions_played"), 0);
        int victories = parseInt(properties.getProperty("victories"), 0);
        int defeats = parseInt(properties.getProperty("defeats"), 0);
        int draws = parseInt(properties.getProperty("draws"), 0);
        double avg = parseDouble(properties.getProperty("average_score"), 0.0);
        String lastScenario = properties.getProperty("last_scenario", "none");
        long lastSeed = parseLong(properties.getProperty("last_seed"), 0L);
        double lastScore = parseDouble(properties.getProperty("last_mission_score"), 0.0);
        String lastOutcome = properties.getProperty("last_outcome", "NONE");
        double threatLevel = parseDouble(properties.getProperty("threat_level"), 0.35);
        int progressionTier = parseInt(properties.getProperty("progression_tier"), 0);
        String nextScenarioHint = properties.getProperty("next_scenario_hint", "clean_intercept");
        String nextBranchKey = properties.getProperty("next_branch_key", "start");
        String nextRationaleEn = properties.getProperty("next_rationale_en", "");
        String nextRationaleZh = properties.getProperty("next_rationale_zh", "");
        String enemyDoctrineKey = properties.getProperty("enemy_doctrine_key", DEFAULT_DOCTRINE_KEY);
        int enemyAdaptationLevel = parseInt(properties.getProperty("enemy_adaptation_level"), 0);
        double networkThreatBias = parseDouble(properties.getProperty("network_threat_bias"), 0.35);
        double deceptionThreatBias = parseDouble(properties.getProperty("deception_threat_bias"), 0.35);
        String updatedAt = properties.getProperty("updated_at_utc", Instant.now().toString());
        return new CampaignSnapshot(
                profile,
                schema,
                campaignVersion,
                Math.max(0, missions),
                Math.max(0, victories),
                Math.max(0, defeats),
                Math.max(0, draws),
                clamp01(avg),
                lastScenario,
                lastSeed,
                clamp01(lastScore),
                lastOutcome,
                clamp01(threatLevel),
                clampTier(progressionTier),
                nextScenarioHint,
                sanitizeBranch(nextBranchKey),
                nextRationaleEn,
                nextRationaleZh,
                normalizeDoctrine(enemyDoctrineKey),
                clampAdaptation(enemyAdaptationLevel),
                clamp01(networkThreatBias),
                clamp01(deceptionThreatBias),
                updatedAt);
    }

    private static CampaignSnapshot defaultSnapshot(String profile) {
        return new CampaignSnapshot(
                profile,
                CURRENT_SCHEMA_VERSION,
                CURRENT_CAMPAIGN_VERSION,
                0,
                0,
                0,
                0,
                0.0,
                "none",
                0L,
                0.0,
                "NONE",
                0.35,
                0,
                "clean_intercept",
                "start",
                "Campaign start baseline.",
                "战役初始基线。",
                DEFAULT_DOCTRINE_KEY,
                0,
                0.35,
                0.35,
                Instant.now().toString());
    }

    private static void writeSnapshot(Path statePath, CampaignSnapshot snapshot) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("schema_version", Integer.toString(snapshot.schemaVersion()));
        properties.setProperty("campaign_version", Integer.toString(snapshot.campaignVersion()));
        properties.setProperty("profile", snapshot.profile());
        properties.setProperty("missions_played", Integer.toString(snapshot.missionsPlayed()));
        properties.setProperty("victories", Integer.toString(snapshot.victories()));
        properties.setProperty("defeats", Integer.toString(snapshot.defeats()));
        properties.setProperty("draws", Integer.toString(snapshot.draws()));
        properties.setProperty("average_score", String.format(Locale.ROOT, "%.6f", snapshot.averageScore()));
        properties.setProperty("last_scenario", snapshot.lastScenario());
        properties.setProperty("last_seed", Long.toString(snapshot.lastSeed()));
        properties.setProperty("last_mission_score", String.format(Locale.ROOT, "%.6f", snapshot.lastMissionScore()));
        properties.setProperty("last_outcome", snapshot.lastOutcome());
        properties.setProperty("threat_level", String.format(Locale.ROOT, "%.6f", snapshot.threatLevel()));
        properties.setProperty("progression_tier", Integer.toString(snapshot.progressionTier()));
        properties.setProperty("next_scenario_hint", snapshot.nextScenarioHint());
        properties.setProperty("next_branch_key", sanitizeBranch(snapshot.nextBranchKey()));
        properties.setProperty("next_rationale_en", snapshot.nextRationaleEn());
        properties.setProperty("next_rationale_zh", snapshot.nextRationaleZh());
        properties.setProperty("enemy_doctrine_key", normalizeDoctrine(snapshot.enemyDoctrineKey()));
        properties.setProperty("enemy_adaptation_level", Integer.toString(clampAdaptation(snapshot.enemyAdaptationLevel())));
        properties.setProperty("network_threat_bias", String.format(Locale.ROOT, "%.6f", clamp01(snapshot.networkThreatBias())));
        properties.setProperty(
                "deception_threat_bias", String.format(Locale.ROOT, "%.6f", clamp01(snapshot.deceptionThreatBias())));
        properties.setProperty("updated_at_utc", snapshot.updatedAtUtc());
        try (var out = Files.newOutputStream(
                statePath, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            properties.store(out, "AirBattle campaign state");
        }
    }

    private static String sanitizeProfile(String raw) {
        String profile = raw == null || raw.isBlank() ? "default" : raw.trim().toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(profile.length());
        for (int i = 0; i < profile.length(); i++) {
            char c = profile.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                out.append(c);
            } else {
                out.append('_');
            }
        }
        String value = out.toString();
        return value.isBlank() ? "default" : value;
    }

    private static String sanitizeBranch(String raw) {
        String value = raw == null || raw.isBlank() ? "start" : raw.trim().toLowerCase(Locale.ROOT);
        if (value.length() > 48) {
            return value.substring(0, 48);
        }
        return value;
    }

    private static String normalizeDoctrine(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_DOCTRINE_KEY;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if ("NETWORK_ATTACK".equals(normalized)
                || "DECEPTION_HEAVY".equals(normalized)
                || "MULTI_VECTOR".equals(normalized)) {
            return normalized;
        }
        return DEFAULT_DOCTRINE_KEY;
    }

    private static String resolveOutcome(double score, double victoryThreshold, double defeatThreshold) {
        if (score >= victoryThreshold) {
            return "VICTORY";
        }
        if (score <= defeatThreshold) {
            return "DEFEAT";
        }
        return "DRAW";
    }

    private static int updateProgressionTier(int prevTier, String outcome) {
        int tier = clampTier(prevTier);
        if ("VICTORY".equals(outcome)) {
            return clampTier(tier + 1);
        }
        if ("DEFEAT".equals(outcome)) {
            return clampTier(tier - 1);
        }
        return tier;
    }

    private static double updateThreatLevel(double prevThreat, String outcome, double score) {
        double threat = clamp01(prevThreat);
        if ("VICTORY".equals(outcome)) {
            threat += 0.10 + 0.06 * clamp01(score);
        } else if ("DEFEAT".equals(outcome)) {
            threat -= 0.10;
        } else {
            threat += 0.02;
        }
        return clamp01(threat);
    }

    private static double rollingAverage(double prevAvg, int prevCount, double currentScore) {
        if (prevCount <= 0) {
            return clamp01(currentScore);
        }
        return clamp01(((prevAvg * prevCount) + currentScore) / (prevCount + 1));
    }

    private static List<CampaignPathEntry> parsePathEntries(List<String> historyLines, int totalMissions) {
        List<CampaignPathEntry> out = new ArrayList<>();
        if (historyLines == null || historyLines.isEmpty()) {
            return out;
        }
        int startMission = Math.max(1, totalMissions - historyLines.size() + 1);
        for (int i = 0; i < historyLines.size(); i++) {
            CampaignPathEntry entry = parseHistoryLine(historyLines.get(i), startMission + i);
            if (entry != null) {
                out.add(entry);
            }
        }
        return out;
    }

    private static CampaignPathEntry parseHistoryLine(String line, int missionNumber) {
        if (line == null || line.isBlank()) {
            return null;
        }
        String recordedAt = extractJsonString(line, "recorded_at_utc", "unknown");
        String scenario = extractJsonString(line, "scenario", "unknown");
        String outcome = extractJsonString(line, "outcome", "UNKNOWN");
        double score = parseDouble(extractJsonRaw(line, "mission_score"), 0.0);
        long seed = parseLong(extractJsonRaw(line, "seed"), 0L);
        String nextScenario = extractJsonString(line, "next_scenario", "unknown");
        String branch = sanitizeBranch(extractJsonString(line, "next_branch", "unknown"));
        String doctrine = normalizeDoctrine(extractJsonString(line, "enemy_doctrine", DEFAULT_DOCTRINE_KEY));
        int adaptation = clampAdaptation(parseInt(extractJsonRaw(line, "enemy_adaptation_level"), 0));
        double threat = clamp01(parseDouble(extractJsonRaw(line, "threat_level"), 0.0));
        return new CampaignPathEntry(
                missionNumber,
                recordedAt,
                scenario,
                outcome,
                score,
                seed,
                nextScenario,
                branch,
                doctrine,
                adaptation,
                threat);
    }

    private static String extractJsonRaw(String line, String key) {
        String token = "\"" + key + "\":";
        int start = line.indexOf(token);
        if (start < 0) {
            return "";
        }
        int valueStart = start + token.length();
        int end = valueStart;
        boolean inQuotes = false;
        boolean escaped = false;
        for (int i = valueStart; i < line.length(); i++) {
            char c = line.charAt(i);
            if (!inQuotes && (c == ',' || c == '}')) {
                end = i;
                break;
            }
            if (c == '"' && !escaped) {
                inQuotes = !inQuotes;
            }
            escaped = c == '\\' && !escaped;
            if (i == line.length() - 1) {
                end = i + 1;
            }
        }
        if (end <= valueStart) {
            return "";
        }
        return line.substring(valueStart, end).trim();
    }

    private static String extractJsonString(String line, String key, String fallback) {
        String raw = extractJsonRaw(line, key);
        if (raw.isBlank()) {
            return fallback;
        }
        if (raw.length() >= 2 && raw.charAt(0) == '"' && raw.charAt(raw.length() - 1) == '"') {
            return unescapeJson(raw.substring(1, raw.length() - 1));
        }
        return raw;
    }

    private static String unescapeJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        boolean escaped = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (!escaped && c == '\\') {
                escaped = true;
                continue;
            }
            if (escaped) {
                switch (c) {
                    case 'n':
                        out.append('\n');
                        break;
                    case 'r':
                        out.append('\r');
                        break;
                    case 't':
                        out.append('\t');
                        break;
                    case '"':
                        out.append('"');
                        break;
                    case '\\':
                        out.append('\\');
                        break;
                    default:
                        out.append(c);
                        break;
                }
                escaped = false;
            } else {
                out.append(c);
            }
        }
        if (escaped) {
            out.append('\\');
        }
        return out.toString();
    }

    private static String escapeMermaid(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("\"", "\\\"").replace("\n", " ");
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static long parseLong(String raw, long fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static double parseDouble(String raw, double fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static int clampTier(int tier) {
        if (tier < 0) {
            return 0;
        }
        if (tier > MAX_PROGRESSION_TIER) {
            return MAX_PROGRESSION_TIER;
        }
        return tier;
    }

    private static int clampDoctrineTierSlot(int tierSlot) {
        if (tierSlot < 0) {
            return 0;
        }
        if (tierSlot > 4) {
            return 4;
        }
        return tierSlot;
    }

    private static int clampAdaptation(int level) {
        if (level < 0) {
            return 0;
        }
        if (level > MAX_ADAPTATION_LEVEL) {
            return MAX_ADAPTATION_LEVEL;
        }
        return level;
    }

    private static double clamp01(double value) {
        if (value < 0.0) {
            return 0.0;
        }
        if (value > 1.0) {
            return 1.0;
        }
        return value;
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
