/*
 * EN: Shared data models for measurements, tracks, missiles, superiority snapshots, and events.
 * 中文：测量、航迹、导弹、优势快照与事件日志等共享数据模型定义。
 */
package airbattle.model;

import static airbattle.Math3D.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class Measurement {
    public String targetEntityId;
    public String sourceSensorId;
    public SourceType sourceType;
    public double timestampS;
    public Vec3 estimatedPositionM;
    public Vec3 estimatedVelocityMps;
    public double positionSigmaM;
    public double velocitySigmaMps;
    public double detectionConfidence;
    public double jammingContamination;
    public double deceptionSuspicion;
    public Map<String, Double> classificationProbs = new HashMap<>();
}

final class Track {
    public String trackId;
    public String targetEntityId;
    public String sideId;
    public TrackState state = TrackState.SUSPECT;
    public double lastUpdateTimeS = 0.0;
    public Vec3 estimatedPositionM = new Vec3(0.0, 0.0, 0.0);
    public Vec3 estimatedVelocityMps = new Vec3(0.0, 0.0, 0.0);
    public double positionSigmaM = 10000.0;
    public double velocitySigmaMps = 900.0;
    public Map<String, Double> classificationProbs = new HashMap<>();
    public double friendOrFoeConfidence = 0.5;
    public double trackQuality = 0.2;
    public double fireControlQuality = 0.0;
    public double staleness = 1.0;
    public double jammingContamination = 0.0;
    public double deceptionSuspicion = 0.0;
    public Set<String> sourceSensorIds = new HashSet<>();
    public Set<SourceType> sourceTypes = new HashSet<>();
    public Map<String, Double> sourceStaleness = new HashMap<>();
    public Map<String, Double> sourceTrust = new HashMap<>();
}

final class TrackManagerComponent {
    public Map<String, Track> tracksByTarget = new HashMap<>();
    public int trackSequence = 0;
}

final class MissileState {
    public String missileId;
    public String shooterEntityId;
    public String targetEntityId;
    public String sideId;
    public SeekerType seekerType;
    public double launchTimeS;
    public Vec3 positionM = new Vec3(0.0, 0.0, 0.0);
    public Vec3 velocityMps = new Vec3(0.0, 0.0, 0.0);
    public MissilePhase phase = MissilePhase.LAUNCH;
    public double supportQuality = 0.0;
    public double lockConfidence = 0.0;
    public boolean terminalAcquired = false;
    public boolean supportLost = false;
    public String result = null;
    public boolean active = true;
}

final class LocalSuperioritySnapshot {
    public String regionId;
    public double timestampS;
    public String sideId;
    public double avgTrackQuality;
    public double avgNetworkIntegrity;
    public double avgOwnExposure;
    public double avgWeaponSupportQuality;
    public double jammerPressureImposed;
    public double jammerPressureSuffered;
    public double keyNodeSurvivalScore;
    public double localInfoAdvantage;
    public double localSpectrumAdvantage;
    public double engagementReadiness;
}

final class EventLogRecord {
    public double timestampS;
    public EventType eventType;
    public String actorEntityId;
    public String relatedTrackId;
    public Map<String, String> details = new HashMap<>();
}
