/*
 * EN: Compact event timeline renderer with category filters for terminal diagnostics.
 * 中文：带类别过滤的紧凑事件时间线渲染器，用于终端诊断。
 */
package airbattle.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

final class EventTimelineView {
    private EventTimelineView() {}

    static String render(List<EventLogRecord> eventLog, int maxLines, String categoryRaw) {
        String category = normalizeCategory(categoryRaw);
        List<EventLogRecord> filtered = new ArrayList<>();
        for (EventLogRecord record : eventLog) {
            if (matchesCategory(record.eventType, category)) {
                filtered.add(record);
            }
        }
        if (filtered.isEmpty()) {
            return "timeline: no matching events.";
        }

        int keep = Math.max(1, maxLines);
        int start = Math.max(0, filtered.size() - keep);
        List<EventLogRecord> window = filtered.subList(start, filtered.size());

        Map<String, Integer> byType = new TreeMap<>();
        Map<Integer, Integer> bySecond = new TreeMap<>();
        for (EventLogRecord record : window) {
            byType.merge(record.eventType.name(), 1, Integer::sum);
            bySecond.merge((int) Math.floor(record.timestampS), 1, Integer::sum);
        }

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                "timeline category=%s events=%d (showing %d)%n",
                category, filtered.size(), window.size()));

        sb.append("timeline by_type:");
        for (Map.Entry<String, Integer> entry : byType.entrySet()) {
            sb.append(" ").append(entry.getKey()).append("=").append(entry.getValue());
        }
        sb.append('\n');

        int maxBucket = 1;
        for (int count : bySecond.values()) {
            maxBucket = Math.max(maxBucket, count);
        }
        sb.append("timeline by_second:\n");
        for (Map.Entry<Integer, Integer> entry : bySecond.entrySet()) {
            int barLen = (int) Math.round(22.0 * entry.getValue() / maxBucket);
            if (barLen < 1) {
                barLen = 1;
            }
            sb.append(String.format("  %4ds | %-22s | %d%n", entry.getKey(), bar(barLen), entry.getValue()));
        }

        sb.append("timeline latest:\n");
        int head = Math.max(0, window.size() - 8);
        for (int i = head; i < window.size(); i++) {
            EventLogRecord record = window.get(i);
            sb.append(String.format(
                    "  %6.2fs %-22s actor=%s details=%s%n",
                    record.timestampS, record.eventType, record.actorEntityId, record.details));
        }
        return sb.toString();
    }

    private static boolean matchesCategory(EventType eventType, String category) {
        if ("all".equals(category)) {
            return true;
        }
        String name = eventType.name();
        return switch (category) {
            case "ew" -> name.startsWith("EW_");
            case "network" -> name.startsWith("DATALINK_") || name.startsWith("REMOTE_") || name.startsWith("EW_REMOTE_");
            case "track" -> name.startsWith("TRACK_") || eventType == EventType.EW_TRACK_CONFUSION;
            case "weapon" -> name.startsWith("MISSILE_") || eventType == EventType.ENTITY_KILLED;
            default -> name.contains(category.toUpperCase(Locale.ROOT));
        };
    }

    private static String normalizeCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            return "all";
        }
        String c = raw.trim().toLowerCase(Locale.ROOT);
        if ("all".equals(c) || "ew".equals(c) || "network".equals(c) || "track".equals(c) || "weapon".equals(c)) {
            return c;
        }
        return "all";
    }

    private static String bar(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append('#');
        }
        return sb.toString();
    }
}
