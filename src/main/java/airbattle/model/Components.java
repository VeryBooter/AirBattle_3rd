/*
 * EN: ECS-style component data blocks (transform, sensors, EW, network, weapons, doctrine).
 * 中文：类 ECS 组件数据定义（位姿、传感器、电子战、网络、武器、条令）。
 */
package airbattle.model;

import static airbattle.Math3D.Vec3;

import java.util.HashMap;
import java.util.Map;

final class TransformComponent {
    public Vec3 positionM;
    public double yawDeg;
    public double pitchDeg;
    public double rollDeg;

    public TransformComponent(Vec3 positionM) {
        this(positionM, 0.0, 0.0, 0.0);
    }

    public TransformComponent(Vec3 positionM, double yawDeg, double pitchDeg, double rollDeg) {
        this.positionM = positionM;
        this.yawDeg = yawDeg;
        this.pitchDeg = pitchDeg;
        this.rollDeg = rollDeg;
    }
}

final class KinematicsComponent {
    public Vec3 velocityMps;
    public Vec3 accelerationMps2;

    public KinematicsComponent(Vec3 velocityMps) {
        this(velocityMps, new Vec3(0.0, 0.0, 0.0));
    }

    public KinematicsComponent(Vec3 velocityMps, Vec3 accelerationMps2) {
        this.velocityMps = velocityMps;
        this.accelerationMps2 = accelerationMps2;
    }
}

final class SignatureComponent {
    public double rcsFront = 0.6;
    public double rcsSide = 0.7;
    public double rcsRear = 0.5;
    public double irSignature = 0.5;
    public double rfEmissionVisibility = 0.5;
    public double commsEmissionVisibility = 0.4;
}

final class EmissionComponent {
    public boolean radarEmitting = true;
    public boolean datalinkTransmitting = true;
    public boolean jammerTransmitting = false;
    public double emissionPowerScore = 0.6;
    public double directionalEmissionScore = 0.3;
    public double exposureScore = 0.0;
}

final class RadarSensorComponent {
    public boolean enabled = true;
    public RadarMode mode = RadarMode.SEARCH;
    public double maxRangeScore = 0.75;
    public double beamWidthDeg = 6.0;
    public double revisitTimeS = 1.0;
    public double powerScore = 0.7;
    public double antennaGainScore = 0.7;
    public double pulseCompressionScore = 0.6;
    public double monopulseScore = 0.6;
    public double frequencyAgilityScore = 0.5;
    public double lpiScore = 0.5;
    public double clutterRejectionScore = 0.5;
    public double jamResistanceScore = 0.5;
    public double lastUpdateTimeS = -1e9;
}

final class PassiveSensorComponent {
    public boolean enabled = true;
    public double sensitivityScore = 0.65;
    public double bearingAccuracyDeg = 8.0;
    public double emitterClassificationScore = 0.55;
    public double geolocationSupportScore = 0.35;
    public double updateIntervalS = 1.0;
    public double lastUpdateTimeS = -1e9;
}

final class EWComponent {
    public EmconState emconState = EmconState.EMCON_OFF;
    public double esDetectionStrength = 0.5;
    public JamMode jamMode = JamMode.NONE;
    public String eccmManual = "auto";
    public EccmMode eccmCurrent = EccmMode.OFF;
    public double eccmEffectiveness = 0.0;
    public double eccmLastSwitchTimeS = -1e9;
    public String coopRoleManual = "auto";
    public EwCoopRole coopRoleCurrent = EwCoopRole.SUPPORT;
    public double coopSyncScore = 0.0;
    public double coopRoleLastSwitchTimeS = -1e9;
    public double jamPowerScore = 0.0;
    public double jamBandwidthScore = 0.0;
    public double deceptionCapabilityScore = 0.0;
    public double intrusionCapabilityScore = 0.0;
    public double probingCapabilityScore = 0.0;
    public double epHardeningScore = 0.5;
    public double antiDeceptionScore = 0.5;
}

final class NetworkComponent {
    public String networkMembership = "default";
    public String datalinkBand = "L-BAND";
    public int messageLatencyMs = 120;
    public double dropoutProbability = 0.05;
    public double relayDependencyScore = 0.2;
    public boolean remoteCueEligibility = true;
    public String fusionAuthority = "LOCAL_ONLY";
    public double trustIntegrity = 1.0;
    public double probeSuspicion = 0.0;
    public double intrusionPressure = 0.0;
    public String dominantIntruderEntityId = "";
    public double lastProbeEventTimeS = -1e9;
    public double lastIntrusionEventTimeS = -1e9;
    public String intrusionStage = "CLEAR";
    public double lastIntrusionStageEventTimeS = -1e9;
    public Map<String, Double> senderTrustByEntity = new HashMap<>();
    public Map<String, Double> senderSuspicionByEntity = new HashMap<>();
    public boolean quarantineRemoteCue = false;
    public double quarantineUntilS = -1e9;
}

final class WeaponComponent {
    public String weaponType = "BVR_MISSILE";
    public SeekerType seekerType = SeekerType.ACTIVE_RADAR;
    public double launchTrackQualityMin = 0.72;
    public boolean midcourseSupportRequired = true;
    public double seekerAntiJamScore = 0.55;
    public boolean homeOnJamCapable = false;
    public int missilesAvailable = 2;
}

final class DoctrineComponent {
    public String profile = "balanced";
    public double commitThreshold = 0.55;
    public double abortThreshold = 0.35;
    public String ewProfileManual = "auto";
    public String ewProfileCurrent = "BALANCED";
    public String ewRoeManual = "auto";
    public String ewRoeCurrent = "BALANCED";
    public double ewProfileLastSwitchTimeS = -1e9;
}
