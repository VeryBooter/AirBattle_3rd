/*
 * EN: Shared event-log text formatting helpers for batch reports and live snapshots.
 * 中文：批处理报告与实时快照共用的事件日志文本格式化工具。
 */
package airbattle.model;

import java.util.ArrayList;
import java.util.List;

final class EventLogFormatter {
    private EventLogFormatter() {}

    static String format(EventLogRecord event) {
        return String.format(
                "%6.2fs %-20s actor=%s track=%s details=%s",
                event.timestampS, event.eventType, event.actorEntityId, event.relatedTrackId, event.details);
    }

    static List<String> tail(List<EventLogRecord> eventLog, int maxEvents) {
        List<String> recentEvents = new ArrayList<>();
        int limit = Math.max(0, maxEvents);
        int start = Math.max(0, eventLog.size() - limit);
        for (int i = start; i < eventLog.size(); i++) {
            recentEvents.add(format(eventLog.get(i)));
        }
        return recentEvents;
    }

    static CursorWindow sinceCursor(List<EventLogRecord> eventLog, int cursor, int maxEvents) {
        List<String> recentEvents = new ArrayList<>();
        int safeCursor = Math.max(0, cursor);
        int limit = Math.max(0, maxEvents);
        if (limit > 0) {
            int totalNew = eventLog.size() - safeCursor;
            int start = safeCursor;
            if (totalNew > limit) {
                start = eventLog.size() - limit;
            }
            for (int i = Math.max(0, start); i < eventLog.size(); i++) {
                recentEvents.add(format(eventLog.get(i)));
            }
        }
        return new CursorWindow(recentEvents, eventLog.size());
    }

    record CursorWindow(List<String> events, int nextCursor) {}
}

