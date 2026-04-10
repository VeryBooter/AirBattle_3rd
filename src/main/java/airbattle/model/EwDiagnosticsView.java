/*
 * EN: Human-readable EW diagnostics and recommendation view for terminal operators.
 * 中文：面向终端操作员的人类可读电子战诊断与建议视图。
 */
package airbattle.model;

import static airbattle.Math3D.clamp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

final class EwDiagnosticsView {
    private EwDiagnosticsView() {}

    static String render(SimulationState state, String sideId, int maxEvents) {
        String side = sideId == null ? "" : sideId.trim();
        if (side.isEmpty()) {
            return "ew_diag: side is required.";
        }
        List<Entity> sideEntities = new ArrayList<>();
        for (Entity entity : state.entities.values()) {
            if (!entity.alive) {
                continue;
            }
            if (entity.sideId.equalsIgnoreCase(side)) {
                sideEntities.add(entity);
            }
        }
        if (sideEntities.isEmpty()) {
            return "ew_diag: no alive entities for side=" + side + ".";
        }

        LocalSuperioritySnapshot latest = latestSuperiority(state, sideEntities.get(0).sideId);
        double avgTrust = avg(sideEntities, entity -> entity.network == null ? 1.0 : entity.network.trustIntegrity);
        double avgProbe = avg(sideEntities, entity -> entity.network == null ? 0.0 : entity.network.probeSuspicion);
        double avgExposure = avg(sideEntities, entity -> entity.emission.exposureScore);
        double avgSync = avg(sideEntities, entity -> entity.ew.coopSyncScore);
        double avgEccm = avg(sideEntities, entity -> entity.ew.eccmEffectiveness);
        double info = latest == null ? 0.5 : latest.localInfoAdvantage;
        double spectrum = latest == null ? 0.5 : latest.localSpectrumAdvantage;
        double readiness = latest == null ? 0.5 : latest.engagementReadiness;

        Map<String, Integer> roleMix = new TreeMap<>();
        for (Entity entity : sideEntities) {
            roleMix.merge(entity.ew.coopRoleCurrent.name(), 1, Integer::sum);
        }

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                Locale.ROOT,
                "ew_diag side=%s time=%.1fs%n",
                sideEntities.get(0).sideId,
                state.simulationTimeS));
        sb.append(String.format(
                Locale.ROOT,
                "overview trust=%.3f probe=%.3f exposure=%.3f eccm=%.3f coop_sync=%.3f info=%.3f spectrum=%.3f readiness=%.3f%n",
                avgTrust,
                avgProbe,
                avgExposure,
                avgEccm,
                avgSync,
                info,
                spectrum,
                readiness));

        sb.append("role_mix:");
        for (Map.Entry<String, Integer> entry : roleMix.entrySet()) {
            sb.append(" ").append(entry.getKey()).append("=").append(entry.getValue());
        }
        sb.append('\n');

        sb.append("package_state:\n");
        for (Entity entity : sideEntities) {
            sb.append(String.format(
                    Locale.ROOT,
                    "  %s role=%s sync=%.2f profile=%s eccm=%s stage=%s trust=%.2f probe=%.2f jammer=%s radar=%s%n",
                    entity.entityId,
                    entity.ew.coopRoleCurrent.name(),
                    entity.ew.coopSyncScore,
                    entity.doctrine.ewProfileCurrent,
                    entity.ew.eccmCurrent.name(),
                    entity.network == null ? "CLEAR" : entity.network.intrusionStage,
                    entity.network == null ? 1.0 : entity.network.trustIntegrity,
                    entity.network == null ? 0.0 : entity.network.probeSuspicion,
                    entity.emission.jammerTransmitting ? entity.ew.jamMode.name() : "OFF",
                    entity.emission.radarEmitting ? "ON" : "OFF"));
        }

        List<String> recs = recommendations(sideEntities, avgTrust, avgProbe, avgExposure, info, spectrum, avgSync);
        sb.append("recommendations:\n");
        int idx = 1;
        for (String rec : recs) {
            sb.append("  ").append(idx).append(". ").append(rec).append('\n');
            idx += 1;
        }

        List<EventLogRecord> ewEvents = new ArrayList<>();
        for (EventLogRecord event : state.eventLog) {
            if (!event.eventType.name().startsWith("EW_")) {
                continue;
            }
            Entity actor = state.entities.get(event.actorEntityId);
            if (actor != null && actor.sideId.equalsIgnoreCase(sideEntities.get(0).sideId)) {
                ewEvents.add(event);
                continue;
            }
            String receiver = event.details.get("receiver");
            if (receiver != null) {
                Entity rx = state.entities.get(receiver);
                if (rx != null && rx.sideId.equalsIgnoreCase(sideEntities.get(0).sideId)) {
                    ewEvents.add(event);
                }
            }
        }
        int keep = Math.max(1, maxEvents);
        int start = Math.max(0, ewEvents.size() - keep);
        sb.append("recent_ew_events:\n");
        for (int i = start; i < ewEvents.size(); i++) {
            EventLogRecord event = ewEvents.get(i);
            sb.append(String.format(
                    Locale.ROOT,
                    "  %6.2fs %-22s actor=%s details=%s%n",
                    event.timestampS,
                    event.eventType.name(),
                    event.actorEntityId,
                    event.details));
        }
        if (ewEvents.isEmpty()) {
            sb.append("  none\n");
        }
        return sb.toString();
    }

    private static List<String> recommendations(
            List<Entity> sideEntities,
            double avgTrust,
            double avgProbe,
            double avgExposure,
            double info,
            double spectrum,
            double avgSync) {
        List<String> recs = new ArrayList<>();
        boolean hasScout = hasRole(sideEntities, EwCoopRole.ESM_SCOUT);
        boolean hasJammer = hasRole(sideEntities, EwCoopRole.JAMMER_ESCORT);
        boolean hasDeception = hasRole(sideEntities, EwCoopRole.DECEPTION_NODE);
        boolean hasNetAttack = hasRole(sideEntities, EwCoopRole.NET_ATTACK);
        boolean hasShooter = hasRole(sideEntities, EwCoopRole.SHOOTER);

        if (avgTrust < 0.68 || avgProbe > 0.24) {
            recs.add("Network under pressure: prioritize `eccm ... network_harden` and reduce remote-cue trust window.");
        }
        if (avgExposure > 0.72) {
            recs.add("Exposure is high: reduce radar/jammer duty-cycle and shift one platform to `esm_scout` role.");
        }
        if (spectrum < 0.48) {
            if (!hasJammer) {
                recs.add("Spectrum disadvantage: assign at least one `jammer_escort` role for support jamming.");
            } else {
                recs.add("Keep jammer package coordinated: hold escort jammer on and protect shooter support chain.");
            }
        }
        if (info < 0.50) {
            if (!hasScout) {
                recs.add("Information disadvantage: assign one `esm_scout` and keep radar emission selective.");
            } else {
                recs.add("Use scout cueing to rebuild track quality before committing additional shots.");
            }
        }
        if (!hasShooter) {
            recs.add("No dedicated shooter role detected: keep one missile-capable platform in `shooter` role.");
        }
        if (avgSync < 0.40) {
            recs.add("Coop sync is low: tighten formation spacing and align roles (scout/jammer/net-attack/shooter).");
        }
        if (!hasDeception && !hasNetAttack) {
            recs.add("Consider adding `deception_node` or `net_attack` role to contest enemy picture quality.");
        }
        if (recs.isEmpty()) {
            recs.add("EW package is stable: continue current role split and monitor trust/probe every 10s.");
        }
        return recs;
    }

    private static boolean hasRole(List<Entity> entities, EwCoopRole role) {
        for (Entity entity : entities) {
            if (entity.ew.coopRoleCurrent == role) {
                return true;
            }
        }
        return false;
    }

    private interface MetricFn {
        double value(Entity entity);
    }

    private static double avg(List<Entity> entities, MetricFn fn) {
        if (entities.isEmpty()) {
            return 0.0;
        }
        double sum = 0.0;
        for (Entity entity : entities) {
            sum += fn.value(entity);
        }
        return clamp(sum / entities.size());
    }

    private static LocalSuperioritySnapshot latestSuperiority(SimulationState state, String sideId) {
        for (int i = state.superiority.size() - 1; i >= 0; i--) {
            LocalSuperioritySnapshot snapshot = state.superiority.get(i);
            if (snapshot.sideId.equals(sideId)) {
                return snapshot;
            }
        }
        return null;
    }
}

