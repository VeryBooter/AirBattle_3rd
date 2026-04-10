/*
 * EN: Track ingestion, fusion, uncertainty/staleness evolution, and lifecycle transitions.
 * 中文：航迹摄取、融合、不确定性/时效衰减与生命周期状态迁移逻辑。
 */
package airbattle.model;

import static airbattle.Math3D.clamp;

import airbattle.Config;
import airbattle.Math3D;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

final class Tracking {
    private Tracking() {}

    private static Map<String, Double> mergeProbabilities(Map<String, Double> current, Map<String, Double> incoming, double trust) {
        Map<String, Double> out = new HashMap<>();
        double total = 0.0;
        for (String key : current.keySet()) {
            out.put(key, 0.0);
        }
        for (String key : incoming.keySet()) {
            out.put(key, 0.0);
        }
        for (String key : out.keySet()) {
            double cur = current.getOrDefault(key, 0.0);
            double inc = incoming.getOrDefault(key, 0.0);
            double val = (1.0 - trust) * cur + trust * inc;
            out.put(key, Math.max(0.0, val));
            total += out.get(key);
        }
        if (total <= 1e-9) {
            out.clear();
            out.put("unknown", 1.0);
            return out;
        }
        for (String key : out.keySet()) {
            out.put(key, out.get(key) / total);
        }
        return out;
    }

    private static void updateTrackState(Track track, Config config) {
        double q = track.trackQuality;
        double fc = track.fireControlQuality;
        if (q < 0.15) {
            track.state = TrackState.BROKEN_TRACK;
        } else if (fc >= config.radar.fireControlThreshold() && q >= config.radar.trackThreshold()) {
            track.state = TrackState.FIRE_CONTROL_TRACK;
        } else if (q >= config.radar.trackThreshold()) {
            track.state = TrackState.TRACK;
        } else if (q >= 0.3) {
            track.state = TrackState.TENTATIVE_TRACK;
        } else {
            track.state = TrackState.SUSPECT;
        }
    }

    public static Track ingestMeasurement(TrackManagerComponent manager, String sideId, Measurement measurement, Config config) {
        Track track = manager.tracksByTarget.get(measurement.targetEntityId);
        if (track == null) {
            manager.trackSequence += 1;
            track = new Track();
            track.trackId = String.format("%s-T%04d", sideId, manager.trackSequence);
            track.targetEntityId = measurement.targetEntityId;
            track.sideId = sideId;
            track.lastUpdateTimeS = measurement.timestampS;
            track.estimatedPositionM = measurement.estimatedPositionM;
            track.estimatedVelocityMps = measurement.estimatedVelocityMps;
            track.positionSigmaM = measurement.positionSigmaM;
            track.velocitySigmaMps = measurement.velocitySigmaMps;
            track.classificationProbs = new HashMap<>(measurement.classificationProbs);
            track.trackQuality = clamp(0.18 + 0.45 * measurement.detectionConfidence);
            track.staleness = 0.0;
            track.jammingContamination = measurement.jammingContamination;
            track.deceptionSuspicion = measurement.deceptionSuspicion;
            manager.tracksByTarget.put(measurement.targetEntityId, track);
        }

        double oldQuality = track.trackQuality;
        double trust = clamp(0.4 + 0.5 * measurement.detectionConfidence - 0.3 * measurement.deceptionSuspicion);
        if (measurement.sourceType == SourceType.REMOTE) {
            double innovationM = Math3D.distance(track.estimatedPositionM, measurement.estimatedPositionM);
            double expectedM = Math.max(800.0, track.positionSigmaM + measurement.positionSigmaM);
            if (innovationM > 2.8 * expectedM) {
                double mismatch = clamp((innovationM / expectedM - 2.8) / 3.0);
                trust = clamp(trust * (1.0 - 0.75 * mismatch));
                measurement.deceptionSuspicion = clamp(measurement.deceptionSuspicion + 0.35 * mismatch);
                measurement.detectionConfidence = clamp(measurement.detectionConfidence * (1.0 - 0.35 * mismatch));
            }
        }
        double wOld = Math.max(1.0, track.positionSigmaM * track.positionSigmaM);
        double wNew = Math.max(1.0, measurement.positionSigmaM * measurement.positionSigmaM);
        double alpha = wOld / (wOld + wNew);
        double beta = 1.0 - alpha;

        track.estimatedPositionM = new Math3D.Vec3(
                alpha * track.estimatedPositionM.x() + beta * measurement.estimatedPositionM.x(),
                alpha * track.estimatedPositionM.y() + beta * measurement.estimatedPositionM.y(),
                alpha * track.estimatedPositionM.z() + beta * measurement.estimatedPositionM.z());
        track.estimatedVelocityMps = new Math3D.Vec3(
                alpha * track.estimatedVelocityMps.x() + beta * measurement.estimatedVelocityMps.x(),
                alpha * track.estimatedVelocityMps.y() + beta * measurement.estimatedVelocityMps.y(),
                alpha * track.estimatedVelocityMps.z() + beta * measurement.estimatedVelocityMps.z());

        track.positionSigmaM = 0.75 * track.positionSigmaM + 0.25 * measurement.positionSigmaM;
        track.velocitySigmaMps = 0.75 * track.velocitySigmaMps + 0.25 * measurement.velocitySigmaMps;
        track.classificationProbs = mergeProbabilities(track.classificationProbs, measurement.classificationProbs, trust);
        track.sourceSensorIds.add(measurement.sourceSensorId);
        track.sourceTypes.add(measurement.sourceType);
        track.sourceStaleness.put(measurement.sourceSensorId, 0.0);
        track.sourceTrust.put(measurement.sourceSensorId, trust);
        track.lastUpdateTimeS = measurement.timestampS;
        track.staleness = 0.0;
        track.jammingContamination = clamp(0.7 * track.jammingContamination + 0.3 * measurement.jammingContamination);
        track.deceptionSuspicion = clamp(0.75 * track.deceptionSuspicion + 0.25 * measurement.deceptionSuspicion);
        track.trackQuality = clamp(oldQuality + config.track.fusionGainScale() * measurement.detectionConfidence
                - config.track.jammingPenaltyScale() * track.jammingContamination
                - config.track.deceptionPenaltyScale() * track.deceptionSuspicion);
        track.fireControlQuality = clamp(track.trackQuality * (1.0 - 0.7 * track.jammingContamination) * (1.0 - track.staleness));
        updateTrackState(track, config);
        return track;
    }

    public static java.util.List<Track> ageTracks(TrackManagerComponent manager, double nowS, Config config) {
        java.util.List<String> removeIds = new java.util.ArrayList<>();
        java.util.List<Track> removed = new java.util.ArrayList<>();
        for (Map.Entry<String, Track> e : manager.tracksByTarget.entrySet()) {
            Track t = e.getValue();
            double dt = Math.max(0.0, nowS - t.lastUpdateTimeS);
            t.staleness = clamp(dt * config.track.stalenessGrowthRate());
            t.trackQuality = clamp(t.trackQuality - config.track.qualityDecayRate() * dt);
            t.fireControlQuality = clamp(t.trackQuality * (1.0 - 0.7 * t.jammingContamination) * (1.0 - t.staleness));
            for (String sensorId : t.sourceStaleness.keySet()) {
                t.sourceStaleness.put(sensorId, clamp(t.sourceStaleness.get(sensorId) + dt * 0.2));
            }
            updateTrackState(t, config);
            if (t.state == TrackState.BROKEN_TRACK && t.trackQuality <= 0.05 && dt > 8.0) {
                removeIds.add(e.getKey());
            }
        }
        for (String targetId : removeIds) {
            Track r = manager.tracksByTarget.remove(targetId);
            if (r != null) {
                removed.add(r);
            }
        }
        return removed;
    }

    public static Track snapshotForNetwork(Track track, double nowS, double latencyS) {
        Track copied = new Track();
        copied.trackId = track.trackId;
        copied.targetEntityId = track.targetEntityId;
        copied.sideId = track.sideId;
        copied.state = track.state;
        copied.lastUpdateTimeS = nowS;
        copied.estimatedPositionM = track.estimatedPositionM;
        copied.estimatedVelocityMps = track.estimatedVelocityMps;
        copied.positionSigmaM = track.positionSigmaM;
        copied.velocitySigmaMps = track.velocitySigmaMps;
        copied.classificationProbs = new HashMap<>(track.classificationProbs);
        copied.friendOrFoeConfidence = track.friendOrFoeConfidence;
        copied.trackQuality = track.trackQuality;
        copied.staleness = clamp(track.staleness + latencyS * 0.2);
        copied.jammingContamination = track.jammingContamination;
        copied.deceptionSuspicion = track.deceptionSuspicion;
        copied.fireControlQuality = clamp(track.fireControlQuality * (1.0 - 0.6 * copied.staleness));
        copied.sourceSensorIds = new HashSet<>(track.sourceSensorIds);
        copied.sourceTypes = new HashSet<>(track.sourceTypes);
        copied.sourceStaleness = new HashMap<>(track.sourceStaleness);
        copied.sourceTrust = new HashMap<>(track.sourceTrust);
        return copied;
    }

    public static Measurement measurementFromRemoteTrack(
            Track track, String receiverSensorId, double nowS, double remoteTrustScale) {
        double trust = clamp(remoteTrustScale);
        Measurement m = new Measurement();
        m.targetEntityId = track.targetEntityId;
        m.sourceSensorId = receiverSensorId;
        m.sourceType = SourceType.REMOTE;
        m.timestampS = nowS;
        m.estimatedPositionM = track.estimatedPositionM;
        m.estimatedVelocityMps = track.estimatedVelocityMps;
        m.positionSigmaM = Math.max(40.0, track.positionSigmaM) * (1.0 + (1.0 - trust) * 2.4);
        m.velocitySigmaMps = Math.max(8.0, track.velocitySigmaMps) * (1.0 + (1.0 - trust) * 1.5);
        m.detectionConfidence = clamp(track.trackQuality * (1.0 - track.staleness) * trust);
        m.jammingContamination = track.jammingContamination;
        m.deceptionSuspicion = clamp(track.deceptionSuspicion * 1.1 + (1.0 - trust) * 0.65);
        m.classificationProbs = new HashMap<>(track.classificationProbs);
        return m;
    }
}
