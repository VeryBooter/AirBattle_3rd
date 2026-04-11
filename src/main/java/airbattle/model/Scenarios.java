/*
 * EN: Scenario factory definitions and registry for deterministic simulation setups.
 * 中文：场景工厂与注册表，提供可复现实验/对战初始态。
 */
package airbattle.model;

import airbattle.Math3D.Vec3;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.TreeMap;

final class Scenarios {
    private Scenarios() {}
    private static final Path CLEAN_INTERCEPT_EXTERNAL_PATH = Path.of("configs/scenarios/clean_intercept.properties");

    static final class ScenarioMeta {
        final String key;
        final String titleEn;
        final String titleZh;
        final String briefEn;
        final String briefZh;
        final String recommendedSide;
        final int difficulty;
        final double defaultDurationS;
        final MissionScoring.Preset missionPreset;
        final List<String> tags;

        ScenarioMeta(
                String key,
                String titleEn,
                String titleZh,
                String briefEn,
                String briefZh,
                String recommendedSide,
                int difficulty,
                double defaultDurationS,
                MissionScoring.Preset missionPreset,
                List<String> tags) {
            this.key = Objects.requireNonNull(key, "key");
            this.titleEn = Objects.requireNonNull(titleEn, "titleEn");
            this.titleZh = Objects.requireNonNull(titleZh, "titleZh");
            this.briefEn = Objects.requireNonNull(briefEn, "briefEn");
            this.briefZh = Objects.requireNonNull(briefZh, "briefZh");
            this.recommendedSide = Objects.requireNonNull(recommendedSide, "recommendedSide");
            this.difficulty = Math.max(1, Math.min(5, difficulty));
            this.defaultDurationS = Math.max(20.0, defaultDurationS);
            this.missionPreset = missionPreset == null ? MissionScoring.Preset.BALANCED : missionPreset;
            this.tags = tags == null ? List.of() : List.copyOf(tags);
        }
    }

    private record ScenarioDefinition(ScenarioMeta meta, ScenarioBuilder builder) {}

    private static Entity fighter(String entityId, String sideId, double x, double y, double vx, double vy) {
        Entity e = new Entity();
        e.entityId = entityId;
        e.sideId = sideId;
        e.category = "aircraft";
        e.transform = new TransformComponent(new Vec3(x, y, 9000.0));
        e.kinematics = new KinematicsComponent(new Vec3(vx, vy, 0.0));
        e.signature = new SignatureComponent();
        e.signature.rcsFront = 0.55;
        e.signature.rcsSide = 0.7;
        e.signature.rcsRear = 0.45;
        e.signature.rfEmissionVisibility = 0.6;
        e.signature.commsEmissionVisibility = 0.5;
        e.radarSensor = new RadarSensorComponent();
        e.radarSensor.mode = RadarMode.SEARCH;
        e.passiveSensor = new PassiveSensorComponent();
        e.network = new NetworkComponent();
        e.network.networkMembership = "net-" + sideId;
        e.weapon = new WeaponComponent();
        e.doctrine = new DoctrineComponent();
        e.doctrine.profile = "balanced";
        e.doctrine.commitThreshold = 0.55;
        e.doctrine.abortThreshold = 0.30;
        return e;
    }

    private static Entity awacs(String entityId, String sideId, double x, double y, double vx, double vy) {
        Entity e = fighter(entityId, sideId, x, y, vx, vy);
        e.category = "awacs";
        e.radarSensor.mode = RadarMode.TWS;
        e.radarSensor.maxRangeScore = 1.0;
        e.weapon = null;
        e.network.fusionAuthority = "C2_FUSION";
        e.ew.emconState = EmconState.EMCON_REDUCED;
        return e;
    }

    private static void setAltitude(Entity entity, double altitudeM) {
        entity.transform.positionM = new Vec3(
                entity.transform.positionM.x(),
                entity.transform.positionM.y(),
                Math.max(0.0, altitudeM));
    }

    static List<Entity> cleanIntercept() {
        List<Entity> external = loadCleanInterceptExternal();
        if (external != null) {
            return external;
        }
        Entity blue = fighter("BLUE-1", "BLUE", -90000.0, 0.0, 300.0, 0.0);
        Entity red = fighter("RED-1", "RED", 90000.0, 0.0, -295.0, 0.0);
        red.network.networkMembership = "net-RED";
        List<Entity> out = new ArrayList<>();
        out.add(blue);
        out.add(red);
        return out;
    }

    private static List<Entity> loadCleanInterceptExternal() {
        if (!Files.isRegularFile(CLEAN_INTERCEPT_EXTERNAL_PATH)) {
            return null;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CLEAN_INTERCEPT_EXTERNAL_PATH)) {
            p.load(in);
        } catch (IOException ex) {
            return null;
        }
        String version = p.getProperty("schema.version", "").trim();
        if (!"1".equals(version)) {
            return null;
        }
        try {
            Entity blue = fighter(
                    "BLUE-1",
                    "BLUE",
                    requiredDouble(p, "blue.x"),
                    requiredDouble(p, "blue.y"),
                    requiredDouble(p, "blue.vx"),
                    requiredDouble(p, "blue.vy"));
            setAltitude(blue, requiredDouble(p, "blue.z"));

            Entity red = fighter(
                    "RED-1",
                    "RED",
                    requiredDouble(p, "red.x"),
                    requiredDouble(p, "red.y"),
                    requiredDouble(p, "red.vx"),
                    requiredDouble(p, "red.vy"));
            setAltitude(red, requiredDouble(p, "red.z"));
            red.network.networkMembership = "net-RED";

            List<Entity> out = new ArrayList<>();
            out.add(blue);
            out.add(red);
            return out;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static double requiredDouble(Properties p, String key) {
        String raw = p.getProperty(key);
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("missing key: " + key);
        }
        return Double.parseDouble(raw.trim());
    }

    static List<Entity> jammerEscort() {
        Entity shooter = fighter("BLUE-SHOOTER", "BLUE", -90000.0, -8000.0, 310.0, 30.0);
        Entity escort = fighter("BLUE-JAMMER", "BLUE", -86000.0, 1000.0, 305.0, 30.0);
        escort.weapon = null;
        escort.ew.jamMode = JamMode.ESCORT;
        escort.ew.jamPowerScore = 0.85;
        escort.ew.jamBandwidthScore = 0.8;
        escort.emission.jammerTransmitting = true;
        escort.emission.radarEmitting = false;
        escort.doctrine.profile = "jammer_escort";
        escort.doctrine.commitThreshold = 0.45;

        Entity defender = fighter("RED-DEFENDER", "RED", 60000.0, 3000.0, -300.0, -20.0);
        defender.radarSensor.mode = RadarMode.TRACK;

        List<Entity> out = new ArrayList<>();
        out.add(shooter);
        out.add(escort);
        out.add(defender);
        return out;
    }

    static List<Entity> networkDegradation() {
        Entity blueLead = fighter("BLUE-LEAD", "BLUE", -120000.0, 4000.0, 320.0, 0.0);
        Entity blueRelay = fighter("BLUE-RELAY", "BLUE", -140000.0, -3000.0, 300.0, 20.0);
        blueRelay.weapon = null;
        blueRelay.radarSensor.mode = RadarMode.TWS;
        blueRelay.network.messageLatencyMs = 260;
        blueRelay.network.dropoutProbability = 0.25;
        blueRelay.ew.emconState = EmconState.EMCON_REDUCED;
        blueLead.network.messageLatencyMs = 220;
        blueLead.network.dropoutProbability = 0.22;

        Entity red = fighter("RED-1", "RED", 95000.0, 2000.0, -300.0, 0.0);

        List<Entity> out = new ArrayList<>();
        out.add(blueLead);
        out.add(blueRelay);
        out.add(red);
        return out;
    }

    static List<Entity> multiSourceFusion() {
        Entity blueLead = fighter("BLUE-LEAD", "BLUE", -100000.0, 12000.0, 310.0, -40.0);
        Entity blueWing = fighter("BLUE-WING", "BLUE", -105000.0, -10000.0, 315.0, 35.0);
        Entity awacs = awacs("BLUE-AWACS", "BLUE", -160000.0, 0.0, 240.0, 0.0);

        Entity red = fighter("RED-1", "RED", 90000.0, 5000.0, -320.0, -15.0);
        Entity redJammer = fighter("RED-JAMMER", "RED", 88000.0, -5000.0, -305.0, 20.0);
        redJammer.weapon = null;
        redJammer.emission.jammerTransmitting = true;
        redJammer.ew.jamMode = JamMode.STANDOFF;
        redJammer.ew.jamPowerScore = 0.7;
        redJammer.ew.jamBandwidthScore = 0.7;

        List<Entity> out = new ArrayList<>();
        out.add(blueLead);
        out.add(blueWing);
        out.add(awacs);
        out.add(red);
        out.add(redJammer);
        return out;
    }

    static List<Entity> deceptionConfusion() {
        Entity blueLead = fighter("BLUE-LEAD", "BLUE", -76000.0, 3000.0, 315.0, 5.0);
        blueLead.radarSensor.mode = RadarMode.TRACK;
        blueLead.radarSensor.jamResistanceScore = 0.35;
        blueLead.ew.antiDeceptionScore = 0.35;

        Entity blueWing = fighter("BLUE-WING", "BLUE", -79000.0, -5000.0, 305.0, 8.0);
        blueWing.radarSensor.mode = RadarMode.SEARCH;
        blueWing.radarSensor.jamResistanceScore = 0.40;
        blueWing.ew.antiDeceptionScore = 0.40;

        Entity redDeceiver = fighter("RED-DECEIVER", "RED", 66000.0, 1500.0, -300.0, -6.0);
        redDeceiver.ew.jamMode = JamMode.SPOT;
        redDeceiver.emission.jammerTransmitting = true;
        redDeceiver.ew.jamPowerScore = 0.92;
        redDeceiver.ew.jamBandwidthScore = 0.90;
        redDeceiver.ew.deceptionCapabilityScore = 0.95;
        redDeceiver.weapon = null;

        Entity redWing = fighter("RED-WING", "RED", 62500.0, 5400.0, -298.0, -3.0);
        redWing.ew.jamMode = JamMode.FOLLOWER;
        redWing.emission.jammerTransmitting = true;
        redWing.ew.jamPowerScore = 0.70;
        redWing.ew.jamBandwidthScore = 0.65;
        redWing.ew.deceptionCapabilityScore = 0.75;

        List<Entity> out = new ArrayList<>();
        out.add(blueLead);
        out.add(blueWing);
        out.add(redDeceiver);
        out.add(redWing);
        return out;
    }

    static List<Entity> networkIntrusion() {
        Entity blueLead = fighter("BLUE-LEAD", "BLUE", -110000.0, 1000.0, 320.0, 0.0);
        blueLead.radarSensor.mode = RadarMode.TRACK;
        blueLead.network.messageLatencyMs = 180;
        blueLead.network.dropoutProbability = 0.08;
        blueLead.ew.epHardeningScore = 0.45;
        blueLead.ew.antiDeceptionScore = 0.45;

        Entity blueWing = fighter("BLUE-WING", "BLUE", -116000.0, -9000.0, 315.0, 20.0);
        blueWing.emission.radarEmitting = false;
        blueWing.radarSensor.mode = RadarMode.SEARCH;
        blueWing.network.messageLatencyMs = 220;
        blueWing.network.dropoutProbability = 0.10;
        blueWing.ew.epHardeningScore = 0.40;
        blueWing.ew.antiDeceptionScore = 0.42;

        Entity blueAwacs = awacs("BLUE-AWACS", "BLUE", -150000.0, 0.0, 230.0, 0.0);
        blueAwacs.network.messageLatencyMs = 260;
        blueAwacs.network.dropoutProbability = 0.12;
        blueAwacs.ew.epHardeningScore = 0.30;
        blueAwacs.ew.antiDeceptionScore = 0.30;

        Entity redTarget = fighter("RED-STRIKER", "RED", 85000.0, 4000.0, -305.0, -8.0);
        redTarget.network.networkMembership = "net-RED";

        Entity redIntruder = fighter("RED-INTRUDER", "RED", 52000.0, -25000.0, -290.0, 5.0);
        redIntruder.weapon = null;
        redIntruder.network.networkMembership = "net-RED";
        redIntruder.emission.jammerTransmitting = true;
        redIntruder.ew.jamMode = JamMode.STANDOFF;
        redIntruder.ew.jamPowerScore = 0.82;
        redIntruder.ew.jamBandwidthScore = 0.78;
        redIntruder.ew.intrusionCapabilityScore = 0.95;
        redIntruder.ew.probingCapabilityScore = 0.90;
        redIntruder.ew.deceptionCapabilityScore = 0.55;

        List<Entity> out = new ArrayList<>();
        out.add(blueLead);
        out.add(blueWing);
        out.add(blueAwacs);
        out.add(redTarget);
        out.add(redIntruder);
        return out;
    }

    static List<Entity> ewMultiVector() {
        Entity blueLead = fighter("BLUE-LEAD", "BLUE", -82000.0, 2500.0, 320.0, 0.0);
        blueLead.radarSensor.mode = RadarMode.TRACK;
        blueLead.network.messageLatencyMs = 170;
        blueLead.network.dropoutProbability = 0.07;
        blueLead.ew.epHardeningScore = 0.48;
        blueLead.ew.antiDeceptionScore = 0.46;

        Entity blueWing = fighter("BLUE-WING", "BLUE", -87000.0, -6000.0, 312.0, 14.0);
        blueWing.radarSensor.mode = RadarMode.SEARCH;
        blueWing.network.messageLatencyMs = 210;
        blueWing.network.dropoutProbability = 0.09;
        blueWing.ew.epHardeningScore = 0.42;
        blueWing.ew.antiDeceptionScore = 0.41;

        Entity blueAwacs = awacs("BLUE-AWACS", "BLUE", -134000.0, 0.0, 235.0, 0.0);
        blueAwacs.network.messageLatencyMs = 250;
        blueAwacs.network.dropoutProbability = 0.11;
        blueAwacs.ew.epHardeningScore = 0.33;
        blueAwacs.ew.antiDeceptionScore = 0.31;

        Entity redStriker = fighter("RED-STRIKER", "RED", 54000.0, 2800.0, -306.0, -6.0);
        redStriker.network.networkMembership = "net-RED";

        Entity redDeceiver = fighter("RED-DECEIVER", "RED", 48500.0, -3800.0, -297.0, -2.0);
        redDeceiver.weapon = null;
        redDeceiver.network.networkMembership = "net-RED";
        redDeceiver.emission.jammerTransmitting = true;
        redDeceiver.ew.jamMode = JamMode.SPOT;
        redDeceiver.ew.jamPowerScore = 0.86;
        redDeceiver.ew.jamBandwidthScore = 0.82;
        redDeceiver.ew.deceptionCapabilityScore = 0.90;

        Entity redIntruder = fighter("RED-INTRUDER", "RED", 41000.0, -22000.0, -288.0, 4.0);
        redIntruder.weapon = null;
        redIntruder.network.networkMembership = "net-RED";
        redIntruder.emission.jammerTransmitting = true;
        redIntruder.ew.jamMode = JamMode.STANDOFF;
        redIntruder.ew.jamPowerScore = 0.80;
        redIntruder.ew.jamBandwidthScore = 0.76;
        redIntruder.ew.deceptionCapabilityScore = 0.58;
        redIntruder.ew.intrusionCapabilityScore = 0.93;
        redIntruder.ew.probingCapabilityScore = 0.87;

        List<Entity> out = new ArrayList<>();
        out.add(blueLead);
        out.add(blueWing);
        out.add(blueAwacs);
        out.add(redStriker);
        out.add(redDeceiver);
        out.add(redIntruder);
        return out;
    }

    static List<Entity> clutterChallenge() {
        Entity blueLead = fighter("BLUE-LEAD", "BLUE", -78000.0, 6000.0, 300.0, -8.0);
        blueLead.radarSensor.mode = RadarMode.SEARCH;
        blueLead.radarSensor.maxRangeScore = 0.82;
        blueLead.radarSensor.jamResistanceScore = 0.38;
        setAltitude(blueLead, 6200.0);

        Entity blueWing = fighter("BLUE-WING", "BLUE", -82000.0, -9000.0, 296.0, 18.0);
        blueWing.radarSensor.mode = RadarMode.SEARCH;
        blueWing.radarSensor.maxRangeScore = 0.78;
        blueWing.radarSensor.jamResistanceScore = 0.34;
        setAltitude(blueWing, 5200.0);

        Entity redLow = fighter("RED-LOW", "RED", 68000.0, 1800.0, -292.0, 2.0);
        redLow.emission.radarEmitting = false;
        redLow.signature.rcsFront = 0.36;
        redLow.signature.rcsSide = 0.48;
        redLow.signature.rcsRear = 0.30;
        redLow.signature.rfEmissionVisibility = 0.28;
        setAltitude(redLow, 1200.0);

        Entity redJammer = fighter("RED-JAMMER", "RED", 64000.0, -8200.0, -280.0, 5.0);
        redJammer.weapon = null;
        redJammer.emission.jammerTransmitting = true;
        redJammer.ew.jamMode = JamMode.BARRAGE;
        redJammer.ew.jamPowerScore = 0.86;
        redJammer.ew.jamBandwidthScore = 0.90;
        setAltitude(redJammer, 1600.0);

        List<Entity> out = new ArrayList<>();
        out.add(blueLead);
        out.add(blueWing);
        out.add(redLow);
        out.add(redJammer);
        return out;
    }

    static List<Entity> passiveHunter() {
        Entity blueHunter = fighter("BLUE-HUNTER", "BLUE", -98000.0, -2500.0, 304.0, 10.0);
        blueHunter.emission.radarEmitting = false;
        blueHunter.ew.emconState = EmconState.EMCON_SILENT;
        blueHunter.doctrine.profile = "stealth_emcon";
        blueHunter.radarSensor.mode = RadarMode.SEARCH;

        Entity blueWing = fighter("BLUE-WING", "BLUE", -103000.0, -9800.0, 300.0, 18.0);
        blueWing.emission.radarEmitting = false;
        blueWing.ew.emconState = EmconState.EMCON_REDUCED;

        Entity blueAwacs = awacs("BLUE-AWACS", "BLUE", -150000.0, 0.0, 225.0, 0.0);
        blueAwacs.network.messageLatencyMs = 240;
        blueAwacs.network.dropoutProbability = 0.10;

        Entity redEmitter = fighter("RED-EMITTER", "RED", 78000.0, 3000.0, -300.0, -7.0);
        redEmitter.radarSensor.mode = RadarMode.TRACK;
        redEmitter.emission.radarEmitting = true;

        Entity redWing = fighter("RED-WING", "RED", 82000.0, -4200.0, -297.0, 4.0);

        List<Entity> out = new ArrayList<>();
        out.add(blueHunter);
        out.add(blueWing);
        out.add(blueAwacs);
        out.add(redEmitter);
        out.add(redWing);
        return out;
    }

    static List<Entity> homeOnJamTradeoff() {
        Entity blueShooter = fighter("BLUE-SHOOTER", "BLUE", -76000.0, 2500.0, 314.0, 0.0);
        blueShooter.radarSensor.mode = RadarMode.TRACK;

        Entity blueWing = fighter("BLUE-WING", "BLUE", -80000.0, -5000.0, 305.0, 8.0);

        Entity redJammer = fighter("RED-JAMMER", "RED", 60000.0, -800.0, -296.0, -2.0);
        redJammer.weapon = null;
        redJammer.emission.jammerTransmitting = true;
        redJammer.ew.jamMode = JamMode.SPOT;
        redJammer.ew.jamPowerScore = 0.93;
        redJammer.ew.jamBandwidthScore = 0.88;
        redJammer.signature.rfEmissionVisibility = 0.95;

        Entity redWing = fighter("RED-WING", "RED", 64000.0, 6500.0, -301.0, -6.0);
        redWing.radarSensor.mode = RadarMode.SEARCH;

        List<Entity> out = new ArrayList<>();
        out.add(blueShooter);
        out.add(blueWing);
        out.add(redJammer);
        out.add(redWing);
        return out;
    }

    static List<Entity> localSuperiorityWindow() {
        Entity blueLead = fighter("BLUE-LEAD", "BLUE", -110000.0, 5000.0, 318.0, 0.0);
        blueLead.radarSensor.mode = RadarMode.TRACK;

        Entity blueRelay = fighter("BLUE-RELAY", "BLUE", -132000.0, -12000.0, 292.0, 18.0);
        blueRelay.weapon = null;
        blueRelay.radarSensor.mode = RadarMode.TWS;
        blueRelay.network.messageLatencyMs = 180;
        blueRelay.network.dropoutProbability = 0.07;

        Entity blueAwacs = awacs("BLUE-AWACS", "BLUE", -168000.0, 1000.0, 232.0, 0.0);
        blueAwacs.network.messageLatencyMs = 220;
        blueAwacs.network.dropoutProbability = 0.08;

        Entity redLead = fighter("RED-LEAD", "RED", 86000.0, 4500.0, -308.0, -6.0);
        redLead.radarSensor.mode = RadarMode.TRACK;

        Entity redJammer = fighter("RED-JAMMER", "RED", 70000.0, -6000.0, -286.0, 3.0);
        redJammer.weapon = null;
        redJammer.emission.jammerTransmitting = true;
        redJammer.ew.jamMode = JamMode.STANDOFF;
        redJammer.ew.jamPowerScore = 0.84;
        redJammer.ew.jamBandwidthScore = 0.80;

        Entity redIntruder = fighter("RED-INTRUDER", "RED", 58000.0, -26000.0, -282.0, 6.0);
        redIntruder.weapon = null;
        redIntruder.emission.jammerTransmitting = true;
        redIntruder.ew.jamMode = JamMode.FOLLOWER;
        redIntruder.ew.jamPowerScore = 0.76;
        redIntruder.ew.jamBandwidthScore = 0.72;
        redIntruder.ew.intrusionCapabilityScore = 0.90;
        redIntruder.ew.probingCapabilityScore = 0.85;

        List<Entity> out = new ArrayList<>();
        out.add(blueLead);
        out.add(blueRelay);
        out.add(blueAwacs);
        out.add(redLead);
        out.add(redJammer);
        out.add(redIntruder);
        return out;
    }

    static List<Entity> lostPictureRecovery() {
        Entity blueLead = fighter("BLUE-LEAD", "BLUE", -86000.0, 4200.0, 310.0, 2.0);
        blueLead.radarSensor.mode = RadarMode.TRACK;
        blueLead.network.messageLatencyMs = 240;
        blueLead.network.dropoutProbability = 0.20;

        Entity blueWing = fighter("BLUE-WING", "BLUE", -91000.0, -7600.0, 304.0, 12.0);
        blueWing.radarSensor.mode = RadarMode.SEARCH;
        blueWing.network.messageLatencyMs = 250;
        blueWing.network.dropoutProbability = 0.23;

        Entity blueAwacs = awacs("BLUE-AWACS", "BLUE", -150000.0, -1500.0, 225.0, 0.0);
        blueAwacs.network.messageLatencyMs = 300;
        blueAwacs.network.dropoutProbability = 0.28;

        Entity redStriker = fighter("RED-STRIKER", "RED", 62000.0, 3400.0, -300.0, -4.0);
        redStriker.radarSensor.mode = RadarMode.TRACK;

        Entity redDeceiver = fighter("RED-DECEIVER", "RED", 54000.0, -4200.0, -292.0, -2.0);
        redDeceiver.weapon = null;
        redDeceiver.emission.jammerTransmitting = true;
        redDeceiver.ew.jamMode = JamMode.SPOT;
        redDeceiver.ew.jamPowerScore = 0.90;
        redDeceiver.ew.jamBandwidthScore = 0.86;
        redDeceiver.ew.deceptionCapabilityScore = 0.92;

        List<Entity> out = new ArrayList<>();
        out.add(blueLead);
        out.add(blueWing);
        out.add(blueAwacs);
        out.add(redStriker);
        out.add(redDeceiver);
        return out;
    }

    private static final Map<String, ScenarioDefinition> DEFINITIONS = new TreeMap<>();
    public static final Map<String, ScenarioBuilder> SCENARIOS = new TreeMap<>();

    static {
        register(
                new ScenarioMeta(
                        "clean_intercept",
                        "Clean Intercept",
                        "标准拦截",
                        "Minimal-noise 1v1 intercept baseline for track and missile support chain validation.",
                        "低干扰 1v1 基线拦截，用于验证航迹与导弹支持链。",
                        "BLUE",
                        1,
                        40.0,
                        MissionScoring.Preset.INTERCEPT_WINDOW,
                        List.of("baseline", "bvr", "track_gate")),
                Scenarios::cleanIntercept);

        register(
                new ScenarioMeta(
                        "jammer_escort",
                        "Jammer Escort",
                        "电子护航",
                        "Shooter + jammer package attempts to open a temporary support window under EW pressure.",
                        "射手+干扰机编队在电磁压制下争夺短暂攻击窗口。",
                        "BLUE",
                        2,
                        50.0,
                        MissionScoring.Preset.EW_ESCORT,
                        List.of("ew", "escort", "emission_tradeoff")),
                Scenarios::jammerEscort);

        register(
                new ScenarioMeta(
                        "network_degradation",
                        "Network Degradation",
                        "链路退化",
                        "Latency and dropout challenge remote cueing, increasing stale tracks and support risk.",
                        "延迟与丢包削弱远程引导，导致航迹变陈旧、支持链更脆弱。",
                        "BLUE",
                        2,
                        55.0,
                        MissionScoring.Preset.NETWORK_CONTEST,
                        List.of("network", "staleness", "support_chain")),
                Scenarios::networkDegradation);

        register(
                new ScenarioMeta(
                        "multi_source_fusion",
                        "Multi-Source Fusion",
                        "多源融合",
                        "AWACS + fighters fuse radar/passive/remote sources to stabilize picture quality.",
                        "预警机与战机融合雷达/被动/远程来源，提升态势图稳定性。",
                        "BLUE",
                        3,
                        55.0,
                        MissionScoring.Preset.FUSION_SUPERIORITY,
                        List.of("fusion", "awacs", "remote_cueing")),
                Scenarios::multiSourceFusion);

        register(
                new ScenarioMeta(
                        "deception_confusion",
                        "Deception Confusion",
                        "诱骗混淆",
                        "False targets and track-confusion pressure force provenance-aware tracking decisions.",
                        "假目标与航迹混淆压力迫使玩家依赖来源可信度管理。",
                        "BLUE",
                        3,
                        55.0,
                        MissionScoring.Preset.BALANCED,
                        List.of("ew", "deception", "track_quality")),
                Scenarios::deceptionConfusion);

        register(
                new ScenarioMeta(
                        "network_intrusion",
                        "Network Intrusion",
                        "网络入侵",
                        "Probing and trust attacks contest datalink integrity and remote-track reliability.",
                        "探测与信任攻击争夺数据链完整性与远程航迹可信度。",
                        "BLUE",
                        4,
                        60.0,
                        MissionScoring.Preset.NETWORK_CONTEST,
                        List.of("network", "intrusion", "trust")),
                Scenarios::networkIntrusion);

        register(
                new ScenarioMeta(
                        "ew_multi_vector",
                        "EW Multi-Vector",
                        "多向电磁对抗",
                        "Deception + intrusion + standoff jamming arrive together as a coordinated package.",
                        "诱骗、入侵、远距压制协同出现，形成组合电磁攻势。",
                        "BLUE",
                        4,
                        65.0,
                        MissionScoring.Preset.BALANCED,
                        List.of("ew", "combined_arms", "coop_roles")),
                Scenarios::ewMultiVector);

        register(
                new ScenarioMeta(
                        "clutter_challenge",
                        "Clutter Challenge",
                        "杂波挑战",
                        "Low-altitude/low-RCS contacts under barrage jamming demand careful verification before shooting.",
                        "低空低 RCS 目标叠加宽域干扰，要求先稳态势再开火。",
                        "BLUE",
                        3,
                        55.0,
                        MissionScoring.Preset.BALANCED,
                        List.of("clutter", "uncertainty", "bvr")),
                Scenarios::clutterChallenge);

        register(
                new ScenarioMeta(
                        "passive_hunter",
                        "Passive Hunter",
                        "被动猎手",
                        "Silent hunters rely on passive/offboard cueing to preserve concealment and still prosecute.",
                        "静默编队依赖被动与外部引导，在低暴露下完成截获。",
                        "BLUE",
                        3,
                        60.0,
                        MissionScoring.Preset.FUSION_SUPERIORITY,
                        List.of("passive", "emcon", "cueing")),
                Scenarios::passiveHunter);

        register(
                new ScenarioMeta(
                        "home_on_jam_tradeoff",
                        "Home-on-Jam Tradeoff",
                        "反辐射权衡",
                        "Strong jamming protects tracks but dramatically raises emitter exposure and targeting risk.",
                        "强干扰能压制跟踪，但会显著提高发射源暴露与被攻击风险。",
                        "BLUE",
                        3,
                        55.0,
                        MissionScoring.Preset.EW_ESCORT,
                        List.of("ew", "jamming", "exposure")),
                Scenarios::homeOnJamTradeoff);

        register(
                new ScenarioMeta(
                        "local_superiority_window",
                        "Local Superiority Window",
                        "局部优势窗口",
                        "Both sides jockey for brief readiness spikes; timing the commit matters more than raw count.",
                        "双方争夺短时态势优势，关键在于窗口时机而非总兵力。",
                        "BLUE",
                        4,
                        70.0,
                        MissionScoring.Preset.FUSION_SUPERIORITY,
                        List.of("local_advantage", "timing", "commit_abort")),
                Scenarios::localSuperiorityWindow);

        register(
                new ScenarioMeta(
                        "lost_picture_recovery",
                        "Lost Picture Recovery",
                        "态势崩塌与重建",
                        "Tracking picture degrades under deception/network stress, then must be rebuilt before recommit.",
                        "在诱骗与链路压力下态势图崩塌，需先重建再重新投入。",
                        "BLUE",
                        4,
                        70.0,
                        MissionScoring.Preset.NETWORK_CONTEST,
                        List.of("recovery", "staleness", "deception")),
                Scenarios::lostPictureRecovery);
    }

    private static void register(ScenarioMeta meta, ScenarioBuilder builder) {
        ScenarioDefinition definition = new ScenarioDefinition(meta, builder);
        DEFINITIONS.put(meta.key, definition);
        SCENARIOS.put(meta.key, builder);
    }

    static ScenarioMeta metadata(String name) {
        if (name == null) {
            return null;
        }
        ScenarioDefinition definition = DEFINITIONS.get(name.toLowerCase(Locale.ROOT));
        return definition == null ? null : definition.meta();
    }

    static MissionScoring.Preset missionPresetForScenario(String scenario) {
        ScenarioMeta meta = metadata(scenario);
        return meta == null ? MissionScoring.Preset.BALANCED : meta.missionPreset;
    }

    static double defaultDurationForScenario(String scenario) {
        ScenarioMeta meta = metadata(scenario);
        return meta == null ? 35.0 : meta.defaultDurationS;
    }

    static List<ScenarioMeta> listScenarioMetadata() {
        List<ScenarioMeta> out = new ArrayList<>();
        for (ScenarioDefinition definition : DEFINITIONS.values()) {
            out.add(definition.meta());
        }
        return out;
    }

    public static List<Entity> buildScenario(String name) {
        ScenarioBuilder builder = SCENARIOS.get(name);
        if (builder == null) {
            throw new IllegalArgumentException("Unknown scenario: " + name + ", valid: " + String.join(", ", SCENARIOS.keySet()));
        }
        return builder.build();
    }

    public static List<String> listScenarioNames() {
        return new ArrayList<>(SCENARIOS.keySet());
    }

    @FunctionalInterface
    interface ScenarioBuilder {
        List<Entity> build();
    }
}
