/*
 * EN: Versioned user-data storage with migration and run-history persistence helpers.
 * 中文：带版本迁移能力的用户数据存储工具，负责运行历史持久化。
 */
package airbattle;

import airbattle.model.SimulationRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class UserDataStore {
    public static final int CURRENT_SCHEMA_VERSION = 2;
    private static final String META_FILE = "meta.properties";
    private static final String HISTORY_FILE = "run_history.jsonl";
    private static final String LEGACY_HISTORY_FILE = "history.log";

    private UserDataStore() {}

    public record MigrationResult(
            Path userDataDir, int schemaBefore, int schemaAfter, boolean migrated, String note) {}

    public static MigrationResult initializeOrMigrate(Path userDataDir) throws IOException {
        Path dir = userDataDir.toAbsolutePath().normalize();
        Files.createDirectories(dir);

        Path metaPath = dir.resolve(META_FILE);
        Path historyPath = dir.resolve(HISTORY_FILE);
        Path legacyPath = dir.resolve(LEGACY_HISTORY_FILE);
        int before = readSchemaVersion(metaPath);
        boolean migrated = false;
        String note = "ok";

        if (before <= 0) {
            if (Files.isRegularFile(legacyPath)) {
                migrateLegacyHistoryFile(legacyPath, historyPath);
                before = 1;
                migrated = true;
                note = "migrated_legacy_history_log";
            } else {
                if (!Files.isRegularFile(historyPath)) {
                    Files.writeString(historyPath, "", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                }
                before = CURRENT_SCHEMA_VERSION;
                note = "initialized";
            }
        } else if (before < CURRENT_SCHEMA_VERSION) {
            if (before == 1 && Files.isRegularFile(legacyPath)) {
                migrateLegacyHistoryFile(legacyPath, historyPath);
            } else if (!Files.isRegularFile(historyPath)) {
                Files.writeString(historyPath, "", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            }
            migrated = true;
            note = "schema_upgrade";
        } else if (!Files.isRegularFile(historyPath)) {
            Files.writeString(historyPath, "", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        }

        int after = Math.max(CURRENT_SCHEMA_VERSION, before);
        writeMeta(metaPath, after);
        return new MigrationResult(dir, before, after, migrated, note);
    }

    public static void appendRunReport(Path userDataDir, SimulationRunner.RunReport report) throws IOException {
        MigrationResult migration = initializeOrMigrate(userDataDir);
        Path historyPath = migration.userDataDir().resolve(HISTORY_FILE);
        String line = toHistoryJsonLine(report);
        Files.writeString(historyPath, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    public static List<String> tailHistory(Path userDataDir, int maxLines) throws IOException {
        MigrationResult migration = initializeOrMigrate(userDataDir);
        Path historyPath = migration.userDataDir().resolve(HISTORY_FILE);
        List<String> all = Files.isRegularFile(historyPath) ? Files.readAllLines(historyPath) : List.of();
        int keep = Math.max(0, maxLines);
        if (all.size() <= keep) {
            return all;
        }
        return new ArrayList<>(all.subList(all.size() - keep, all.size()));
    }

    private static int readSchemaVersion(Path metaPath) throws IOException {
        if (!Files.isRegularFile(metaPath)) {
            return 0;
        }
        Properties properties = new Properties();
        try (var in = Files.newInputStream(metaPath)) {
            properties.load(in);
        }
        String raw = properties.getProperty("schema_version", "").trim();
        if (raw.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static void writeMeta(Path metaPath, int schemaVersion) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("schema_version", Integer.toString(schemaVersion));
        properties.setProperty("updated_at_utc", Instant.now().toString());
        try (var out = Files.newOutputStream(
                metaPath, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            properties.store(out, "AirBattle user-data metadata");
        }
    }

    private static void migrateLegacyHistoryFile(Path legacyPath, Path historyPath) throws IOException {
        List<String> lines = Files.readAllLines(legacyPath);
        if (!Files.isRegularFile(historyPath)) {
            Files.writeString(historyPath, "", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        }
        for (String line : lines) {
            String trimmed = line == null ? "" : line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String migratedLine = String.format(
                    Locale.ROOT,
                    "{\"schema\":1,\"migrated_at_utc\":\"%s\",\"legacy_line\":\"%s\"}",
                    escapeJson(Instant.now().toString()),
                    escapeJson(trimmed));
            Files.writeString(historyPath, migratedLine + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        Path migratedPath = legacyPath.resolveSibling(LEGACY_HISTORY_FILE + ".migrated");
        Files.move(legacyPath, migratedPath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static String toHistoryJsonLine(SimulationRunner.RunReport report) {
        return String.format(
                Locale.ROOT,
                "{\"schema\":%d,\"recorded_at_utc\":\"%s\",\"scenario\":\"%s\",\"seed\":%d,"
                        + "\"simulated_time_s\":%.3f,\"mission_score\":%.3f,"
                        + "\"victory_threshold\":%.3f,\"defeat_threshold\":%.3f,"
                        + "\"friendly_alive\":%d,\"enemy_alive\":%d,"
                        + "\"friendly_lost\":%d,\"enemy_killed\":%d,"
                        + "\"missiles_launched\":%d,\"missiles_hit\":%d,\"missiles_miss\":%d,"
                        + "\"total_events\":%d}",
                CURRENT_SCHEMA_VERSION,
                escapeJson(Instant.now().toString()),
                escapeJson(report.scenario()),
                report.seed(),
                report.simulatedTimeS(),
                report.missionScore(),
                report.victoryThreshold(),
                report.defeatThreshold(),
                report.friendlyAlive(),
                report.enemyAlive(),
                report.friendlyLost(),
                report.enemyKilled(),
                report.missilesLaunched(),
                report.missilesHit(),
                report.missilesMiss(),
                report.totalEvents());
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
