/*
 * EN: Datalink publish/deliver logic with modeled latency, jitter, congestion, and dropout.
 * 中文：数据链发布与投递逻辑，模拟延迟、抖动、拥塞与丢包。
 */
package airbattle.model;

import static airbattle.Math3D.clamp;

import airbattle.Config;
import airbattle.Math3D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class NetworkOps {
    private NetworkOps() {}

    private static double senderTrust(Entity receiver, String senderId) {
        if (receiver == null || receiver.network == null) {
            return 1.0;
        }
        return clamp(receiver.network.senderTrustByEntity.getOrDefault(senderId, 1.0));
    }

    private static double senderSuspicion(Entity receiver, String senderId) {
        if (receiver == null || receiver.network == null) {
            return 0.0;
        }
        return clamp(receiver.network.senderSuspicionByEntity.getOrDefault(senderId, 0.0));
    }

    private static void adjustSenderTrust(Entity receiver, String senderId, double trustDelta, double suspicionDelta) {
        if (receiver == null || receiver.network == null) {
            return;
        }
        double trust = clamp(receiver.network.senderTrustByEntity.getOrDefault(senderId, 1.0) + trustDelta);
        double suspicion = clamp(receiver.network.senderSuspicionByEntity.getOrDefault(senderId, 0.0) + suspicionDelta);
        receiver.network.senderTrustByEntity.put(senderId, trust);
        receiver.network.senderSuspicionByEntity.put(senderId, suspicion);
    }

    private static boolean isQuarantineActive(Entity receiver, double nowS) {
        if (receiver == null || receiver.network == null) {
            return false;
        }
        return receiver.network.quarantineRemoteCue && nowS < receiver.network.quarantineUntilS;
    }

    private static void refreshQuarantineState(SimulationState state, Entity receiver) {
        if (receiver == null || receiver.network == null || !receiver.network.quarantineRemoteCue) {
            return;
        }
        if (state.simulationTimeS < receiver.network.quarantineUntilS) {
            return;
        }
        receiver.network.quarantineRemoteCue = false;
        EventLogs.add(
                state,
                EventType.EW_REMOTE_RECOVERY,
                "SYSTEM",
                receiver.entityId,
                "receiver",
                receiver.entityId,
                "stage",
                EwOps.intrusionStage(receiver),
                "trust",
                String.format("%.3f", EwOps.remoteTrustScale(receiver)));
    }

    private static void maybeEnterQuarantine(SimulationState state, Entity receiver, String senderId) {
        if (receiver == null || receiver.network == null) {
            return;
        }
        double trust = senderTrust(receiver, senderId);
        double suspicion = senderSuspicion(receiver, senderId);
        String stage = EwOps.intrusionStage(receiver);
        boolean severe = trust < 0.24 && (suspicion > 0.40 || "COMPROMISED".equals(stage));
        if (!severe) {
            return;
        }
        double holdS = 7.0 + 8.0 * receiver.network.intrusionPressure + ("COMPROMISED".equals(stage) ? 4.0 : 0.0);
        double untilS = state.simulationTimeS + holdS;
        boolean shouldEmit = !receiver.network.quarantineRemoteCue || untilS > receiver.network.quarantineUntilS + 0.5;
        receiver.network.quarantineRemoteCue = true;
        receiver.network.quarantineUntilS = Math.max(receiver.network.quarantineUntilS, untilS);
        if (shouldEmit) {
            EventLogs.add(
                    state,
                    EventType.EW_REMOTE_QUARANTINE,
                    senderId,
                    receiver.entityId,
                    "receiver",
                    receiver.entityId,
                    "sender",
                    senderId,
                    "trust",
                    String.format("%.3f", trust),
                    "suspicion",
                    String.format("%.3f", suspicion),
                    "stage",
                    stage,
                    "until_s",
                    String.format("%.1f", receiver.network.quarantineUntilS));
        }
    }

    private static double dropProbability(Entity sender, Entity receiver, String senderId, Config config) {
        double base = Math.max(config.network.dropoutFloor(), sender.network.dropoutProbability);
        double congestion = config.network.congestionScale() * (sender.emission.exposureScore + receiver.emission.exposureScore) * 0.5;
        double jammerNoise = sender.emission.jammerTransmitting ? sender.ew.jamPowerScore * 0.08 : 0.0;
        double senderPenalty = (1.0 - senderTrust(receiver, senderId)) * 0.22
                + senderSuspicion(receiver, senderId) * 0.10;
        double trustPenalty = (1.0 - EwOps.remoteTrustScale(receiver)) * 0.24
                + (receiver.network == null ? 0.0 : receiver.network.probeSuspicion * 0.08)
                + EwOps.intrusionDropPenalty(receiver);
        double eccmGuard = 0.20 * EwOps.eccmTrustBoost(receiver);
        return clamp(base + congestion + jammerNoise + trustPenalty + senderPenalty - eccmGuard, 0.0, 0.95);
    }

    private static double latencyS(Entity sender, Entity receiver, Config config, Random rng) {
        int jitter = Math.max(0, config.network.latencyJitterMs());
        int extraIntrusionJitterMs = EwOps.intrusionExtraLatencyMs(receiver, rng);
        int senderJitterMs = (int) Math.round(120.0 * senderSuspicion(receiver, sender.entityId));
        int totalMs = Math.max(sender.network.messageLatencyMs, config.network.baseLatencyMs())
                + rng.nextInt(jitter + 1)
                + Math.max(0, extraIntrusionJitterMs)
                + Math.max(0, senderJitterMs);
        return totalMs / 1000.0;
    }

    public static void publishTracks(SimulationState state, Config config, Random rng) {
        for (Entity sender : state.entities.values()) {
            if (!sender.alive) {
                continue;
            }
            if (sender.network == null || !sender.emission.datalinkTransmitting) {
                continue;
            }
            if (sender.trackManager.tracksByTarget.isEmpty()) {
                continue;
            }

            for (Entity receiver : state.entities.values()) {
                if (!receiver.alive) {
                    continue;
                }
                if (receiver.entityId.equals(sender.entityId) || !receiver.sideId.equals(sender.sideId)) {
                    continue;
                }
                if (receiver.network == null || !receiver.network.remoteCueEligibility) {
                    continue;
                }
                if (!receiver.network.networkMembership.equals(sender.network.networkMembership)) {
                    continue;
                }

                double dropP = dropProbability(sender, receiver, sender.entityId, config);
                if (rng.nextDouble() < dropP) {
                    EventLogs.add(
                            state,
                            EventType.DATALINK_DROPOUT,
                            sender.entityId,
                            receiver.entityId,
                            "receiver",
                            receiver.entityId,
                            "sender_trust",
                            String.format("%.3f", senderTrust(receiver, sender.entityId)));
                    continue;
                }

                double latency = latencyS(sender, receiver, config, rng);
                if (latency * 1000.0 > config.network.baseLatencyMs()) {
                    EventLogs.add(state, EventType.DATALINK_DELAY, sender.entityId, receiver.entityId, "latency_ms", Integer.toString((int) (latency * 1000)));
                }

                for (Track track : sender.trackManager.tracksByTarget.values()) {
                    NetworkTrackMessage msg = new NetworkTrackMessage();
                    msg.senderEntityId = sender.entityId;
                    msg.receiverEntityId = receiver.entityId;
                    msg.sentTimeS = state.simulationTimeS;
                    msg.deliveryTimeS = state.simulationTimeS + latency;
                    msg.trackSnapshot = Tracking.snapshotForNetwork(track, state.simulationTimeS, latency);
                    state.networkQueue.add(msg);
                }
            }
        }
    }

    public static void deliverTracks(SimulationState state, Config config, Random rng) {
        if (state.networkQueue.isEmpty()) {
            return;
        }
        List<NetworkTrackMessage> pending = new ArrayList<>();
        for (NetworkTrackMessage msg : state.networkQueue) {
            if (msg.deliveryTimeS > state.simulationTimeS) {
                pending.add(msg);
                continue;
            }
            Entity receiver = state.entities.get(msg.receiverEntityId);
            if (receiver == null || !receiver.alive) {
                continue;
            }
            refreshQuarantineState(state, receiver);
            if (isQuarantineActive(receiver, state.simulationTimeS)) {
                EventLogs.add(
                        state,
                        EventType.DATALINK_DROPOUT,
                        msg.senderEntityId,
                        receiver.entityId,
                        "receiver",
                        receiver.entityId,
                        "reason",
                        "quarantine",
                        "stage",
                        EwOps.intrusionStage(receiver));
                continue;
            }

            double globalTrust = EwOps.remoteTrustScale(receiver);
            double currentSenderTrust = senderTrust(receiver, msg.senderEntityId);
            double currentSenderSuspicion = senderSuspicion(receiver, msg.senderEntityId);
            double remoteTrust = clamp(
                    globalTrust * (0.40 + 0.60 * currentSenderTrust) * (1.0 - 0.35 * currentSenderSuspicion),
                    0.02,
                    1.0);
            remoteTrust = clamp(remoteTrust * (1.0 + 0.22 * EwOps.eccmTrustBoost(receiver)));
            Measurement m = Tracking.measurementFromRemoteTrack(
                    msg.trackSnapshot, msg.senderEntityId + ":remote", state.simulationTimeS, remoteTrust);
            boolean spoofed = false;
            if (EwOps.shouldApplyRemoteSpoof(receiver, config, rng)) {
                String stage = EwOps.intrusionStage(receiver);
                spoofed = true;
                m.targetEntityId = EwOps.remoteSpoofTargetId(receiver, msg, state);
                m.sourceSensorId = msg.senderEntityId + ":remote_spoof:" + stage;
                m.positionSigmaM = Math.max(m.positionSigmaM * 1.3, EwOps.remoteSpoofPositionSigmaM(receiver, remoteTrust));
                m.velocitySigmaMps = Math.max(m.velocitySigmaMps * 1.2, EwOps.remoteSpoofVelocitySigmaMps(receiver, remoteTrust));
                m.estimatedPositionM = Math3D.withNoise(m.estimatedPositionM, m.positionSigmaM * 0.55, rng);
                m.estimatedVelocityMps = Math3D.withNoise(m.estimatedVelocityMps, m.velocitySigmaMps * 0.45, rng);
                m.detectionConfidence = clamp(m.detectionConfidence * 0.7);
                m.jammingContamination = clamp(m.jammingContamination + 0.2);
                m.deceptionSuspicion = clamp(m.deceptionSuspicion + 0.5);
                adjustSenderTrust(receiver, msg.senderEntityId, -0.22, 0.24);
                maybeEnterQuarantine(state, receiver, msg.senderEntityId);
                EventLogs.add(
                        state,
                        EventType.EW_REMOTE_TRUST_ATTACK,
                        EwOps.dominantIntruder(receiver),
                        receiver.entityId,
                        "receiver",
                        receiver.entityId,
                        "target",
                        m.targetEntityId,
                        "stage",
                        stage,
                        "sender",
                        msg.senderEntityId,
                        "sender_trust",
                        String.format("%.3f", senderTrust(receiver, msg.senderEntityId)),
                        "trust",
                        String.format("%.3f", remoteTrust));
            } else {
                double recover = 0.018 * (1.0 - currentSenderTrust) * remoteTrust;
                double suspicionDecay = -0.06 * currentSenderSuspicion;
                adjustSenderTrust(receiver, msg.senderEntityId, recover, suspicionDecay);
                if (m.deceptionSuspicion > 0.72) {
                    adjustSenderTrust(receiver, msg.senderEntityId, -0.03, 0.05);
                    maybeEnterQuarantine(state, receiver, msg.senderEntityId);
                }
            }
            Track track = Tracking.ingestMeasurement(receiver.trackManager, receiver.sideId, m, config);
            double postSenderTrust = senderTrust(receiver, msg.senderEntityId);
            double postSenderSuspicion = senderSuspicion(receiver, msg.senderEntityId);
            EventLogs.add(
                    state,
                    EventType.REMOTE_FUSION_UPDATE,
                    receiver.entityId,
                    track.trackId,
                    "source",
                    msg.senderEntityId,
                    "target",
                    track.targetEntityId,
                    "sender_trust",
                    String.format("%.3f", postSenderTrust),
                    "sender_suspicion",
                    String.format("%.3f", postSenderSuspicion),
                    "stage",
                    EwOps.intrusionStage(receiver),
                    "trust",
                    String.format("%.3f", remoteTrust));

            if (spoofed && postSenderTrust < 0.20) {
                maybeEnterQuarantine(state, receiver, msg.senderEntityId);
            }
        }
        state.networkQueue = pending;
    }
}
