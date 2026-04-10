/*
 * EN: Advanced EW contest logic for deception false targets, track confusion, and network trust attacks.
 * 中文：高级电磁对抗逻辑，包含假目标注入、航迹混淆与网络信任攻击。
 */
package airbattle.model;

import static airbattle.Math3D.clamp;
import static airbattle.Math3D.distance;

import airbattle.Config;
import airbattle.Math3D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class EwOps {
    private EwOps() {}

    private static final String STAGE_CLEAR = "CLEAR";
    private static final String STAGE_PROBED = "PROBED";
    private static final String STAGE_CONTESTED = "CONTESTED";
    private static final String STAGE_COMPROMISED = "COMPROMISED";

    static void applyRadarDeceptionAndConfusion(
            SimulationState state, Map<String, List<Measurement>> radarMap, Config config, Random rng) {
        injectFalseTargets(state, radarMap, config, rng);
        applyTrackConfusion(state, radarMap, config, rng);
    }

    static void updateNetworkIntrusionAndProbing(SimulationState state, Config config, Random rng) {
        double dt = config.dt();
        for (Entity entity : state.entities.values()) {
            if (!entity.alive || entity.network == null) {
                continue;
            }
            entity.network.trustIntegrity = clamp(
                    entity.network.trustIntegrity
                            + dt * config.ew.networkTrustRecoveryRate() * (1.0 - entity.network.trustIntegrity),
                    config.ew.intrusionMinTrustFloor(),
                    1.0);
            entity.network.probeSuspicion = clamp(entity.network.probeSuspicion - dt * 0.02);
            entity.network.intrusionPressure = clamp(entity.network.intrusionPressure - dt * 0.24);
            if (entity.network.intrusionPressure < 0.04) {
                entity.network.dominantIntruderEntityId = "";
            }
            if (!entity.network.senderTrustByEntity.isEmpty()) {
                List<String> remove = new ArrayList<>();
                for (Map.Entry<String, Double> trustEntry : entity.network.senderTrustByEntity.entrySet()) {
                    String senderId = trustEntry.getKey();
                    double trust = clamp(trustEntry.getValue());
                    double targetTrust = clamp(0.78 + 0.22 * entity.network.trustIntegrity);
                    trust = clamp(trust + dt * 0.11 * (targetTrust - trust));
                    double suspicion = clamp(entity.network.senderSuspicionByEntity.getOrDefault(senderId, 0.0));
                    suspicion = clamp(suspicion - dt * 0.06);
                    entity.network.senderTrustByEntity.put(senderId, trust);
                    entity.network.senderSuspicionByEntity.put(senderId, suspicion);
                    if (trust > 0.985 && suspicion < 0.01 && entity.network.intrusionPressure < 0.08) {
                        remove.add(senderId);
                    }
                }
                for (String senderId : remove) {
                    entity.network.senderTrustByEntity.remove(senderId);
                    entity.network.senderSuspicionByEntity.remove(senderId);
                }
            }
            updateIntrusionStage(entity, state, "SYSTEM");
        }

        for (Entity attacker : state.entities.values()) {
            if (!attacker.alive) {
                continue;
            }
            if (attacker.ew.intrusionCapabilityScore <= 0.01 && attacker.ew.probingCapabilityScore <= 0.01) {
                continue;
            }
            if (!attacker.emission.datalinkTransmitting && !attacker.emission.jammerTransmitting) {
                continue;
            }
            double carrier = 0.20;
            if (attacker.emission.datalinkTransmitting) {
                carrier += 0.42;
            }
            if (attacker.emission.jammerTransmitting) {
                carrier += 0.35 * jamModePressureFactor(attacker.ew.jamMode, state.simulationTimeS, attacker.entityId.hashCode());
            }

            for (Entity receiver : state.entities.values()) {
                if (!receiver.alive || receiver.network == null) {
                    continue;
                }
                if (receiver.sideId.equals(attacker.sideId)) {
                    continue;
                }
                double distM = distance(attacker.transform.positionM, receiver.transform.positionM);
                if (distM > config.ew.intrusionRangeM()) {
                    continue;
                }
                double rangeFactor = Math.max(0.0, 1.0 - distM / config.ew.intrusionRangeM());
                if (rangeFactor <= 0.0) {
                    continue;
                }
                double carrierEff = clamp(carrier * (1.0 + cooperativeIntrusionBoost(state, attacker, receiver)), 0.0, 1.35);

                double defense = 0.50 * receiver.ew.epHardeningScore
                        + 0.30 * receiver.ew.antiDeceptionScore
                        + 0.20 * receiver.network.trustIntegrity;
                defense += switch (receiver.ew.eccmCurrent) {
                    case NETWORK_HARDEN -> 0.24;
                    case AGILE_FILTER -> 0.13;
                    case BURN_THROUGH -> 0.06;
                    default -> 0.0;
                };
                defense = clamp(defense);
                double modeAssist = 0.70 + 0.30 * jamModeDeceptionMultiplier(attacker.ew.jamMode);
                double probeGain = attacker.ew.probingCapabilityScore
                        * carrierEff
                        * modeAssist
                        * rangeFactor
                        * (1.10 - 0.75 * defense);
                if (probeGain > 0.0) {
                    double oldProbe = receiver.network.probeSuspicion;
                    receiver.network.probeSuspicion = clamp(
                            receiver.network.probeSuspicion
                                    + dt * config.ew.probingSuspicionGainRate() * probeGain);
                    if (receiver.network.probeSuspicion > oldProbe + 0.001
                            && receiver.network.probeSuspicion > 0.05
                            && state.simulationTimeS - receiver.network.lastProbeEventTimeS > 5.0
                            && rng.nextDouble() < clamp(0.28 + 0.9 * probeGain)) {
                        EventLogs.add(
                                state,
                                EventType.EW_PROBING,
                                attacker.entityId,
                                receiver.entityId,
                                "receiver",
                                receiver.entityId,
                                "probe",
                                String.format("%.3f", receiver.network.probeSuspicion),
                                "stage",
                                intrusionStage(receiver));
                        receiver.network.lastProbeEventTimeS = state.simulationTimeS;
                    }
                }

                double stageAssist = switch (receiver.network.intrusionStage) {
                    case STAGE_PROBED -> 1.12;
                    case STAGE_CONTESTED -> 1.24;
                    case STAGE_COMPROMISED -> 1.35;
                    default -> 1.0;
                };
                double intrusionStrength = attacker.ew.intrusionCapabilityScore
                        * carrierEff
                        * modeAssist
                        * rangeFactor
                        * (0.35 + 0.65 * receiver.network.probeSuspicion)
                        * stageAssist
                        * (1.0 - 0.72 * defense);
                if (intrusionStrength <= 0.02) {
                    continue;
                }
                if (rng.nextDouble() > clamp(0.16 + 0.95 * intrusionStrength)) {
                    continue;
                }

                double oldTrust = receiver.network.trustIntegrity;
                double trustDrop = dt * config.ew.intrusionTrustDecayRate() * intrusionStrength;
                receiver.network.trustIntegrity = clamp(
                        Math.max(config.ew.intrusionMinTrustFloor(), oldTrust - trustDrop),
                        config.ew.intrusionMinTrustFloor(),
                        1.0);
                receiver.network.intrusionPressure = clamp(
                        0.72 * receiver.network.intrusionPressure + 0.42 * intrusionStrength);
                receiver.network.dominantIntruderEntityId = attacker.entityId;
                updateIntrusionStage(receiver, state, attacker.entityId);

                if (receiver.network.trustIntegrity < oldTrust - 1e-4
                        && state.simulationTimeS - receiver.network.lastIntrusionEventTimeS > 2.0) {
                    EventLogs.add(
                            state,
                            EventType.EW_NETWORK_INTRUSION,
                            attacker.entityId,
                            receiver.entityId,
                            "receiver",
                            receiver.entityId,
                            "trust",
                            String.format("%.3f", receiver.network.trustIntegrity),
                            "probe",
                            String.format("%.3f", receiver.network.probeSuspicion),
                            "pressure",
                            String.format("%.3f", receiver.network.intrusionPressure),
                            "stage",
                            intrusionStage(receiver));
                    receiver.network.lastIntrusionEventTimeS = state.simulationTimeS;
                }
            }
        }
    }

    static double remoteTrustScale(Entity receiver) {
        if (receiver == null || receiver.network == null) {
            return 1.0;
        }
        double stageScale = switch (receiver.network.intrusionStage) {
            case STAGE_PROBED -> 0.90;
            case STAGE_CONTESTED -> 0.72;
            case STAGE_COMPROMISED -> 0.52;
            default -> 1.0;
        };
        double suspicionPenalty = 0.38 * receiver.network.probeSuspicion + 0.46 * receiver.network.intrusionPressure;
        double eccmBoost = 1.0 + 0.35 * eccmTrustBoost(receiver);
        return clamp(receiver.network.trustIntegrity * (1.0 - suspicionPenalty) * stageScale * eccmBoost, 0.03, 1.0);
    }

    static double intrusionDropPenalty(Entity receiver) {
        if (receiver == null || receiver.network == null) {
            return 0.0;
        }
        double stagePenalty = switch (receiver.network.intrusionStage) {
            case STAGE_PROBED -> 0.03;
            case STAGE_CONTESTED -> 0.09;
            case STAGE_COMPROMISED -> 0.17;
            default -> 0.0;
        };
        return clamp((stagePenalty + 0.08 * receiver.network.intrusionPressure) * (1.0 - 0.45 * eccmTrustBoost(receiver)));
    }

    static int intrusionExtraLatencyMs(Entity receiver, Random rng) {
        if (receiver == null || receiver.network == null) {
            return 0;
        }
        int max = switch (receiver.network.intrusionStage) {
            case STAGE_PROBED -> 25;
            case STAGE_CONTESTED -> 90;
            case STAGE_COMPROMISED -> 180;
            default -> 0;
        };
        if (max <= 0) {
            return 0;
        }
        double scale = 0.5 + 0.5 * receiver.network.intrusionPressure;
        return (int) Math.round(rng.nextDouble() * max * scale);
    }

    static boolean shouldApplyRemoteSpoof(Entity receiver, Config config, Random rng) {
        if (receiver == null || receiver.network == null) {
            return false;
        }
        double stageBias = switch (receiver.network.intrusionStage) {
            case STAGE_PROBED -> 0.55;
            case STAGE_CONTESTED -> 0.95;
            case STAGE_COMPROMISED -> 1.25;
            default -> 0.20;
        };
        double compromise = (1.0 - remoteTrustScale(receiver)) * (0.45 + 0.55 * receiver.network.intrusionPressure);
        double p = clamp(config.ew.remoteSpoofProbability() * compromise * stageBias * (1.0 - 0.72 * eccmSpoofResistance(receiver)));
        return p > 0.0 && rng.nextDouble() < p;
    }

    static String remoteSpoofTargetId(Entity receiver, NetworkTrackMessage msg, SimulationState state) {
        int bucket = Math.max(0, (int) Math.floor(state.simulationTimeS / 6.0));
        String stage = intrusionStage(receiver);
        String stageTag = stage.isEmpty() ? "C" : String.valueOf(stage.charAt(0));
        return "INTRUDE-" + receiver.sideId + "-" + msg.senderEntityId + "-" + stageTag + "B" + bucket;
    }

    static double remoteSpoofPositionSigmaM(Entity receiver, double remoteTrust) {
        if (receiver == null || receiver.network == null) {
            return 1800.0;
        }
        return 1100.0
                + 3200.0 * (1.0 - clamp(remoteTrust))
                + 1400.0 * receiver.network.intrusionPressure;
    }

    static double remoteSpoofVelocitySigmaMps(Entity receiver, double remoteTrust) {
        if (receiver == null || receiver.network == null) {
            return 120.0;
        }
        return 55.0
                + 180.0 * (1.0 - clamp(remoteTrust))
                + 70.0 * receiver.network.intrusionPressure;
    }

    static String intrusionStage(Entity receiver) {
        if (receiver == null || receiver.network == null) {
            return STAGE_CLEAR;
        }
        return receiver.network.intrusionStage;
    }

    static EccmMode parseEccmMode(String raw, EccmMode fallback) {
        if (raw == null) {
            return fallback;
        }
        String normalized = raw.trim().toUpperCase().replace('-', '_');
        try {
            return EccmMode.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    static EwCoopRole parseCoopRole(String raw, EwCoopRole fallback) {
        if (raw == null) {
            return fallback;
        }
        String normalized = raw.trim().toUpperCase().replace('-', '_');
        try {
            return EwCoopRole.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    static double cooperativeJammingBoost(SimulationState state, Entity jammer, Entity detector, Entity target) {
        if (state == null || jammer == null || detector == null || target == null || !jammer.alive) {
            return 0.0;
        }
        if (!jammer.emission.jammerTransmitting || jammer.ew.jamMode == JamMode.NONE) {
            return 0.0;
        }
        double boost = 0.0;
        for (Entity ally : state.entities.values()) {
            if (!ally.alive || ally.entityId.equals(jammer.entityId) || !ally.sideId.equals(jammer.sideId)) {
                continue;
            }
            double dToJammer = distance(ally.transform.positionM, jammer.transform.positionM);
            if (dToJammer > 110_000.0) {
                continue;
            }
            double dToTarget = distance(ally.transform.positionM, target.transform.positionM);
            double geo = clamp(1.0 - Math.abs(dToTarget - dToJammer) / Math.max(1.0, dToTarget + dToJammer));
            double link = clamp(1.0 - dToJammer / 110_000.0);
            double roleWeight = switch (ally.ew.coopRoleCurrent) {
                case ESM_SCOUT -> 0.22;
                case DECEPTION_NODE -> 0.18;
                case NET_ATTACK -> 0.14;
                case SHOOTER -> 0.10;
                default -> 0.0;
            };
            if (roleWeight <= 0.0) {
                continue;
            }
            boost += roleWeight * (0.45 + 0.55 * geo) * link * (0.6 + 0.4 * ally.ew.coopSyncScore);
        }
        return clamp(boost, 0.0, 0.55);
    }

    static double cooperativeIntrusionBoost(SimulationState state, Entity attacker, Entity receiver) {
        if (state == null || attacker == null || receiver == null || !attacker.alive) {
            return 0.0;
        }
        double boost = switch (attacker.ew.coopRoleCurrent) {
            case NET_ATTACK -> 0.12;
            case DECEPTION_NODE -> 0.08;
            default -> 0.0;
        };
        for (Entity ally : state.entities.values()) {
            if (!ally.alive || ally.entityId.equals(attacker.entityId) || !ally.sideId.equals(attacker.sideId)) {
                continue;
            }
            double d = distance(ally.transform.positionM, attacker.transform.positionM);
            if (d > 150_000.0) {
                continue;
            }
            double link = clamp(1.0 - d / 150_000.0);
            switch (ally.ew.coopRoleCurrent) {
                case DECEPTION_NODE -> boost += 0.08 * link * (0.6 + 0.4 * ally.ew.coopSyncScore);
                case JAMMER_ESCORT -> boost += 0.06 * link * (ally.emission.jammerTransmitting ? 1.0 : 0.7);
                case NET_ATTACK -> boost += 0.07 * link * (0.65 + 0.35 * ally.ew.coopSyncScore);
                case ESM_SCOUT -> {
                    double dToRx = distance(ally.transform.positionM, receiver.transform.positionM);
                    boost += 0.04 * clamp(1.0 - dToRx / 220_000.0) * (0.65 + 0.35 * ally.ew.coopSyncScore);
                }
                default -> {
                }
            }
        }
        return clamp(boost, 0.0, 0.45);
    }

    static double eccmJammingMitigation(Entity detector, double nowS) {
        if (detector == null || detector.ew == null) {
            return 0.0;
        }
        double modeBase = switch (detector.ew.eccmCurrent) {
            case OFF -> 0.0;
            case AGILE_FILTER -> 0.20;
            case BURN_THROUGH -> 0.36;
            case NETWORK_HARDEN -> 0.14;
        };
        if (modeBase <= 0.0) {
            return 0.0;
        }
        double radarFactor = detector.radarSensor == null
                ? 0.48
                : clamp(
                        0.42
                                + 0.28 * detector.radarSensor.frequencyAgilityScore
                                + 0.16 * detector.radarSensor.jamResistanceScore
                                + 0.14 * detector.radarSensor.monopulseScore);
        double pulse = detector.ew.eccmCurrent == EccmMode.BURN_THROUGH
                ? (0.86 + 0.24 * Math.sin(nowS * 0.62 + detector.entityId.hashCode() * 0.001))
                : 1.0;
        return clamp(modeBase * radarFactor * pulse, 0.0, 0.88);
    }

    static double eccmDeceptionMitigation(Entity detector) {
        if (detector == null || detector.ew == null) {
            return 0.0;
        }
        if (detector.ew.eccmCurrent == EccmMode.OFF) {
            return 0.0;
        }
        double mode = switch (detector.ew.eccmCurrent) {
            case OFF -> 0.0;
            case AGILE_FILTER -> 0.28;
            case BURN_THROUGH -> 0.20;
            case NETWORK_HARDEN -> 0.36;
        };
        return clamp(mode + 0.42 * detector.ew.antiDeceptionScore);
    }

    static double eccmTrustBoost(Entity receiver) {
        if (receiver == null || receiver.ew == null) {
            return 0.0;
        }
        if (receiver.ew.eccmCurrent == EccmMode.OFF) {
            return 0.0;
        }
        double mode = switch (receiver.ew.eccmCurrent) {
            case OFF -> 0.0;
            case AGILE_FILTER -> 0.12;
            case BURN_THROUGH -> 0.08;
            case NETWORK_HARDEN -> 0.34;
        };
        return clamp(mode + 0.26 * receiver.ew.epHardeningScore);
    }

    static double eccmSpoofResistance(Entity receiver) {
        if (receiver == null || receiver.ew == null) {
            return 0.0;
        }
        if (receiver.ew.eccmCurrent == EccmMode.OFF) {
            return 0.0;
        }
        double mode = switch (receiver.ew.eccmCurrent) {
            case OFF -> 0.0;
            case AGILE_FILTER -> 0.16;
            case BURN_THROUGH -> 0.10;
            case NETWORK_HARDEN -> 0.32;
        };
        return clamp(mode + 0.30 * receiver.ew.epHardeningScore + 0.20 * receiver.ew.antiDeceptionScore);
    }

    static String dominantIntruder(Entity receiver) {
        if (receiver == null || receiver.network == null || receiver.network.dominantIntruderEntityId == null) {
            return "UNKNOWN";
        }
        String id = receiver.network.dominantIntruderEntityId.trim();
        return id.isEmpty() ? "UNKNOWN" : id;
    }

    static double jamModeRangeMultiplier(JamMode mode) {
        return switch (mode) {
            case SPOT -> 0.75;
            case BARRAGE -> 1.15;
            case SWEEP -> 1.05;
            case ESCORT -> 0.95;
            case STANDOFF -> 1.35;
            case FOLLOWER -> 0.88;
            default -> 1.0;
        };
    }

    static double jamModePressureFactor(JamMode mode, double nowS, int salt) {
        double phase = nowS * 0.45 + 0.001 * salt;
        return switch (mode) {
            case SPOT -> 1.25;
            case BARRAGE -> 0.92;
            case SWEEP -> 0.78 + 0.35 * (0.5 + 0.5 * Math.sin(phase));
            case ESCORT -> 1.00;
            case STANDOFF -> 0.86;
            case FOLLOWER -> 1.08;
            default -> 1.0;
        };
    }

    static double jamModeDeceptionMultiplier(JamMode mode) {
        return switch (mode) {
            case SPOT -> 1.20;
            case BARRAGE -> 0.78;
            case SWEEP -> 1.02;
            case ESCORT -> 1.05;
            case STANDOFF -> 0.90;
            case FOLLOWER -> 1.10;
            default -> 1.0;
        };
    }

    static double jamModeFocusMultiplier(JamMode mode) {
        return switch (mode) {
            case SPOT -> 1.22;
            case BARRAGE -> 0.74;
            case SWEEP -> 0.95;
            case ESCORT -> 1.00;
            case STANDOFF -> 0.82;
            case FOLLOWER -> 1.10;
            default -> 1.0;
        };
    }

    private static void injectFalseTargets(
            SimulationState state, Map<String, List<Measurement>> radarMap, Config config, Random rng) {
        for (Entity detector : state.entities.values()) {
            if (!scannedThisTick(detector, state)) {
                continue;
            }
            List<Measurement> list = radarMap.computeIfAbsent(detector.entityId, key -> new ArrayList<>());
            int existingDecoys = 0;
            for (Measurement m : list) {
                if (m.targetEntityId != null && m.targetEntityId.startsWith("DECOY-")) {
                    existingDecoys += 1;
                }
            }
            if (existingDecoys >= 6) {
                continue;
            }

            double detectorRangeM = Math.max(1000.0, detector.radarSensor.maxRangeScore * config.radar.maxRangeM());
            for (Entity deceiver : state.entities.values()) {
                if (!deceiver.alive || deceiver.sideId.equals(detector.sideId)) {
                    continue;
                }
                if (!deceiver.emission.jammerTransmitting || deceiver.ew.jamMode == JamMode.NONE) {
                    continue;
                }
                if (deceiver.ew.deceptionCapabilityScore <= 0.05) {
                    continue;
                }

                double distM = distance(detector.transform.positionM, deceiver.transform.positionM);
                double modeRange = config.ew.jammingRangeM() * jamModeRangeMultiplier(deceiver.ew.jamMode);
                double effectRangeM = Math.min(modeRange, detectorRangeM);
                if (distM > effectRangeM) {
                    continue;
                }
                double rangeFactor = Math.max(0.0, 1.0 - distM / effectRangeM);
                double temporal = jamModePressureFactor(
                        deceiver.ew.jamMode, state.simulationTimeS, deceiver.entityId.hashCode());
                double deceiverPower = deceiver.ew.deceptionCapabilityScore
                        * (0.45 + 0.55 * deceiver.ew.jamPowerScore)
                        * jamModeDeceptionMultiplier(deceiver.ew.jamMode);
                double detectorProtection = 0.55 * detector.ew.antiDeceptionScore
                        + 0.35 * detector.ew.epHardeningScore
                        + 0.25 * detector.radarSensor.jamResistanceScore;
                double effect = deceiverPower
                        * (0.35 + 0.65 * rangeFactor)
                        * temporal
                        * (1.15 - 0.35 * detector.radarSensor.frequencyAgilityScore)
                        * (1.0 - 0.55 * detectorProtection);
                if (effect <= 0.02) {
                    continue;
                }

                int falseCount = 1 + (effect > 0.48 ? 1 : 0) + (effect > 0.78 ? 1 : 0);
                if (deceiver.ew.jamMode == JamMode.SPOT) {
                    falseCount = Math.min(falseCount, 2);
                }
                if (deceiver.ew.jamMode == JamMode.BARRAGE) {
                    falseCount = Math.min(3, falseCount + 1);
                }
                for (int slot = 0; slot < falseCount; slot++) {
                    double injectP = clamp(config.ew.deceptionFalseTargetBaseProbability() * (0.45 + effect));
                    if (rng.nextDouble() > injectP) {
                        continue;
                    }
                    Measurement m = buildFalseTargetMeasurement(state, detector, deceiver, slot, effect, rng);
                    list.add(m);
                    EventLogs.add(
                            state,
                            EventType.EW_FALSE_TARGET_INJECTED,
                            deceiver.entityId,
                            detector.entityId,
                            "receiver",
                            detector.entityId,
                            "mode",
                            deceiver.ew.jamMode.name(),
                            "target",
                            m.targetEntityId,
                            "confidence",
                            String.format("%.3f", m.detectionConfidence));
                }
            }
        }
    }

    private static void applyTrackConfusion(
            SimulationState state, Map<String, List<Measurement>> radarMap, Config config, Random rng) {
        for (Map.Entry<String, List<Measurement>> entry : radarMap.entrySet()) {
            Entity detector = state.entities.get(entry.getKey());
            if (!scannedThisTick(detector, state)) {
                continue;
            }
            for (Measurement measurement : entry.getValue()) {
                if (measurement.targetEntityId == null || measurement.targetEntityId.startsWith("DECOY-")) {
                    continue;
                }
                Entity trueTarget = state.entities.get(measurement.targetEntityId);
                if (trueTarget == null || !trueTarget.alive || trueTarget.sideId.equals(detector.sideId)) {
                    continue;
                }
                if (!trueTarget.emission.jammerTransmitting || trueTarget.ew.deceptionCapabilityScore <= 0.05) {
                    continue;
                }
                Entity swappedTarget = findNearbySwapTarget(state, detector, trueTarget, config);
                if (swappedTarget == null) {
                    continue;
                }

                double detectorRangeM = Math.max(1000.0, detector.radarSensor.maxRangeScore * config.radar.maxRangeM());
                double distM = distance(detector.transform.positionM, trueTarget.transform.positionM);
                double rangeFactor = Math.max(0.0, 1.0 - distM / detectorRangeM);
                double temporal = jamModePressureFactor(
                        trueTarget.ew.jamMode, state.simulationTimeS, trueTarget.entityId.hashCode());
                double confusionPower = trueTarget.ew.deceptionCapabilityScore
                        * (0.40 + 0.60 * trueTarget.ew.jamPowerScore)
                        * jamModeDeceptionMultiplier(trueTarget.ew.jamMode)
                        * temporal
                        * rangeFactor;
                double detectorProtection = 0.55 * detector.ew.antiDeceptionScore
                        + 0.35 * detector.ew.epHardeningScore
                        + 0.25 * detector.radarSensor.jamResistanceScore;
                double modeBias = switch (trueTarget.ew.jamMode) {
                    case SPOT -> 0.18;
                    case FOLLOWER -> 0.12;
                    case SWEEP -> 0.08;
                    case ESCORT -> 0.05;
                    default -> 0.02;
                };
                double confusionP = clamp(
                        0.04
                                + modeBias
                                + config.ew.trackConfusionBaseProbability()
                                        * (0.55 + confusionPower)
                                        * (1.0 - 0.7 * detectorProtection));
                if (rng.nextDouble() > confusionP) {
                    continue;
                }

                String originalTarget = measurement.targetEntityId;
                measurement.targetEntityId = swappedTarget.entityId;
                measurement.positionSigmaM *= 1.25 + 0.15 * (1.0 - jamModeFocusMultiplier(trueTarget.ew.jamMode));
                measurement.velocitySigmaMps *= 1.20;
                measurement.jammingContamination = clamp(
                        measurement.jammingContamination + 0.10 * jamModePressureFactor(
                                trueTarget.ew.jamMode, state.simulationTimeS, trueTarget.entityId.hashCode()));
                measurement.deceptionSuspicion = clamp(measurement.deceptionSuspicion + 0.35);
                measurement.classificationProbs = confusedClassification(measurement.classificationProbs);
                measurement.sourceSensorId = measurement.sourceSensorId + ":confused";
                EventLogs.add(
                        state,
                        EventType.EW_TRACK_CONFUSION,
                        trueTarget.entityId,
                        detector.entityId,
                        "receiver",
                        detector.entityId,
                        "mode",
                        trueTarget.ew.jamMode.name(),
                        "true_target",
                        originalTarget,
                        "swapped_target",
                        swappedTarget.entityId);
            }
        }
    }

    private static Measurement buildFalseTargetMeasurement(
            SimulationState state,
            Entity detector,
            Entity deceiver,
            int slot,
            double effect,
            Random rng) {
        double dx = deceiver.transform.positionM.x() - detector.transform.positionM.x();
        double dy = deceiver.transform.positionM.y() - detector.transform.positionM.y();
        double trueRange = Math.hypot(dx, dy);
        double bearing = Math.atan2(dy, dx);
        double baseSpreadDeg = switch (deceiver.ew.jamMode) {
            case SPOT -> 4.5;
            case BARRAGE -> 10.0;
            case SWEEP -> 8.0;
            case STANDOFF -> 6.0;
            case FOLLOWER -> 5.0;
            default -> 7.0;
        };
        double sweep = 1.0 + 0.35 * Math.sin(0.35 * state.simulationTimeS + slot * 1.7 + 0.001 * deceiver.entityId.hashCode());
        double angularOffsetRad =
                Math.toRadians((slot - 1) * baseSpreadDeg * sweep + rng.nextGaussian() * (2.2 + 0.2 * slot));
        double spoofRange = trueRange * (0.70 + 0.34 * rng.nextDouble()) + slot * 4500.0;
        if (deceiver.ew.jamMode == JamMode.STANDOFF) {
            spoofRange += 3500.0;
        }
        double spoofBearing = bearing + angularOffsetRad;

        Measurement m = new Measurement();
        int bucket = Math.max(0, (int) Math.floor(state.simulationTimeS / 7.0));
        m.targetEntityId = "DECOY-" + deceiver.entityId + "-S" + (slot + 1) + "-B" + bucket;
        m.sourceSensorId = detector.entityId + ":radar_spoof:" + deceiver.entityId;
        m.sourceType = SourceType.RADAR;
        m.timestampS = state.simulationTimeS;
        m.estimatedPositionM = new Math3D.Vec3(
                detector.transform.positionM.x() + spoofRange * Math.cos(spoofBearing),
                detector.transform.positionM.y() + spoofRange * Math.sin(spoofBearing),
                Math.max(0.0, deceiver.transform.positionM.z() + rng.nextGaussian() * 700.0));
        m.estimatedVelocityMps = Math3D.withNoise(deceiver.kinematics.velocityMps, 170.0 + 40.0 * slot, rng);
        double modeSigmaScale = switch (deceiver.ew.jamMode) {
            case SPOT -> 0.85;
            case BARRAGE -> 1.25;
            case SWEEP -> 1.10;
            case STANDOFF -> 1.05;
            case FOLLOWER -> 0.95;
            default -> 1.0;
        };
        m.positionSigmaM = (1700.0 + 2400.0 * (1.0 - clamp(effect))) * modeSigmaScale;
        m.velocitySigmaMps = (110.0 + 90.0 * (1.0 - clamp(effect))) * modeSigmaScale;
        m.detectionConfidence = clamp(0.24 + 0.66 * clamp(effect) / modeSigmaScale);
        m.jammingContamination = clamp(0.35 + 0.45 * deceiver.ew.jamPowerScore);
        m.deceptionSuspicion = clamp(0.30 + 0.45 * deceiver.ew.deceptionCapabilityScore);
        m.classificationProbs = new HashMap<>();
        m.classificationProbs.put("fighter", 0.28);
        m.classificationProbs.put("missile", 0.10);
        m.classificationProbs.put("unknown", 0.62);
        return m;
    }

    private static Entity findNearbySwapTarget(
            SimulationState state, Entity detector, Entity trueTarget, Config config) {
        Entity best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        double maxSwapDistM = Math.max(4000.0, config.ew.jammingRangeM() * 0.12);
        for (Entity candidate : state.entities.values()) {
            if (!candidate.alive) {
                continue;
            }
            if (!candidate.sideId.equals(trueTarget.sideId)) {
                continue;
            }
            if (candidate.entityId.equals(trueTarget.entityId)) {
                continue;
            }
            if (candidate.sideId.equals(detector.sideId)) {
                continue;
            }
            double d = distance(candidate.transform.positionM, trueTarget.transform.positionM);
            if (d <= maxSwapDistM && d < bestDist) {
                bestDist = d;
                best = candidate;
            }
        }
        return best;
    }

    private static Map<String, Double> confusedClassification(Map<String, Double> current) {
        Map<String, Double> out = new HashMap<>();
        out.put("unknown", 0.50);
        out.put("fighter", Math.max(0.15, current.getOrDefault("fighter", 0.25) * 0.45));
        out.put("awacs", Math.max(0.05, current.getOrDefault("awacs", 0.05) * 0.35));
        out.put("bomber", Math.max(0.05, current.getOrDefault("bomber", 0.05) * 0.30));
        out.put("missile", Math.max(0.02, current.getOrDefault("missile", 0.03) * 0.30));
        double total = 0.0;
        for (double v : out.values()) {
            total += v;
        }
        for (Map.Entry<String, Double> e : out.entrySet()) {
            e.setValue(e.getValue() / Math.max(1e-9, total));
        }
        return out;
    }

    private static boolean scannedThisTick(Entity detector, SimulationState state) {
        if (detector == null || !detector.alive) {
            return false;
        }
        if (detector.radarSensor == null || !detector.radarSensor.enabled) {
            return false;
        }
        if (detector.ew.emconState == EmconState.EMCON_SILENT || !detector.emission.radarEmitting) {
            return false;
        }
        return Math.abs(detector.radarSensor.lastUpdateTimeS - state.simulationTimeS) < 1e-6;
    }

    private static void updateIntrusionStage(Entity receiver, SimulationState state, String actorEntityId) {
        if (receiver == null || receiver.network == null) {
            return;
        }
        String oldStage = receiver.network.intrusionStage;
        String newStage = stageFromMetrics(receiver.network);
        if (newStage.equals(oldStage)) {
            return;
        }
        receiver.network.intrusionStage = newStage;
        if (state.simulationTimeS - receiver.network.lastIntrusionStageEventTimeS > 1.5) {
            EventLogs.add(
                    state,
                    EventType.EW_NETWORK_INTRUSION,
                    actorEntityId,
                    receiver.entityId,
                    "receiver",
                    receiver.entityId,
                    "stage_prev",
                    oldStage,
                    "stage_new",
                    newStage,
                    "trust",
                    String.format("%.3f", receiver.network.trustIntegrity),
                    "probe",
                    String.format("%.3f", receiver.network.probeSuspicion),
                    "pressure",
                    String.format("%.3f", receiver.network.intrusionPressure));
            receiver.network.lastIntrusionStageEventTimeS = state.simulationTimeS;
        }
    }

    private static String stageFromMetrics(NetworkComponent network) {
        double compromise = 0.50 * (1.0 - network.trustIntegrity)
                + 0.25 * network.probeSuspicion
                + 0.25 * network.intrusionPressure;
        if (compromise < 0.18) {
            return STAGE_CLEAR;
        }
        if (compromise < 0.36) {
            return STAGE_PROBED;
        }
        if (compromise < 0.62) {
            return STAGE_CONTESTED;
        }
        return STAGE_COMPROMISED;
    }
}
