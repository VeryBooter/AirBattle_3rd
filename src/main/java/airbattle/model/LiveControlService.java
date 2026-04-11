/*
 * EN: Shared live-session control mutators/query helpers for flight, radar, jammer, and entity selection.
 * 中文：实时会话控制服务，集中处理飞行/雷达/干扰控制以及实体查询辅助逻辑。
 */
package airbattle.model;

import java.util.ArrayList;
import java.util.List;

final class LiveControlService {
    private LiveControlService() {}

    static void setFlightModel(SimulationState state, String entityId, boolean enabled) {
        Entity entity = state.entities.get(entityId);
        if (entity == null) {
            return;
        }
        entity.flightModelEnabled = enabled;
        if (!enabled) {
            entity.turnRateCommandDegPerS = 0.0;
            entity.throttleCommand = 0.5;
            entity.climbRateCommandMps = 0.0;
            entity.lastThrottleActual = 0.5;
            entity.lastNormalLoadG = 1.0;
            entity.lastMachGAuthority = 1.0;
            entity.lastRollRateDegPerS = 0.0;
            entity.lastPitchRateDegPerS = 0.0;
            entity.lastYawRateDegPerS = 0.0;
            entity.lastAileronCommand = 0.0;
            entity.lastElevatorCommand = 0.0;
            entity.lastRudderCommand = 0.0;
            entity.lastAngleOfAttackDeg = 0.0;
            entity.lastSideslipDeg = 0.0;
            entity.attitudeInitialized = false;
        }
    }

    static void setThrottle(SimulationState state, String entityId, double throttle) {
        Entity entity = state.entities.get(entityId);
        if (entity == null) {
            return;
        }
        entity.flightModelEnabled = true;
        entity.throttleCommand = airbattle.Math3D.clamp(throttle);
    }

    static void setTurnRate(SimulationState state, String entityId, double turnRateDegPerS) {
        Entity entity = state.entities.get(entityId);
        if (entity == null) {
            return;
        }
        entity.flightModelEnabled = true;
        entity.turnRateCommandDegPerS = Math.max(-60.0, Math.min(60.0, turnRateDegPerS));
    }

    static void setClimbRate(SimulationState state, String entityId, double climbRateMps) {
        Entity entity = state.entities.get(entityId);
        if (entity == null) {
            return;
        }
        entity.flightModelEnabled = true;
        entity.climbRateCommandMps = Math.max(-100.0, Math.min(100.0, climbRateMps));
    }

    static void setFlightPreset(SimulationState state, String entityId, String presetRaw) {
        Entity entity = state.entities.get(entityId);
        if (entity == null) {
            return;
        }
        applyFlightPreset(entity, presetRaw);
    }

    static void setRadar(SimulationState state, String entityId, boolean on) {
        Entity entity = state.entities.get(entityId);
        if (entity == null || entity.radarSensor == null) {
            return;
        }
        entity.emission.radarEmitting = on;
        if (!on) {
            entity.radarSensor.mode = RadarMode.SEARCH;
        }
    }

    static void setJammer(SimulationState state, String entityId, boolean on) {
        Entity entity = state.entities.get(entityId);
        if (entity == null) {
            return;
        }
        entity.emission.jammerTransmitting = on;
        if (!on) {
            entity.ew.jamMode = JamMode.NONE;
        } else if (entity.ew.jamMode == JamMode.NONE) {
            entity.ew.jamMode = JamMode.ESCORT;
        }
    }

    static List<String> listEntitiesForSide(SimulationState state, String sideId) {
        List<String> ids = new ArrayList<>();
        for (Entity entity : state.entities.values()) {
            if (entity.sideId.equals(sideId)) {
                ids.add(entity.entityId);
            }
        }
        ids.sort(String::compareTo);
        return ids;
    }

    static boolean isAlive(SimulationState state, String entityId) {
        Entity entity = state.entities.get(entityId);
        return entity != null && entity.alive;
    }

    private static void applyFlightPreset(Entity entity, String presetRaw) {
        String preset = presetRaw == null ? "" : presetRaw.trim().toLowerCase();
        entity.flightModelEnabled = true;
        switch (preset) {
            case "cruise" -> {
                entity.throttleCommand = 0.62;
                entity.turnRateCommandDegPerS = 0.0;
                entity.climbRateCommandMps = 0.0;
            }
            case "intercept" -> {
                entity.throttleCommand = 0.88;
                entity.turnRateCommandDegPerS = 5.0;
                entity.climbRateCommandMps = 8.0;
            }
            case "energy" -> {
                entity.throttleCommand = 1.0;
                entity.turnRateCommandDegPerS = 0.0;
                entity.climbRateCommandMps = 15.0;
            }
            case "defensive" -> {
                entity.throttleCommand = 0.84;
                entity.turnRateCommandDegPerS = 18.0;
                entity.climbRateCommandMps = 6.0;
            }
            default -> {
                entity.throttleCommand = 0.75;
                entity.turnRateCommandDegPerS = 0.0;
                entity.climbRateCommandMps = 0.0;
            }
        }
    }
}
