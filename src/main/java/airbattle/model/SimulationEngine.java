/*
 * EN: Core fixed-tick simulation engine (kinematics, sensing, tracks, network, doctrine, weapons).
 * 中文：固定步长仿真核心引擎（运动学、探测、航迹、网络、条令与武器管线）。
 */
package airbattle.model;

import static airbattle.Math3D.add;
import static airbattle.Math3D.clamp;
import static airbattle.Math3D.scale;

import airbattle.Config;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

final class SimulationEngine {
    private final Config config;
    private final Random rng;
    private final SimulationState state;

    public SimulationEngine(Config config, List<Entity> entities, long seed) {
        this.config = config;
        this.rng = new Random(seed);
        this.state = new SimulationState();
        for (Entity e : entities) {
            this.state.entities.put(e.entityId, e);
        }
    }

    public SimulationState getState() {
        return state;
    }

    public void step() {
        integrateKinematics();
        applyCooperativeEwCoordination();
        Sensors.updateExposure(state, config);

        Map<String, List<Measurement>> radarMap = Sensors.radarMeasurements(state, config, rng);
        Map<String, List<Measurement>> passiveMap = Sensors.passiveMeasurements(state, config, rng);
        EwOps.applyRadarDeceptionAndConfusion(state, radarMap, config, rng);
        processMeasurements(radarMap);
        processMeasurements(passiveMap);

        EwOps.updateNetworkIntrusionAndProbing(state, config, rng);
        NetworkOps.publishTracks(state, config, rng);
        NetworkOps.deliverTracks(state, config, rng);
        ageAndLogTracks();

        updateLocalSuperiority();
        applyDoctrineBehavior();
        Weapons.tryLaunchMissiles(state, config);
        Weapons.updateMissiles(state, config, rng);

        state.simulationTimeS += config.dt();
    }

    public SimulationState run(double durationS) {
        int steps = (int) (durationS / config.dt());
        for (int i = 0; i < steps; i++) {
            step();
        }
        return state;
    }

    private void integrateKinematics() {
        double dt = config.dt();
        for (Entity entity : state.entities.values()) {
            if (!entity.alive) {
                continue;
            }
            if (entity.flightModelEnabled && ("aircraft".equals(entity.category) || "awacs".equals(entity.category))) {
                integrateSimpleFlightModel(entity, dt);
                continue;
            }
            entity.kinematics.velocityMps = add(entity.kinematics.velocityMps, scale(entity.kinematics.accelerationMps2, dt));
            entity.transform.positionM = add(entity.transform.positionM, scale(entity.kinematics.velocityMps, dt));
        }
    }

    private void integrateSimpleFlightModel(Entity entity, double dt) {
        final double gravityMps2 = 9.81;
        airbattle.Math3D.Vec3 velocityWorld = entity.kinematics.velocityMps;
        double vx = velocityWorld.x();
        double vy = velocityWorld.y();
        double vz = velocityWorld.z();

        double planarSpeed = Math.hypot(vx, vy);
        if (planarSpeed < 1.0) {
            planarSpeed = 260.0;
            velocityWorld = new airbattle.Math3D.Vec3(planarSpeed, 0.0, vz);
            vx = velocityWorld.x();
            vy = velocityWorld.y();
            vz = velocityWorld.z();
        }
        double speedBefore = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (speedBefore < 60.0) {
            speedBefore = 60.0;
        }
        double velocityHeadingDeg = Math.toDegrees(Math.atan2(vy, vx));
        double flightPathPitchDeg = Math.toDegrees(Math.atan2(vz, Math.max(60.0, planarSpeed)));
        if (!entity.attitudeInitialized) {
            entity.transform.yawDeg = velocityHeadingDeg;
            entity.transform.pitchDeg = flightPathPitchDeg;
            entity.transform.rollDeg = entity.lastBankAngleDeg;
            entity.attitudeInitialized = true;
        }
        double yawDeg = entity.transform.yawDeg;
        double pitchDeg = entity.transform.pitchDeg;
        double rollDeg = entity.transform.rollDeg;

        airbattle.Math3D.Vec3 velocityBody = worldToBody(velocityWorld, yawDeg, pitchDeg, rollDeg);
        double speed = Math.max(60.0, Math.sqrt(
                velocityBody.x() * velocityBody.x()
                        + velocityBody.y() * velocityBody.y()
                        + velocityBody.z() * velocityBody.z()));
        double alphaRad = Math.atan2(velocityBody.z(), Math.max(60.0, velocityBody.x()));
        double betaRad = Math.atan2(
                velocityBody.y(),
                Math.max(40.0, Math.sqrt(velocityBody.x() * velocityBody.x() + velocityBody.z() * velocityBody.z())));
        double alphaDeg = Math.toDegrees(alphaRad);
        double betaDeg = Math.toDegrees(betaRad);

        double altitudeM = Math.max(0.0, entity.transform.positionM.z());
        double densityRatio = Math.exp(-altitudeM / Math.max(1000.0, config.flight.airDensityScaleHeightM()));
        densityRatio = clamp(densityRatio, config.flight.minDensityRatio(), 1.15);
        entity.lastAirDensityRatio = densityRatio;
        double mach = speed / Math.max(120.0, config.flight.speedOfSoundMps());
        entity.lastMach = mach;

        double stallOnsetSpeed = entity.minSpeedMps * config.flight.stallOnsetSpeedScale();
        double stallSpan = Math.max(18.0, entity.cornerSpeedMps - stallOnsetSpeed);
        double stallRaw = clamp((speed - stallOnsetSpeed) / stallSpan, 0.0, 1.0);
        double stallFactor = Math.pow(stallRaw, Math.max(0.0, config.flight.stallTurnAuthorityExponent()));
        entity.lastStallFactor = stallFactor;

        double commandedTurnDegPerS = clamp(
                entity.turnRateCommandDegPerS, -entity.maxTurnRateDegPerS, entity.maxTurnRateDegPerS);
        double speedOffset = Math.abs(speed - entity.cornerSpeedMps);
        double spread = Math.max(20.0, entity.cornerSpeedSpreadMps);
        double dynamicEnvelopeFloor = config.flight.envelopeFloor() * (0.35 + 0.65 * stallFactor);
        double turnEnvelope = (1.0 - speedOffset / spread)
                * Math.pow(densityRatio, config.flight.turnAuthorityDensityExponent())
                * (0.25 + 0.75 * stallFactor);
        turnEnvelope = clamp(
                turnEnvelope,
                dynamicEnvelopeFloor,
                1.0);
        double machGBlend = smoothstep(
                config.flight.highMachGLimitStart(), config.flight.highMachGLimitEnd(), mach);
        double machGFactor = 1.0 - (1.0 - config.flight.highMachMinGFactor()) * machGBlend;
        entity.lastMachGAuthority = machGFactor;
        double availableG = 1.0 + (Math.max(1.05, entity.maxGLoad) - 1.0) * turnEnvelope * machGFactor;
        double maxTurnRateByGDegPerS =
                Math.toDegrees(
                        gravityMps2
                                * Math.sqrt(Math.max(0.0, availableG * availableG - 1.0))
                                / Math.max(60.0, planarSpeed));
        double desiredTurnDegPerS = clamp(commandedTurnDegPerS, -maxTurnRateByGDegPerS, maxTurnRateByGDegPerS);
        double desiredBankDeg = Math.toDegrees(Math.atan(Math.toRadians(desiredTurnDegPerS) * planarSpeed / gravityMps2));
        double maxBankDegByG = Math.toDegrees(Math.acos(1.0 / Math.max(1.0, availableG)));
        desiredBankDeg = clamp(desiredBankDeg, -maxBankDegByG, maxBankDegByG);
        double throttleCommand = clamp(entity.throttleCommand);
        double throttleResponseAlpha = clamp(config.flight.throttleResponseRatePerS() * dt, 0.02, 1.0);
        entity.lastThrottleActual = clamp(
                entity.lastThrottleActual + (throttleCommand - entity.lastThrottleActual) * throttleResponseAlpha);
        double throttle = entity.lastThrottleActual;

        double speedRatioForVertical = clamp(speed / Math.max(120.0, entity.cornerSpeedMps), 0.45, 1.25);
        double climbLimit = entity.maxClimbRateMps
                * (0.50 + 0.50 * throttle)
                * Math.pow(densityRatio, 0.55)
                * speedRatioForVertical
                * (0.30 + 0.70 * stallFactor);
        double descentLimit = entity.maxDescentRateMps * (0.75 + 0.35 * speedRatioForVertical);
        double commandedClimbRate = clamp(entity.climbRateCommandMps, -descentLimit, climbLimit);
        double desiredPitchDeg = Math.toDegrees(Math.atan2(commandedClimbRate, Math.max(120.0, speed)));
        desiredPitchDeg = clamp(desiredPitchDeg, -config.flight.maxPitchDeg(), config.flight.maxPitchDeg());
        double maxRollRate = config.flight.rollRateLimitDegPerS() * (0.30 + 0.70 * stallFactor);
        double maxPitchRate = config.flight.pitchRateLimitDegPerS() * (0.30 + 0.70 * stallFactor);
        double maxYawRate = config.flight.yawRateLimitDegPerS() * (0.30 + 0.70 * stallFactor);
        double pDeg = entity.lastRollRateDegPerS;
        double qDeg = entity.lastPitchRateDegPerS;
        double rDeg = entity.lastYawRateDegPerS;
        double desiredYawRate = clamp(desiredTurnDegPerS, -maxYawRate, maxYawRate);

        double aileronCommand = clamp((desiredBankDeg - rollDeg) / 35.0 - 0.20 * pDeg / Math.max(1.0, maxRollRate), -1.0, 1.0);
        double elevatorCommand =
                clamp((desiredPitchDeg - pitchDeg) / 18.0 - 0.18 * qDeg / Math.max(1.0, maxPitchRate), -1.0, 1.0);
        double rudderCommand =
                clamp((desiredYawRate - rDeg) / Math.max(5.0, maxYawRate) - 0.40 * betaRad, -1.0, 1.0);
        entity.lastAileronCommand = aileronCommand;
        entity.lastElevatorCommand = elevatorCommand;
        entity.lastRudderCommand = rudderCommand;

        double ixx = config.flight.inertiaXxKgm2();
        double iyy = config.flight.inertiaYyKgm2();
        double izz = config.flight.inertiaZzKgm2();
        double p = Math.toRadians(pDeg);
        double q = Math.toRadians(qDeg);
        double r = Math.toRadians(rDeg);
        double rollMoment =
                config.flight.controlMomentRollNm() * aileronCommand - config.flight.momentDampingRollNms() * p;
        double pitchMoment = config.flight.controlMomentPitchNm() * elevatorCommand
                - config.flight.momentDampingPitchNms() * q
                - config.flight.alphaStabilityMomentNmPerRad() * alphaRad;
        double yawMoment = config.flight.controlMomentYawNm() * rudderCommand
                - config.flight.momentDampingYawNms() * r
                - config.flight.betaStabilityMomentNmPerRad() * betaRad;

        double pDot = (rollMoment + (iyy - izz) * q * r) / ixx;
        double qDot = (pitchMoment + (izz - ixx) * p * r) / iyy;
        double rDot = (yawMoment + (ixx - iyy) * p * q) / izz;
        p += pDot * dt;
        q += qDot * dt;
        r += rDot * dt;
        p = clamp(p, -Math.toRadians(maxRollRate), Math.toRadians(maxRollRate));
        q = clamp(q, -Math.toRadians(maxPitchRate), Math.toRadians(maxPitchRate));
        r = clamp(r, -Math.toRadians(maxYawRate), Math.toRadians(maxYawRate));
        entity.lastRollRateDegPerS = Math.toDegrees(p);
        entity.lastPitchRateDegPerS = Math.toDegrees(q);
        entity.lastYawRateDegPerS = Math.toDegrees(r);

        double rollRad = Math.toRadians(rollDeg);
        double pitchRad = Math.toRadians(pitchDeg);
        double tanPitch = Math.tan(pitchRad);
        double cosPitch = Math.max(0.15, Math.cos(pitchRad));
        double sinRoll = Math.sin(rollRad);
        double cosRoll = Math.cos(rollRad);
        double rollDot = p + tanPitch * (q * sinRoll + r * cosRoll);
        double pitchDot = q * cosRoll - r * sinRoll;
        double yawDot = (q * sinRoll + r * cosRoll) / cosPitch;
        rollRad += rollDot * dt;
        pitchRad += pitchDot * dt;
        double maxPitchRad = Math.toRadians(config.flight.maxPitchDeg());
        pitchRad = clamp(pitchRad, -maxPitchRad, maxPitchRad);
        double yawRad = Math.toRadians(yawDeg) + yawDot * dt;
        yawDeg = wrapDegrees(Math.toDegrees(yawRad));
        rollDeg = clamp(Math.toDegrees(rollRad), -89.0, 89.0);
        pitchDeg = Math.toDegrees(pitchRad);

        double bankRad = Math.toRadians(rollDeg);
        double cosBank = Math.max(0.10, Math.cos(bankRad));
        double targetNormalLoad = clamp(1.0 / cosBank, 1.0, availableG);
        double maxGStep = config.flight.gOnsetLimitPerS() * dt;
        double normalLoad = entity.lastNormalLoadG + clamp(targetNormalLoad - entity.lastNormalLoadG, -maxGStep, maxGStep);
        normalLoad = clamp(normalLoad, 1.0, availableG);
        entity.lastNormalLoadG = normalLoad;
        entity.lastActualTurnRateDegPerS = entity.lastYawRateDegPerS;
        entity.lastTurnEnvelope = turnEnvelope;
        entity.lastBankAngleDeg = rollDeg;

        double thrustFactor = 0.55 + 0.45 * Math.pow(densityRatio, config.flight.thrustAltitudeExponent());
        double thrustAccel = (0.08 + 0.92 * throttle) * entity.engineAccelMps2 * thrustFactor;
        double parasiticDrag = entity.dragCoeff * speed * 0.55
                + config.flight.parasiticDragQuadraticScale() * speed * speed;
        double loadExcess = Math.max(0.0, normalLoad - 1.0);
        double inducedDrag = config.flight.inducedDragFactor()
                * entity.inducedDragScale
                * loadExcess
                * loadExcess
                * (speed / Math.max(120.0, entity.cornerSpeedMps))
                * (entity.engineAccelMps2 * 0.22)
                / Math.max(0.55, densityRatio);
        inducedDrag *= 1.0 + config.flight.stallInducedDragScale() * (1.0 - stallFactor);
        double transonicBlend = smoothstep(config.flight.transonicMachStart(), config.flight.transonicMachEnd(), mach);
        double transonicDrag = config.flight.transonicDragScale()
                * transonicBlend
                * Math.pow(speed / Math.max(180.0, entity.cornerSpeedMps), 2.0)
                * entity.engineAccelMps2
                * 0.10;
        double aoaDrag = config.flight.aoaDragScale()
                * Math.abs(alphaDeg)
                / 20.0
                * entity.engineAccelMps2
                * 0.06;
        double sideslipDrag = config.flight.sideslipDragScale()
                * Math.abs(betaDeg)
                / 20.0
                * entity.engineAccelMps2
                * 0.06;

        double bodyAx = thrustAccel - parasiticDrag - inducedDrag - transonicDrag - aoaDrag - sideslipDrag;
        double bodyAy = gravityMps2
                * (config.flight.sideForceBetaScale() * (-betaRad)
                + config.flight.sideForceRudderScale() * rudderCommand);
        double climbCommandRatio = clamp(
                commandedClimbRate / Math.max(1.0, entity.maxClimbRateMps),
                -0.45,
                0.65);
        double liftAccel = normalLoad * gravityMps2 * (0.80 + 0.20 * stallFactor);
        double liftCommandBias = gravityMps2 * (0.55 * elevatorCommand + 0.45 * climbCommandRatio);
        double bodyAz = liftAccel + liftCommandBias;
        airbattle.Math3D.Vec3 bodyAccel = new airbattle.Math3D.Vec3(bodyAx, bodyAy, bodyAz);
        airbattle.Math3D.Vec3 worldAccelNoGravity = bodyToWorld(bodyAccel, yawDeg, pitchDeg, rollDeg);
        airbattle.Math3D.Vec3 worldAccel = new airbattle.Math3D.Vec3(
                worldAccelNoGravity.x(),
                worldAccelNoGravity.y(),
                worldAccelNoGravity.z() - gravityMps2);
        airbattle.Math3D.Vec3 newVelocity = add(velocityWorld, scale(worldAccel, dt));
        if (stallFactor < 0.45 && commandedClimbRate > 0.0) {
            double stallSink = config.flight.stallSinkRateMps() * (0.45 - stallFactor) / 0.45;
            newVelocity = new airbattle.Math3D.Vec3(newVelocity.x(), newVelocity.y(), newVelocity.z() - stallSink * dt);
        }
        double clampedVz = clamp(newVelocity.z(), -descentLimit * 1.25, climbLimit);
        newVelocity = new airbattle.Math3D.Vec3(newVelocity.x(), newVelocity.y(), clampedVz);
        double speedAfter = Math.sqrt(
                newVelocity.x() * newVelocity.x()
                        + newVelocity.y() * newVelocity.y()
                        + newVelocity.z() * newVelocity.z());
        if (speedAfter < entity.minSpeedMps) {
            double scaleUp = entity.minSpeedMps / Math.max(1e-3, speedAfter);
            newVelocity = scale(newVelocity, scaleUp);
            speedAfter = entity.minSpeedMps;
        } else if (speedAfter > entity.maxSpeedMps) {
            double scaleDown = entity.maxSpeedMps / Math.max(1e-3, speedAfter);
            newVelocity = scale(newVelocity, scaleDown);
            speedAfter = entity.maxSpeedMps;
        }
        entity.lastSpecificExcessAccelMps2 = (speedAfter - speedBefore) / Math.max(1e-3, dt);
        entity.kinematics.accelerationMps2 = worldAccel;
        entity.kinematics.velocityMps = newVelocity;
        entity.transform.yawDeg = yawDeg;
        entity.transform.pitchDeg = pitchDeg;
        entity.transform.rollDeg = rollDeg;
        entity.transform.positionM = add(entity.transform.positionM, scale(entity.kinematics.velocityMps, dt));
        airbattle.Math3D.Vec3 newVelocityBody = worldToBody(entity.kinematics.velocityMps, yawDeg, pitchDeg, rollDeg);
        double newAlpha = Math.toDegrees(Math.atan2(newVelocityBody.z(), Math.max(60.0, newVelocityBody.x())));
        double newBeta = Math.toDegrees(Math.atan2(
                newVelocityBody.y(),
                Math.max(40.0, Math.sqrt(newVelocityBody.x() * newVelocityBody.x() + newVelocityBody.z() * newVelocityBody.z()))));
        entity.lastAngleOfAttackDeg = clamp(newAlpha, -45.0, 45.0);
        entity.lastSideslipDeg = clamp(newBeta, -45.0, 45.0);
        entity.lastMach = speedAfter / Math.max(120.0, config.flight.speedOfSoundMps());
        if (entity.transform.positionM.z() < 0.0) {
            entity.transform.positionM = new airbattle.Math3D.Vec3(
                    entity.transform.positionM.x(), entity.transform.positionM.y(), 0.0);
            if (entity.kinematics.velocityMps.z() < 0.0) {
                entity.kinematics.velocityMps = new airbattle.Math3D.Vec3(
                        entity.kinematics.velocityMps.x(), entity.kinematics.velocityMps.y(), 0.0);
            }
        }
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        if (edge1 <= edge0) {
            return x >= edge1 ? 1.0 : 0.0;
        }
        double t = clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double wrapDegrees(double deg) {
        while (deg > 180.0) {
            deg -= 360.0;
        }
        while (deg < -180.0) {
            deg += 360.0;
        }
        return deg;
    }

    private static airbattle.Math3D.Vec3 bodyToWorld(
            airbattle.Math3D.Vec3 body, double yawDeg, double pitchDeg, double rollDeg) {
        double yaw = Math.toRadians(yawDeg);
        double pitch = Math.toRadians(pitchDeg);
        double roll = Math.toRadians(rollDeg);
        double cYaw = Math.cos(yaw);
        double sYaw = Math.sin(yaw);
        double cPitch = Math.cos(pitch);
        double sPitch = Math.sin(pitch);
        double cRoll = Math.cos(roll);
        double sRoll = Math.sin(roll);
        double r11 = cYaw * cPitch;
        double r12 = cYaw * sPitch * sRoll - sYaw * cRoll;
        double r13 = cYaw * sPitch * cRoll + sYaw * sRoll;
        double r21 = sYaw * cPitch;
        double r22 = sYaw * sPitch * sRoll + cYaw * cRoll;
        double r23 = sYaw * sPitch * cRoll - cYaw * sRoll;
        double r31 = -sPitch;
        double r32 = cPitch * sRoll;
        double r33 = cPitch * cRoll;
        return new airbattle.Math3D.Vec3(
                r11 * body.x() + r12 * body.y() + r13 * body.z(),
                r21 * body.x() + r22 * body.y() + r23 * body.z(),
                r31 * body.x() + r32 * body.y() + r33 * body.z());
    }

    private static airbattle.Math3D.Vec3 worldToBody(
            airbattle.Math3D.Vec3 world, double yawDeg, double pitchDeg, double rollDeg) {
        double yaw = Math.toRadians(yawDeg);
        double pitch = Math.toRadians(pitchDeg);
        double roll = Math.toRadians(rollDeg);
        double cYaw = Math.cos(yaw);
        double sYaw = Math.sin(yaw);
        double cPitch = Math.cos(pitch);
        double sPitch = Math.sin(pitch);
        double cRoll = Math.cos(roll);
        double sRoll = Math.sin(roll);
        double r11 = cYaw * cPitch;
        double r12 = cYaw * sPitch * sRoll - sYaw * cRoll;
        double r13 = cYaw * sPitch * cRoll + sYaw * sRoll;
        double r21 = sYaw * cPitch;
        double r22 = sYaw * sPitch * sRoll + cYaw * cRoll;
        double r23 = sYaw * sPitch * cRoll - cYaw * sRoll;
        double r31 = -sPitch;
        double r32 = cPitch * sRoll;
        double r33 = cPitch * cRoll;
        return new airbattle.Math3D.Vec3(
                r11 * world.x() + r21 * world.y() + r31 * world.z(),
                r12 * world.x() + r22 * world.y() + r32 * world.z(),
                r13 * world.x() + r23 * world.y() + r33 * world.z());
    }

    private void processMeasurements(Map<String, List<Measurement>> map) {
        for (Map.Entry<String, List<Measurement>> e : map.entrySet()) {
            Entity detector = state.entities.get(e.getKey());
            if (detector == null || !detector.alive) {
                continue;
            }
            for (Measurement m : e.getValue()) {
                boolean existed = detector.trackManager.tracksByTarget.containsKey(m.targetEntityId);
                Track t = Tracking.ingestMeasurement(detector.trackManager, detector.sideId, m, config);
                EventLogs.add(state, existed ? EventType.TRACK_UPDATE : EventType.TRACK_BIRTH, detector.entityId, t.trackId,
                        "target", t.targetEntityId, "source", m.sourceType.name(),
                        "quality", String.format("%.3f", t.trackQuality),
                        "fire_control", String.format("%.3f", t.fireControlQuality));
            }
        }
    }

    private void ageAndLogTracks() {
        for (Entity entity : state.entities.values()) {
            if (!entity.alive) {
                continue;
            }
            List<Track> removed = Tracking.ageTracks(entity.trackManager, state.simulationTimeS, config);
            for (Track t : removed) {
                EventLogs.add(state, EventType.TRACK_DROP, entity.entityId, t.trackId, "target", t.targetEntityId);
            }
        }
    }

    private Map<String, Double> sideMetrics(String sideId) {
        List<Entity> side = new ArrayList<>();
        List<Entity> enemy = new ArrayList<>();
        for (Entity e : state.entities.values()) {
            if (!e.alive) {
                continue;
            }
            if (e.sideId.equals(sideId)) {
                side.add(e);
            } else {
                enemy.add(e);
            }
        }
        Map<String, Double> m = new HashMap<>();
        if (side.isEmpty()) {
            return m;
        }

        Map<String, Track> bestTracks = new HashMap<>();
        for (Entity e : side) {
            for (Map.Entry<String, Track> entry : e.trackManager.tracksByTarget.entrySet()) {
                Entity target = state.entities.get(entry.getKey());
                if (target == null || !target.alive) {
                    continue;
                }
                Track cur = bestTracks.get(entry.getKey());
                if (cur == null || entry.getValue().trackQuality > cur.trackQuality) {
                    bestTracks.put(entry.getKey(), entry.getValue());
                }
            }
        }

        double trackSum = 0.0;
        double supportSum = 0.0;
        int supportN = 0;
        for (Track t : bestTracks.values()) {
            trackSum += t.trackQuality;
            if (t.state == TrackState.TRACK || t.state == TrackState.FIRE_CONTROL_TRACK) {
                supportSum += t.fireControlQuality;
                supportN += 1;
            }
        }
        double avgTrack = bestTracks.isEmpty() ? 0.0 : trackSum / bestTracks.size();
        double avgSupport = supportN == 0 ? 0.0 : supportSum / supportN;

        double netSum = 0.0;
        int netN = 0;
        double expSum = 0.0;
        double jamImposed = 0.0;
        int jamN = 0;
        double enemyJam = 0.0;
        for (Entity e : enemy) {
            if (e.emission.jammerTransmitting) {
                enemyJam += e.ew.jamPowerScore;
            }
        }
        for (Entity e : side) {
            expSum += e.emission.exposureScore;
            if (e.network != null) {
                netSum += (1.0 - e.network.dropoutProbability) * (0.55 + 0.45 * e.network.trustIntegrity);
                netN += 1;
            }
            if (e.emission.jammerTransmitting) {
                jamImposed += e.ew.jamPowerScore;
                jamN += 1;
            }
        }
        m.put("avg_track_quality", avgTrack);
        m.put("avg_support_quality", avgSupport);
        m.put("avg_network_integrity", netN == 0 ? 0.5 : netSum / netN);
        m.put("avg_exposure", side.isEmpty() ? 0.0 : expSum / side.size());
        m.put("avg_jam_imposed", jamN == 0 ? 0.0 : jamImposed / jamN);
        m.put("avg_jam_suffered", enemyJam * 0.2);
        m.put("node_survival", 1.0);
        return m;
    }

    private void updateLocalSuperiority() {
        TreeSet<String> sides = new TreeSet<>();
        for (Entity e : state.entities.values()) {
            if (!e.alive) {
                continue;
            }
            sides.add(e.sideId);
        }
        Map<String, Map<String, Double>> metrics = new HashMap<>();
        for (String side : sides) {
            metrics.put(side, sideMetrics(side));
        }
        for (String side : sides) {
            Map<String, Double> m = metrics.get(side);
            if (m == null || m.isEmpty()) {
                continue;
            }
            double enemyTrack = 0.0;
            double enemyJam = 0.0;
            for (String other : sides) {
                if (other.equals(side)) {
                    continue;
                }
                Map<String, Double> em = metrics.get(other);
                if (em == null) {
                    continue;
                }
                enemyTrack = Math.max(enemyTrack, em.getOrDefault("avg_track_quality", 0.0));
                enemyJam = Math.max(enemyJam, em.getOrDefault("avg_jam_imposed", 0.0));
            }
            double infoAdv = clamp(0.5 + (m.get("avg_track_quality") - enemyTrack) * 0.8);
            double spectrumAdv = clamp(0.5 + (m.get("avg_jam_imposed") - enemyJam - 0.3 * m.get("avg_exposure")) * 0.8);
            double readiness = clamp(0.35 * m.get("avg_track_quality")
                    + 0.25 * m.get("avg_support_quality")
                    + 0.2 * m.get("avg_network_integrity")
                    + 0.1 * infoAdv
                    + 0.1 * spectrumAdv);

            LocalSuperioritySnapshot snap = new LocalSuperioritySnapshot();
            snap.regionId = "global";
            snap.timestampS = state.simulationTimeS;
            snap.sideId = side;
            snap.avgTrackQuality = m.get("avg_track_quality");
            snap.avgNetworkIntegrity = m.get("avg_network_integrity");
            snap.avgOwnExposure = m.get("avg_exposure");
            snap.avgWeaponSupportQuality = m.get("avg_support_quality");
            snap.jammerPressureImposed = m.get("avg_jam_imposed");
            snap.jammerPressureSuffered = m.get("avg_jam_suffered");
            snap.keyNodeSurvivalScore = m.get("node_survival");
            snap.localInfoAdvantage = infoAdv;
            snap.localSpectrumAdvantage = spectrumAdv;
            snap.engagementReadiness = readiness;
            state.superiority.add(snap);
        }
    }

    private void applyCooperativeEwCoordination() {
        Map<String, List<Entity>> bySide = new HashMap<>();
        for (Entity entity : state.entities.values()) {
            if (!entity.alive) {
                continue;
            }
            bySide.computeIfAbsent(entity.sideId, key -> new ArrayList<>()).add(entity);
        }
        for (List<Entity> sideEntities : bySide.values()) {
            applySideCoopRoles(sideEntities);
        }
    }

    private void applySideCoopRoles(List<Entity> sideEntities) {
        if (sideEntities.isEmpty()) {
            return;
        }
        Entity bestScout = null;
        Entity bestJammer = null;
        Entity secondJammer = null;
        Entity bestDeceiver = null;
        Entity bestIntruder = null;
        double bestScoutScore = -1.0;
        double bestJammerScore = -1.0;
        double secondJammerScore = -1.0;
        double bestDeceiverScore = -1.0;
        double bestIntruderScore = -1.0;
        for (Entity entity : sideEntities) {
            double scoutScore = coopScoutScore(entity);
            if (scoutScore > bestScoutScore) {
                bestScoutScore = scoutScore;
                bestScout = entity;
            }
            double jammerScore = coopJammerScore(entity);
            if (jammerScore > bestJammerScore) {
                secondJammer = bestJammer;
                secondJammerScore = bestJammerScore;
                bestJammerScore = jammerScore;
                bestJammer = entity;
            } else if (jammerScore > secondJammerScore) {
                secondJammerScore = jammerScore;
                secondJammer = entity;
            }
            double deceiverScore = coopDeceiverScore(entity);
            if (deceiverScore > bestDeceiverScore) {
                bestDeceiverScore = deceiverScore;
                bestDeceiver = entity;
            }
            double intruderScore = coopIntruderScore(entity);
            if (intruderScore > bestIntruderScore) {
                bestIntruderScore = intruderScore;
                bestIntruder = entity;
            }
        }
        if (bestJammer != null
                && (bestJammer == bestIntruder || bestJammer == bestDeceiver)
                && secondJammer != null
                && secondJammerScore > 0.22) {
            bestJammer = secondJammer;
            bestJammerScore = secondJammerScore;
        }

        int scoutCount = 0;
        int jammerCount = 0;
        int deceptionCount = 0;
        int intrusionCount = 0;
        int shooterCount = 0;
        for (Entity entity : sideEntities) {
            EwCoopRole role = resolveCoopRole(
                    entity,
                    bestScout,
                    bestScoutScore,
                    bestJammer,
                    bestJammerScore,
                    bestDeceiver,
                    bestDeceiverScore,
                    bestIntruder,
                    bestIntruderScore);
            if (role != entity.ew.coopRoleCurrent) {
                double minHoldS = 2.8;
                String manual = entity.ew.coopRoleManual == null ? "auto" : entity.ew.coopRoleManual.trim();
                boolean isManual = !manual.isEmpty() && !"auto".equalsIgnoreCase(manual);
                if (!isManual && state.simulationTimeS - entity.ew.coopRoleLastSwitchTimeS < minHoldS) {
                    role = entity.ew.coopRoleCurrent;
                }
            }
            if (role != entity.ew.coopRoleCurrent) {
                EventLogs.add(
                        state,
                        EventType.EW_COOP_ROLE_ASSIGN,
                        entity.entityId,
                        entity.entityId,
                        "role_prev",
                        entity.ew.coopRoleCurrent.name(),
                        "role_new",
                        role.name(),
                        "manual",
                        entity.ew.coopRoleManual);
                entity.ew.coopRoleCurrent = role;
                entity.ew.coopRoleLastSwitchTimeS = state.simulationTimeS;
            }
            switch (entity.ew.coopRoleCurrent) {
                case ESM_SCOUT -> scoutCount += 1;
                case JAMMER_ESCORT -> jammerCount += 1;
                case DECEPTION_NODE -> deceptionCount += 1;
                case NET_ATTACK -> intrusionCount += 1;
                case SHOOTER -> shooterCount += 1;
                default -> {
                }
            }
        }

        double hasScout = scoutCount > 0 ? 1.0 : 0.0;
        double hasJammer = jammerCount > 0 ? 1.0 : 0.0;
        double hasDeception = deceptionCount > 0 ? 1.0 : 0.0;
        double hasIntrusion = intrusionCount > 0 ? 1.0 : 0.0;
        double hasShooter = shooterCount > 0 ? 1.0 : 0.0;
        double base = clamp(
                0.08
                        + 0.18 * hasScout
                        + 0.18 * hasJammer
                        + 0.14 * hasDeception
                        + 0.16 * hasIntrusion
                        + 0.14 * hasShooter);
        for (Entity entity : sideEntities) {
            double roleFactor = switch (entity.ew.coopRoleCurrent) {
                case ESM_SCOUT -> 0.28 + 0.28 * hasJammer + 0.18 * hasShooter;
                case JAMMER_ESCORT -> 0.30 + 0.30 * hasScout + 0.16 * hasDeception + 0.16 * hasShooter;
                case DECEPTION_NODE -> 0.32 + 0.20 * hasScout + 0.20 * hasIntrusion + 0.12 * hasJammer;
                case NET_ATTACK -> 0.34 + 0.24 * hasDeception + 0.18 * hasScout + 0.10 * hasJammer;
                case SHOOTER -> 0.30 + 0.30 * hasScout + 0.24 * hasJammer;
                case SUPPORT -> 0.12 + 0.12 * hasScout + 0.10 * hasJammer;
            };
            double connectivity = coopConnectivity(sideEntities, entity);
            entity.ew.coopSyncScore = clamp((0.45 * base + 0.55 * roleFactor) * (0.72 + 0.28 * connectivity));
        }
    }

    private EwCoopRole resolveCoopRole(
            Entity entity,
            Entity bestScout,
            double bestScoutScore,
            Entity bestJammer,
            double bestJammerScore,
            Entity bestDeceiver,
            double bestDeceiverScore,
            Entity bestIntruder,
            double bestIntruderScore) {
        String manual = entity.ew.coopRoleManual == null ? "auto" : entity.ew.coopRoleManual.trim();
        if (!manual.isEmpty() && !"auto".equalsIgnoreCase(manual)) {
            return EwOps.parseCoopRole(manual, EwCoopRole.SUPPORT);
        }
        if (entity == bestIntruder && bestIntruderScore > 0.26) {
            return EwCoopRole.NET_ATTACK;
        }
        if (entity == bestDeceiver && bestDeceiverScore > 0.30) {
            return EwCoopRole.DECEPTION_NODE;
        }
        if (entity == bestJammer && bestJammerScore > 0.28) {
            return EwCoopRole.JAMMER_ESCORT;
        }
        if (entity == bestScout && bestScoutScore > 0.28) {
            return EwCoopRole.ESM_SCOUT;
        }
        if (entity.weapon != null && entity.weapon.missilesAvailable > 0) {
            return EwCoopRole.SHOOTER;
        }
        return EwCoopRole.SUPPORT;
    }

    private static double coopScoutScore(Entity entity) {
        if (entity.passiveSensor == null || !entity.passiveSensor.enabled) {
            return 0.0;
        }
        double score = 0.35 * entity.passiveSensor.sensitivityScore
                + 0.25 * entity.ew.esDetectionStrength
                + 0.20 * entity.passiveSensor.emitterClassificationScore
                + 0.20 * entity.passiveSensor.geolocationSupportScore;
        if (!entity.emission.radarEmitting) {
            score += 0.10;
        }
        return clamp(score);
    }

    private static double coopJammerScore(Entity entity) {
        return clamp(entity.ew.jamPowerScore * (0.45 + 0.55 * entity.ew.jamBandwidthScore));
    }

    private static double coopDeceiverScore(Entity entity) {
        return clamp(entity.ew.deceptionCapabilityScore * (0.55 + 0.45 * entity.ew.jamBandwidthScore));
    }

    private static double coopIntruderScore(Entity entity) {
        return clamp(entity.ew.intrusionCapabilityScore * (0.58 + 0.42 * entity.ew.probingCapabilityScore));
    }

    private static double coopConnectivity(List<Entity> sideEntities, Entity entity) {
        int linked = 0;
        int total = 0;
        for (Entity other : sideEntities) {
            if (other.entityId.equals(entity.entityId)) {
                continue;
            }
            total += 1;
            double distM = airbattle.Math3D.distance(entity.transform.positionM, other.transform.positionM);
            if (distM <= 140_000.0) {
                linked += 1;
            }
        }
        if (total <= 0) {
            return 0.0;
        }
        return clamp((double) linked / total);
    }

    private void applyDoctrineBehavior() {
        Map<String, LocalSuperioritySnapshot> latest = new HashMap<>();
        int start = Math.max(0, state.superiority.size() - 8);
        for (int i = start; i < state.superiority.size(); i++) {
            LocalSuperioritySnapshot snap = state.superiority.get(i);
            latest.put(snap.sideId, snap);
        }
        for (Entity e : state.entities.values()) {
            if (!e.alive) {
                continue;
            }
            LocalSuperioritySnapshot snap = latest.get(e.sideId);
            if (snap == null) {
                continue;
            }
            if (snap.engagementReadiness >= e.doctrine.commitThreshold) {
                if (e.radarSensor != null) {
                    e.radarSensor.mode = RadarMode.TRACK;
                }
                e.emission.radarEmitting = true;
            } else if (snap.engagementReadiness <= e.doctrine.abortThreshold) {
                if (e.radarSensor != null) {
                    e.radarSensor.mode = RadarMode.SEARCH;
                }
                if (e.ew.emconState != EmconState.EMCON_SILENT) {
                    e.emission.radarEmitting = false;
                }
            }
            applyEwDoctrineProfile(e, snap);
            applyEccmPolicy(e, snap);
        }
    }

    private void applyEccmPolicy(Entity entity, LocalSuperioritySnapshot snap) {
        EccmMode mode = resolveEccmMode(entity, snap);
        if (mode != entity.ew.eccmCurrent) {
            double minHoldS = entity.ew.eccmCurrent == EccmMode.OFF ? 0.8 : 2.4;
            boolean urgentPromotion = mode == EccmMode.NETWORK_HARDEN || mode == EccmMode.BURN_THROUGH;
            if (!urgentPromotion && state.simulationTimeS - entity.ew.eccmLastSwitchTimeS < minHoldS) {
                mode = entity.ew.eccmCurrent;
            }
        }
        if (mode != entity.ew.eccmCurrent) {
            EventLogs.add(
                    state,
                    EventType.EW_ECCM_SWITCH,
                    entity.entityId,
                    entity.entityId,
                    "mode_prev",
                    entity.ew.eccmCurrent.name(),
                    "mode_new",
                    mode.name(),
                    "manual",
                    entity.ew.eccmManual,
                    "jam_suffered",
                    String.format("%.3f", snap.jammerPressureSuffered),
                    "stage",
                    entity.network == null ? "CLEAR" : entity.network.intrusionStage);
            entity.ew.eccmCurrent = mode;
            entity.ew.eccmLastSwitchTimeS = state.simulationTimeS;
        }
        double jamMitigation = EwOps.eccmJammingMitigation(entity, state.simulationTimeS);
        double deceptionMitigation = EwOps.eccmDeceptionMitigation(entity);
        double trustBoost = EwOps.eccmTrustBoost(entity);
        entity.ew.eccmEffectiveness = clamp(0.45 * jamMitigation + 0.30 * deceptionMitigation + 0.25 * trustBoost);
    }

    private void applyEwDoctrineProfile(Entity entity, LocalSuperioritySnapshot snap) {
        EwDoctrineProfile desiredProfile = resolveEwProfile(entity, snap);
        EwRoePolicy roe = resolveEwRoePolicy(entity, snap);
        EwDoctrineProfile profile = applyEwRoeGate(desiredProfile, roe);
        entity.doctrine.ewRoeCurrent = roe.name();
        if (!profile.name().equals(entity.doctrine.ewProfileCurrent)) {
            EventLogs.add(
                    state,
                    EventType.EW_PROFILE_SWITCH,
                    entity.entityId,
                    entity.entityId,
                    "profile_prev",
                    entity.doctrine.ewProfileCurrent,
                    "profile_new",
                    profile.name(),
                    "profile_desired",
                    desiredProfile.name(),
                    "roe",
                    roe.name(),
                    "manual",
                    entity.doctrine.ewProfileManual,
                    "trust",
                    String.format("%.3f", entity.network == null ? 1.0 : entity.network.trustIntegrity),
                    "stage",
                    entity.network == null ? "CLEAR" : entity.network.intrusionStage);
            entity.doctrine.ewProfileCurrent = profile.name();
            entity.doctrine.ewProfileLastSwitchTimeS = state.simulationTimeS;
        }

        switch (profile) {
            case BALANCED -> {
                if (entity.ew.emconState == EmconState.EMCON_SILENT) {
                    entity.ew.emconState = EmconState.EMCON_REDUCED;
                }
                entity.emission.datalinkTransmitting = true;
                if (entity.network != null) {
                    entity.network.remoteCueEligibility = true;
                }
                if (entity.ew.jamPowerScore > 0.2 && snap.localSpectrumAdvantage < 0.50) {
                    entity.emission.jammerTransmitting = true;
                    if (entity.ew.jamMode == JamMode.NONE) {
                        entity.ew.jamMode = JamMode.ESCORT;
                    }
                } else if (snap.localSpectrumAdvantage > 0.62) {
                    entity.emission.jammerTransmitting = false;
                    entity.ew.jamMode = JamMode.NONE;
                }
            }
            case AGGRESSIVE_SPECTRUM -> {
                entity.ew.emconState = EmconState.EMCON_OFF;
                entity.emission.datalinkTransmitting = true;
                entity.emission.radarEmitting = entity.radarSensor != null;
                if (entity.radarSensor != null) {
                    entity.radarSensor.mode = RadarMode.TRACK;
                }
                if (entity.ew.jamPowerScore > 0.1) {
                    entity.emission.jammerTransmitting = true;
                    entity.ew.jamMode = entity.weapon == null ? JamMode.BARRAGE : JamMode.ESCORT;
                }
                if (entity.network != null) {
                    entity.network.remoteCueEligibility = true;
                }
            }
            case STEALTH_EMCON -> {
                entity.ew.emconState = entity.emission.exposureScore > 0.72 ? EmconState.EMCON_SILENT : EmconState.EMCON_REDUCED;
                entity.emission.radarEmitting = false;
                if (entity.radarSensor != null) {
                    entity.radarSensor.mode = RadarMode.SEARCH;
                }
                entity.emission.jammerTransmitting = false;
                entity.ew.jamMode = JamMode.NONE;
                entity.emission.datalinkTransmitting = true;
                if (entity.network != null) {
                    entity.network.remoteCueEligibility = true;
                }
            }
            case DECEPTIVE_NET_ATTACK -> {
                entity.ew.emconState = EmconState.EMCON_REDUCED;
                entity.emission.datalinkTransmitting = true;
                entity.emission.radarEmitting = entity.radarSensor != null;
                if (entity.radarSensor != null) {
                    entity.radarSensor.mode = RadarMode.TWS;
                }
                if (entity.ew.jamPowerScore > 0.1 || entity.ew.deceptionCapabilityScore > 0.1) {
                    entity.emission.jammerTransmitting = true;
                    entity.ew.jamMode = entity.ew.deceptionCapabilityScore >= entity.ew.intrusionCapabilityScore
                            ? JamMode.SWEEP
                            : JamMode.FOLLOWER;
                }
                if (entity.network != null) {
                    entity.network.remoteCueEligibility = true;
                }
            }
            case HARDENED_RECOVERY -> {
                entity.ew.emconState = EmconState.EMCON_REDUCED;
                entity.emission.radarEmitting = false;
                if (entity.radarSensor != null) {
                    entity.radarSensor.mode = RadarMode.SEARCH;
                }
                entity.emission.jammerTransmitting = false;
                entity.ew.jamMode = JamMode.NONE;
                entity.emission.datalinkTransmitting = true;
                if (entity.network != null) {
                    entity.network.remoteCueEligibility = false;
                }
            }
        }
    }

    private EwDoctrineProfile resolveEwProfile(Entity entity, LocalSuperioritySnapshot snap) {
        String manual = entity.doctrine.ewProfileManual == null ? "auto" : entity.doctrine.ewProfileManual.trim();
        if (!manual.isEmpty() && !"auto".equalsIgnoreCase(manual)) {
            return parseEwProfile(manual, EwDoctrineProfile.BALANCED);
        }
        if (entity.network != null) {
            if ("COMPROMISED".equals(entity.network.intrusionStage) || entity.network.trustIntegrity < 0.56) {
                return EwDoctrineProfile.HARDENED_RECOVERY;
            }
            if ("CONTESTED".equals(entity.network.intrusionStage) && entity.ew.epHardeningScore < 0.55) {
                return EwDoctrineProfile.HARDENED_RECOVERY;
            }
        }
        if (entity.emission.exposureScore > 0.78 || snap.engagementReadiness <= entity.doctrine.abortThreshold + 0.05) {
            return EwDoctrineProfile.STEALTH_EMCON;
        }
        if (entity.ew.intrusionCapabilityScore > 0.45 && entity.ew.probingCapabilityScore > 0.35 && snap.localInfoAdvantage < 0.56) {
            return EwDoctrineProfile.DECEPTIVE_NET_ATTACK;
        }
        if (entity.ew.jamPowerScore > 0.40 && snap.localSpectrumAdvantage < 0.48) {
            return EwDoctrineProfile.AGGRESSIVE_SPECTRUM;
        }
        return EwDoctrineProfile.BALANCED;
    }

    private EwRoePolicy resolveEwRoePolicy(Entity entity, LocalSuperioritySnapshot snap) {
        String manual = entity.doctrine.ewRoeManual == null ? "auto" : entity.doctrine.ewRoeManual.trim();
        if (!manual.isEmpty() && !"auto".equalsIgnoreCase(manual)) {
            return parseEwRoePolicy(manual, EwRoePolicy.BALANCED);
        }
        if (entity.network != null) {
            if ("COMPROMISED".equals(entity.network.intrusionStage)
                    || entity.network.trustIntegrity < 0.58
                    || entity.network.probeSuspicion > 0.48) {
                return EwRoePolicy.DEFENSIVE;
            }
        }
        if (entity.emission.exposureScore > 0.82) {
            return EwRoePolicy.DEFENSIVE;
        }
        if (entity.ew.intrusionCapabilityScore > 0.50
                && entity.ew.probingCapabilityScore > 0.42
                && snap.localInfoAdvantage < 0.50
                && entity.emission.exposureScore < 0.60) {
            return EwRoePolicy.OFFENSIVE;
        }
        return EwRoePolicy.BALANCED;
    }

    static EwDoctrineProfile applyEwRoeGate(EwDoctrineProfile desired, EwRoePolicy roe) {
        if (desired == null || roe == null) {
            return EwDoctrineProfile.BALANCED;
        }
        return switch (roe) {
            case DEFENSIVE -> switch (desired) {
                case AGGRESSIVE_SPECTRUM, DECEPTIVE_NET_ATTACK -> EwDoctrineProfile.STEALTH_EMCON;
                default -> desired;
            };
            case BALANCED, OFFENSIVE -> desired;
        };
    }

    private static EwRoePolicy parseEwRoePolicy(String raw, EwRoePolicy fallback) {
        String normalized = raw.trim().toUpperCase().replace('-', '_');
        try {
            return EwRoePolicy.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private EccmMode resolveEccmMode(Entity entity, LocalSuperioritySnapshot snap) {
        String manual = entity.ew.eccmManual == null ? "auto" : entity.ew.eccmManual.trim();
        if (!manual.isEmpty() && !"auto".equalsIgnoreCase(manual)) {
            return EwOps.parseEccmMode(manual, EccmMode.OFF);
        }
        EccmMode current = entity.ew.eccmCurrent;
        if (entity.network != null) {
            if ("COMPROMISED".equals(entity.network.intrusionStage) || entity.network.trustIntegrity < 0.62) {
                return EccmMode.NETWORK_HARDEN;
            }
            if ("CONTESTED".equals(entity.network.intrusionStage)
                    || entity.network.probeSuspicion > 0.34
                    || entity.network.intrusionPressure > 0.30) {
                return EccmMode.AGILE_FILTER;
            }
            if (current == EccmMode.NETWORK_HARDEN
                    && (entity.network.trustIntegrity < 0.80
                            || entity.network.probeSuspicion > 0.18
                            || entity.network.intrusionPressure > 0.12)) {
                return EccmMode.NETWORK_HARDEN;
            }
        }
        if ((snap.jammerPressureSuffered > 0.24 || (current == EccmMode.BURN_THROUGH && snap.jammerPressureSuffered > 0.16))
                && entity.emission.exposureScore < 0.85) {
            return EccmMode.BURN_THROUGH;
        }
        if (snap.jammerPressureSuffered > 0.11
                || (current == EccmMode.AGILE_FILTER && snap.jammerPressureSuffered > 0.06)) {
            return EccmMode.AGILE_FILTER;
        }
        return EccmMode.OFF;
    }

    private static EwDoctrineProfile parseEwProfile(String raw, EwDoctrineProfile fallback) {
        String normalized = raw.trim().toUpperCase().replace('-', '_');
        try {
            return EwDoctrineProfile.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    public static String summarizeState(SimulationState state) {
        StringBuilder sb = new StringBuilder();
        long aliveCount = state.entities.values().stream().filter(e -> e.alive).count();
        sb.append(String.format("time_s=%.1f, entities=%d/%d alive, missiles=%d%n",
                state.simulationTimeS, aliveCount, state.entities.size(), state.missiles.size()));

        Map<String, List<Entity>> bySide = new LinkedHashMap<>();
        for (Entity e : state.entities.values()) {
            if (!e.alive) {
                continue;
            }
            bySide.computeIfAbsent(e.sideId, k -> new ArrayList<>()).add(e);
        }
        for (Map.Entry<String, List<Entity>> side : bySide.entrySet()) {
            List<Track> tracks = new ArrayList<>();
            double exposureSum = 0.0;
            for (Entity e : side.getValue()) {
                exposureSum += e.emission.exposureScore;
                for (Track track : e.trackManager.tracksByTarget.values()) {
                    Entity target = state.entities.get(track.targetEntityId);
                    if (target != null && target.alive) {
                        tracks.add(track);
                    }
                }
            }
            double q = 0.0;
            double fc = 0.0;
            for (Track t : tracks) {
                q += t.trackQuality;
                fc += t.fireControlQuality;
            }
            double avgQ = tracks.isEmpty() ? 0.0 : q / tracks.size();
            double avgFc = tracks.isEmpty() ? 0.0 : fc / tracks.size();
            double avgExp = side.getValue().isEmpty() ? 0.0 : exposureSum / side.getValue().size();
            sb.append(String.format("side=%s tracks=%d avg_q=%.3f avg_fc=%.3f avg_exposure=%.3f%n",
                    side.getKey(), tracks.size(), avgQ, avgFc, avgExp));
        }

        Map<String, LocalSuperioritySnapshot> latest = new HashMap<>();
        for (LocalSuperioritySnapshot snap : state.superiority) {
            latest.put(snap.sideId, snap);
        }
        for (String side : new TreeSet<>(bySide.keySet())) {
            LocalSuperioritySnapshot snap = latest.get(side);
            if (snap == null) {
                continue;
            }
            sb.append(String.format("superiority side=%s info=%.3f spectrum=%.3f readiness=%.3f%n",
                    side, snap.localInfoAdvantage, snap.localSpectrumAdvantage, snap.engagementReadiness));
        }

        long hits = state.missiles.stream().filter(m -> "hit".equals(m.result)).count();
        long misses = state.missiles.stream().filter(m -> "miss".equals(m.result)).count();
        sb.append(String.format("missile_results hit=%d miss=%d", hits, misses));
        return sb.toString();
    }
}
