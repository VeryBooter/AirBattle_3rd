/*
 * EN: Typed helper for appending structured simulation events into the event log.
 * 中文：结构化仿真事件写入助手，统一事件日志追加方式。
 */
package airbattle.model;

final class EventLogs {
    private EventLogs() {}

    static void add(SimulationState state, EventType eventType, String actor, String related, String... kvPairs) {
        EventLogRecord record = new EventLogRecord();
        record.timestampS = state.simulationTimeS;
        record.eventType = eventType;
        record.actorEntityId = actor;
        record.relatedTrackId = related;
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            record.details.put(kvPairs[i], kvPairs[i + 1]);
        }
        state.eventLog.add(record);
    }
}
