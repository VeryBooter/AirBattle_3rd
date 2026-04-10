/*
 * EN: Mutable runtime world/entity state containers used by the simulation engine.
 * 中文：仿真引擎使用的全局与实体可变运行时状态容器。
 */
package airbattle.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Entity {
    public String entityId;
    public String sideId;
    public String category;
    public boolean alive = true;
    public boolean flightModelEnabled = false;
    public boolean attitudeInitialized = false;
    public double throttleCommand = 0.5;
    public double turnRateCommandDegPerS = 0.0;
    public double climbRateCommandMps = 0.0;
    public double minSpeedMps = 180.0;
    public double maxSpeedMps = 420.0;
    public double maxTurnRateDegPerS = 28.0;
    public double maxClimbRateMps = 70.0;
    public double maxDescentRateMps = 85.0;
    public double maxVerticalAccelMps2 = 26.0;
    public double maxGLoad = 8.0;
    public double cornerSpeedMps = 280.0;
    public double cornerSpeedSpreadMps = 150.0;
    public double inducedDragScale = 0.12;
    public double lastActualTurnRateDegPerS = 0.0;
    public double lastTurnEnvelope = 1.0;
    public double lastNormalLoadG = 1.0;
    public double lastThrottleActual = 0.5;
    public double lastMachGAuthority = 1.0;
    public double lastRollRateDegPerS = 0.0;
    public double lastPitchRateDegPerS = 0.0;
    public double lastYawRateDegPerS = 0.0;
    public double lastAileronCommand = 0.0;
    public double lastElevatorCommand = 0.0;
    public double lastRudderCommand = 0.0;
    public double lastAngleOfAttackDeg = 0.0;
    public double lastSideslipDeg = 0.0;
    public double lastSpecificExcessAccelMps2 = 0.0;
    public double lastAirDensityRatio = 1.0;
    public double lastBankAngleDeg = 0.0;
    public double lastMach = 0.0;
    public double lastStallFactor = 1.0;
    public double engineAccelMps2 = 45.0;
    public double dragCoeff = 0.06;
    public TransformComponent transform;
    public KinematicsComponent kinematics;
    public SignatureComponent signature = new SignatureComponent();
    public EmissionComponent emission = new EmissionComponent();
    public RadarSensorComponent radarSensor;
    public PassiveSensorComponent passiveSensor;
    public EWComponent ew = new EWComponent();
    public NetworkComponent network;
    public WeaponComponent weapon;
    public DoctrineComponent doctrine = new DoctrineComponent();
    public TrackManagerComponent trackManager = new TrackManagerComponent();
}

final class NetworkTrackMessage {
    public String senderEntityId;
    public String receiverEntityId;
    public double sentTimeS;
    public double deliveryTimeS;
    public Track trackSnapshot;
}

final class EnvironmentState {
    public double clutterSeverity = 0.15;
    public double weatherLoss = 0.05;
    public double terrainMaskLoss = 0.0;
}

final class SimulationState {
    public Map<String, Entity> entities = new HashMap<>();
    public double simulationTimeS = 0.0;
    public List<MissileState> missiles = new ArrayList<>();
    public List<NetworkTrackMessage> networkQueue = new ArrayList<>();
    public List<EventLogRecord> eventLog = new ArrayList<>();
    public List<LocalSuperioritySnapshot> superiority = new ArrayList<>();
    public EnvironmentState environment = new EnvironmentState();
}
