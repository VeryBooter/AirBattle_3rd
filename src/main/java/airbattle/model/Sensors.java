/*
 * EN: Active/passive sensing and exposure update logic under EW-contested conditions.
 * 中文：对抗环境下的主动/被动探测与暴露度更新逻辑。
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

final class Sensors {
    private Sensors() {}

    public static double computeJammingPressure(SimulationState state, String detectorId, String targetId, Config config) {
        Entity detector = state.entities.get(detectorId);
        Entity target = state.entities.get(targetId);
        if (detector == null || target == null || !detector.alive || !target.alive) {
            return 0.0;
        }
        double pressure = 0.0;
        for (Entity entity : state.entities.values()) {
            if (!entity.alive) {
                continue;
            }
            if (entity.sideId.equals(detector.sideId)) {
                continue;
            }
            if (entity.ew.jamMode == JamMode.NONE || !entity.emission.jammerTransmitting) {
                continue;
            }
            double d1 = distance(entity.transform.positionM, detector.transform.positionM);
            double d2 = distance(entity.transform.positionM, target.transform.positionM);
            double modeRange = config.ew.jammingRangeM() * EwOps.jamModeRangeMultiplier(entity.ew.jamMode);
            double rangeFactor = Math.max(0.0, 1.0 - (0.62 * d1 + 0.38 * d2) / Math.max(1000.0, modeRange));
            double geometryFocus = 1.0 - Math.abs(d1 - d2) / Math.max(1.0, d1 + d2);
            geometryFocus = clamp(geometryFocus);
            double temporal =
                    EwOps.jamModePressureFactor(entity.ew.jamMode, state.simulationTimeS, entity.entityId.hashCode());
            double focus =
                    clamp(0.72 + 0.28 * geometryFocus * EwOps.jamModeFocusMultiplier(entity.ew.jamMode), 0.45, 1.35);
            double cooperativeBoost = EwOps.cooperativeJammingBoost(state, entity, detector, target);
            double power = entity.ew.jamPowerScore
                    * (0.45 + 0.55 * entity.ew.jamBandwidthScore)
                    * temporal
                    * focus
                    * (1.0 + cooperativeBoost);
            pressure += power * rangeFactor;
        }
        return clamp(pressure);
    }

    private static double modeBonus(RadarMode mode, Config config) {
        return switch (mode) {
            case TRACK -> config.radar.modeBonusTrack();
            case TWS -> config.radar.modeBonusTws();
            case SEARCH -> config.radar.modeBonusSearch();
        };
    }

    private static Map<String, Double> classificationHint(String category) {
        Map<String, Double> m = new HashMap<>();
        if ("aircraft".equals(category)) {
            m.put("fighter", 0.75);
            m.put("awacs", 0.05);
            m.put("bomber", 0.1);
            m.put("missile", 0.05);
            m.put("unknown", 0.05);
            return m;
        }
        if ("awacs".equals(category)) {
            m.put("fighter", 0.05);
            m.put("awacs", 0.8);
            m.put("bomber", 0.1);
            m.put("missile", 0.0);
            m.put("unknown", 0.05);
            return m;
        }
        m.put("unknown", 1.0);
        return m;
    }

    private static double baseRcs(Entity e) {
        return (e.signature.rcsFront + e.signature.rcsSide + e.signature.rcsRear) / 3.0;
    }

    public static Map<String, List<Measurement>> radarMeasurements(SimulationState state, Config config, Random rng) {
        Map<String, List<Measurement>> out = new HashMap<>();
        for (Entity detector : state.entities.values()) {
            if (!detector.alive) {
                continue;
            }
            if (detector.radarSensor == null || !detector.radarSensor.enabled) {
                continue;
            }
            if (state.simulationTimeS - detector.radarSensor.lastUpdateTimeS < detector.radarSensor.revisitTimeS) {
                continue;
            }
            if (detector.ew.emconState == EmconState.EMCON_SILENT || !detector.emission.radarEmitting) {
                continue;
            }

            List<Measurement> list = new ArrayList<>();
            for (Entity target : state.entities.values()) {
                if (!target.alive) {
                    continue;
                }
                if (target.sideId.equals(detector.sideId)) {
                    continue;
                }
                double distM = distance(detector.transform.positionM, target.transform.positionM);
                double rangeLimit = detector.radarSensor.maxRangeScore * config.radar.maxRangeM();
                if (distM > rangeLimit) {
                    continue;
                }
                double rangeLoss = distM / rangeLimit;
                double signal = detector.radarSensor.powerScore + detector.radarSensor.antennaGainScore + baseRcs(target)
                        - rangeLoss - state.environment.weatherLoss - state.environment.terrainMaskLoss;
                double clutterPenalty = state.environment.clutterSeverity * (1.0 - detector.radarSensor.clutterRejectionScore);
                double jammingPenalty = computeJammingPressure(state, detector.entityId, target.entityId, config);
                jammingPenalty *= (1.0 - detector.radarSensor.jamResistanceScore
                        * (0.5 + 0.5 * detector.radarSensor.frequencyAgilityScore));
                double eccmMitigation = EwOps.eccmJammingMitigation(detector, state.simulationTimeS);
                jammingPenalty = clamp(jammingPenalty * (1.0 - eccmMitigation));
                double detectScore = signal - clutterPenalty - jammingPenalty + modeBonus(detector.radarSensor.mode, config)
                        + 0.05 + 0.05 * detector.radarSensor.pulseCompressionScore;
                if (detectScore <= config.radar.detectThreshold()) {
                    continue;
                }
                double confidence = clamp(detectScore);
                double sigmaBase = 2800.0 * (1.0 - confidence) + 250.0;
                double modePrecision = 1.0;
                if (detector.radarSensor.mode == RadarMode.TRACK) {
                    modePrecision = 0.55;
                } else if (detector.radarSensor.mode == RadarMode.TWS) {
                    modePrecision = 0.8;
                }
                Measurement m = new Measurement();
                m.targetEntityId = target.entityId;
                m.sourceSensorId = detector.entityId + ":radar";
                m.sourceType = SourceType.RADAR;
                m.timestampS = state.simulationTimeS;
                m.positionSigmaM = sigmaBase * modePrecision;
                m.velocitySigmaMps = 120.0 * (1.0 - confidence) + 20.0;
                m.estimatedPositionM = Math3D.withNoise(target.transform.positionM, m.positionSigmaM, rng);
                m.estimatedVelocityMps = Math3D.withNoise(target.kinematics.velocityMps, m.velocitySigmaMps, rng);
                m.detectionConfidence = confidence;
                m.jammingContamination = jammingPenalty;
                double antiDeception = EwOps.eccmDeceptionMitigation(detector);
                m.deceptionSuspicion = clamp(target.ew.deceptionCapabilityScore * 0.35 * (1.0 - 0.70 * antiDeception));
                m.classificationProbs = classificationHint(target.category);
                list.add(m);
            }
            if (!list.isEmpty()) {
                out.put(detector.entityId, list);
            }
            detector.radarSensor.lastUpdateTimeS = state.simulationTimeS;
        }
        return out;
    }

    public static Map<String, List<Measurement>> passiveMeasurements(SimulationState state, Config config, Random rng) {
        Map<String, List<Measurement>> out = new HashMap<>();
        for (Entity detector : state.entities.values()) {
            if (!detector.alive) {
                continue;
            }
            if (detector.passiveSensor == null || !detector.passiveSensor.enabled) {
                continue;
            }
            if (state.simulationTimeS - detector.passiveSensor.lastUpdateTimeS < detector.passiveSensor.updateIntervalS) {
                continue;
            }
            List<Measurement> list = new ArrayList<>();
            for (Entity target : state.entities.values()) {
                if (!target.alive) {
                    continue;
                }
                if (target.sideId.equals(detector.sideId)) {
                    continue;
                }
                if (!target.emission.radarEmitting && !target.emission.jammerTransmitting && !target.emission.datalinkTransmitting) {
                    continue;
                }
                double distM = distance(detector.transform.positionM, target.transform.positionM);
                if (distM > config.ew.passiveRangeM()) {
                    continue;
                }
                double visibility = target.signature.rfEmissionVisibility + 0.5 * target.signature.commsEmissionVisibility
                        + target.emission.exposureScore;
                double detectScore = detector.passiveSensor.sensitivityScore + visibility - distM / config.ew.passiveRangeM()
                        - state.environment.weatherLoss * 0.4 + detector.ew.esDetectionStrength * 0.2;
                if (detectScore <= config.ew.passiveDetectThreshold()) {
                    continue;
                }
                double confidence = clamp(detectScore);
                double bearingNoiseRad = Math.toRadians(detector.passiveSensor.bearingAccuracyDeg) * (1.2 - confidence);
                double dx = target.transform.positionM.x() - detector.transform.positionM.x();
                double dy = target.transform.positionM.y() - detector.transform.positionM.y();
                double bearing = Math.atan2(dy, dx) + rng.nextGaussian() * bearingNoiseRad;
                double rangeGuess = Math.max(1500.0, distM * (0.85 + 0.3 * rng.nextDouble()));

                Measurement m = new Measurement();
                m.targetEntityId = target.entityId;
                m.sourceSensorId = detector.entityId + ":passive";
                m.sourceType = SourceType.PASSIVE_RF;
                m.timestampS = state.simulationTimeS;
                m.estimatedPositionM = new Math3D.Vec3(
                        detector.transform.positionM.x() + rangeGuess * Math.cos(bearing),
                        detector.transform.positionM.y() + rangeGuess * Math.sin(bearing),
                        target.transform.positionM.z() + rng.nextGaussian() * 800.0);
                m.estimatedVelocityMps = Math3D.withNoise(target.kinematics.velocityMps, 160.0, rng);
                m.positionSigmaM = 7000.0 * (1.0 - confidence) + 1200.0;
                m.velocitySigmaMps = 140.0;
                m.detectionConfidence = 0.55 * confidence;
                m.jammingContamination = 0.0;
                m.deceptionSuspicion = clamp(target.ew.deceptionCapabilityScore * 0.5);
                m.classificationProbs = classificationHint(target.category);
                list.add(m);
            }
            if (!list.isEmpty()) {
                out.put(detector.entityId, list);
            }
            detector.passiveSensor.lastUpdateTimeS = state.simulationTimeS;
        }
        return out;
    }

    public static void updateExposure(SimulationState state, Config config) {
        double dt = config.dt();
        for (Entity entity : state.entities.values()) {
            if (!entity.alive) {
                continue;
            }
            double cost = 0.0;
            if (entity.emission.radarEmitting && entity.ew.emconState != EmconState.EMCON_SILENT) {
                cost += config.ew.radarExposureCost();
            }
            if (entity.emission.datalinkTransmitting) {
                cost += config.ew.datalinkExposureCost();
            }
            if (entity.emission.jammerTransmitting && entity.ew.jamMode != JamMode.NONE) {
                cost += config.ew.jammingExposureCost();
            }

            double reduction = 0.0;
            if (entity.ew.emconState == EmconState.EMCON_REDUCED) {
                reduction = config.ew.emconReducedBonus();
            } else if (entity.ew.emconState == EmconState.EMCON_SILENT) {
                reduction = config.ew.emconSilentBonus();
            }

            double decay = 0.08;
            entity.emission.exposureScore = clamp(
                    entity.emission.exposureScore + dt * (cost - reduction - decay * entity.emission.exposureScore));
        }
    }
}
