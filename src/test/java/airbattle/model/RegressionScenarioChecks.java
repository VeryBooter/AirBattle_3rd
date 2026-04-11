/*
 * EN: Regression assertion suite covering sensing, tracking, networking, weapons, and flight behavior.
 * 中文：回归断言集合，覆盖探测、航迹、网络、武器与飞行动力学行为。
 */
package airbattle.model;

import airbattle.AssetManager;
import airbattle.Config;
import airbattle.ReportWriters;
import airbattle.UserDataStore;
import airbattle.campaign.CampaignStateStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class RegressionScenarioChecks {
    private final Config config;

    private RegressionScenarioChecks() throws Exception {
        this.config = Config.load(Path.of("configs/default.properties"));
    }

    static void runAll() throws Exception {
        RegressionScenarioChecks checks = new RegressionScenarioChecks();
        checks.testCleanInterceptBuildsTrackAndLaunches();
        checks.testJammerEscortCreatesJammingContamination();
        checks.testNetworkDegradationProducesDatalinkEvents();
        checks.testMultiSourceFusionUsesRemoteAndPassiveSources();
        checks.testDeceptionConfusionInjectsFalseTargetsAndSwapSignals();
        checks.testNetworkIntrusionDegradesTrustAndCanSpoofRemoteTracks();
        checks.testNetworkIntrusionBuildsSenderTrustAdaptationAndQuarantineSignals();
        checks.testJamModesCreateDistinctJammingProfiles();
        checks.testEwMultiVectorCombinesDeceptionAndIntrusion();
        checks.testEventTimelineViewRendersFilteredTimeline();
        checks.testEwDoctrineProfilesAutoSwitchUnderPressure();
        checks.testEwDoctrineManualProfileOverrideApplies();
        checks.testEwRoeDefensivePolicyGatesAggressiveProfiles();
        checks.testEccmNetworkHardenImprovesTrustUnderIntrusion();
        checks.testEccmBurnThroughImprovesTrackQualityUnderJamming();
        checks.testEwCoopRoleAssignmentAndSyncSignals();
        checks.testEwCoopBoostsJammingAndIntrusionPotential();
        checks.testEwDiagnosticsViewProvidesActionableSummary();
        checks.testScenarioCatalogMetadataCoverage();
        checks.testExpandedScenarioLibraryRuntimeSmoke();
        checks.testPassiveHunterRewardsPassiveAndRemoteSources();
        checks.testHomeOnJamTradeoffShowsJammingExposureCost();
        checks.testLostPictureRecoveryProducesTrackDropAndRebuildSignals();
        checks.testAssetManifestLoadsAndResolvesCoreGlyphs();
        checks.testAssetLodSelectionChangesWithDepth();
        checks.testRunReportProvidesStructuredPostRunMetrics();
        checks.testReportWritersExportJsonMarkdownAndCatalog();
        checks.testUserDataStoreMigrationAndRunHistory();
        checks.testCampaignStateStoreMigrationAndMissionRecord();
        checks.testCampaignNextMissionPlanningAndRender();
        checks.testCampaignDoctrineAdaptationAndBranchPersistence();
        checks.testCampaignRoadmapAndPathReplayViews();
        checks.testMissionScoringProvidesObjectiveDepth();
        checks.testFlightPresetApiAppliesExpectedCommands();
        checks.testLiveControlApiClampsAndToggles();
        checks.testFlightPresetEnergyOutclimbsCruise();
        checks.testSimpleFlightModelChangesHeadingAndSpeed();
        checks.testSimpleFlightModelRespondsToClimbCommand();
        checks.testEnergyEnvelopeLimitsTurnAndConsumesSpeed();
        checks.testAltitudeDensityReducesTurnAuthorityAndSpecificExcessAccel();
        checks.testClimbCommandConsumesEnergyComparedToLevelFlight();
        checks.testBankResponseBuildsUnderTurnCommand();
        checks.testTransonicDragRiseReducesHighMachAcceleration();
        checks.testLowSpeedStallFactorReducesTurnAuthority();
        checks.testThrottleResponseLagCreatesCommandActualGap();
        checks.testHighMachGLimitReducesTurnLoad();
        checks.testGOnsetLimitPreventsInstantLoadSpike();
        checks.testAttitudeAnglesRespondToTurnAndClimbCommands();
        checks.testAoaAndSideslipRemainBoundedInAggressiveManeuver();
        checks.testControlSurfaceCommandsDriveAngularDynamics();
        checks.testLiveSessionSnapshotIncludesTrackStalenessAndMissiles();
    }

    private SimulationState run(String scenario, double duration, long seed) {
        SimulationEngine engine = new SimulationEngine(config, Scenarios.buildScenario(scenario), seed);
        return engine.run(duration);
    }

    private void testCleanInterceptBuildsTrackAndLaunches() {
        SimulationState state = run("clean_intercept", 40.0, 11L);
        List<Track> tracks = new ArrayList<>();
        for (Entity entity : state.entities.values()) {
            tracks.addAll(entity.trackManager.tracksByTarget.values());
        }
        assertTrue(tracks.stream().anyMatch(t -> t.trackQuality >= 0.45), "expected at least one mature track");
        long launches = state.eventLog.stream().filter(e -> e.eventType == EventType.MISSILE_LAUNCH).count();
        assertTrue(launches >= 1, "expected at least one missile launch");
    }

    private void testJammerEscortCreatesJammingContamination() {
        SimulationState state = run("jammer_escort", 12.0, 13L);
        double maxJam = 0.0;
        double jammerExposure = 0.0;
        double blueSpectrum = 0.0;
        double redSpectrum = 0.0;
        for (Entity entity : state.entities.values()) {
            if ("BLUE-JAMMER".equals(entity.entityId)) {
                jammerExposure = entity.emission.exposureScore;
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                maxJam = Math.max(maxJam, track.jammingContamination);
            }
        }
        for (LocalSuperioritySnapshot snapshot : state.superiority) {
            if ("BLUE".equals(snapshot.sideId)) {
                blueSpectrum = snapshot.localSpectrumAdvantage;
            } else if ("RED".equals(snapshot.sideId)) {
                redSpectrum = snapshot.localSpectrumAdvantage;
            }
        }
        assertTrue(jammerExposure > 0.2, "expected jammer exposure growth");
        assertTrue(
                maxJam > 0.04 || (blueSpectrum - redSpectrum) > 0.15,
                "expected measurable jamming impact via contamination or spectrum edge");
    }

    private void testNetworkDegradationProducesDatalinkEvents() {
        SimulationState state = run("network_degradation", 45.0, 17L);
        long delayed = state.eventLog.stream().filter(e -> e.eventType == EventType.DATALINK_DELAY).count();
        long dropped = state.eventLog.stream().filter(e -> e.eventType == EventType.DATALINK_DROPOUT).count();
        assertTrue(delayed + dropped > 0, "expected datalink delay/dropout events");

        double maxStale = 0.0;
        for (Entity entity : state.entities.values()) {
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                maxStale = Math.max(maxStale, track.staleness);
            }
        }
        assertTrue(maxStale > 0.07, "expected stale tracks under network degradation");
    }

    private void testMultiSourceFusionUsesRemoteAndPassiveSources() {
        SimulationState state = run("multi_source_fusion", 45.0, 19L);
        boolean hasRemote = false;
        boolean hasPassive = false;
        for (Entity entity : state.entities.values()) {
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                hasRemote |= track.sourceTypes.contains(SourceType.REMOTE);
                hasPassive |= track.sourceTypes.contains(SourceType.PASSIVE_RF);
            }
        }
        assertTrue(hasRemote, "expected remote source contribution");
        assertTrue(hasPassive, "expected passive RF contribution");
    }

    private void testDeceptionConfusionInjectsFalseTargetsAndSwapSignals() {
        SimulationState state = run("deception_confusion", 45.0, 109L);
        long falseTargetEvents = state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_FALSE_TARGET_INJECTED)
                .count();
        long confusionEvents = state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_TRACK_CONFUSION)
                .count();
        boolean hasDecoyTrack = false;
        double maxDeceptionSuspicion = 0.0;
        for (Entity entity : state.entities.values()) {
            if (!"BLUE".equals(entity.sideId)) {
                continue;
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                if (track.targetEntityId.startsWith("DECOY-")) {
                    hasDecoyTrack = true;
                }
                maxDeceptionSuspicion = Math.max(maxDeceptionSuspicion, track.deceptionSuspicion);
            }
            if (hasDecoyTrack) {
                // keep scanning to compute maxDeceptionSuspicion
            }
        }

        assertTrue(falseTargetEvents > 0, "expected deception false-target injection events");
        assertTrue(
                confusionEvents > 0 || maxDeceptionSuspicion > 0.55,
                "expected confusion/swap signal or strongly contaminated deceptive track state");
        assertTrue(hasDecoyTrack, "expected at least one decoy track in BLUE tactical picture");
    }

    private void testNetworkIntrusionDegradesTrustAndCanSpoofRemoteTracks() {
        SimulationState state = run("network_intrusion", 50.0, 127L);
        long probingEvents = state.eventLog.stream().filter(e -> e.eventType == EventType.EW_PROBING).count();
        long intrusionEvents = state.eventLog.stream().filter(e -> e.eventType == EventType.EW_NETWORK_INTRUSION).count();
        long spoofEvents = state.eventLog.stream().filter(e -> e.eventType == EventType.EW_REMOTE_TRUST_ATTACK).count();
        long quarantineEvents = state.eventLog.stream().filter(e -> e.eventType == EventType.EW_REMOTE_QUARANTINE).count();

        double minBlueTrust = 1.0;
        double maxBlueProbe = 0.0;
        boolean hasIntrudeTrack = false;
        for (Entity entity : state.entities.values()) {
            if (!entity.sideId.equals("BLUE")) {
                continue;
            }
            if (entity.network != null) {
                minBlueTrust = Math.min(minBlueTrust, entity.network.trustIntegrity);
                maxBlueProbe = Math.max(maxBlueProbe, entity.network.probeSuspicion);
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                if (track.targetEntityId.startsWith("INTRUDE-")) {
                    hasIntrudeTrack = true;
                    break;
                }
            }
        }

        assertTrue(probingEvents > 0, "expected probing events under intrusion scenario");
        assertTrue(intrusionEvents > 0, "expected trust-degrading intrusion events");
        assertTrue(minBlueTrust < 0.99, "expected BLUE-side network trust to degrade");
        assertTrue(maxBlueProbe > 0.01, "expected BLUE-side probe suspicion to increase");
        assertTrue(
                spoofEvents > 0 || hasIntrudeTrack || quarantineEvents > 0,
                "expected spoof artifact or quarantine response under trust attack");
    }

    private void testNetworkIntrusionBuildsSenderTrustAdaptationAndQuarantineSignals() {
        SimulationState state = run("network_intrusion", 65.0, 181L);
        long quarantineEvents = state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_REMOTE_QUARANTINE)
                .count();
        long recoveryEvents = state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_REMOTE_RECOVERY)
                .count();
        double minSenderTrust = 1.0;
        double maxSenderSuspicion = 0.0;
        for (Entity entity : state.entities.values()) {
            if (!"BLUE".equals(entity.sideId) || entity.network == null) {
                continue;
            }
            for (double trust : entity.network.senderTrustByEntity.values()) {
                minSenderTrust = Math.min(minSenderTrust, trust);
            }
            for (double suspicion : entity.network.senderSuspicionByEntity.values()) {
                maxSenderSuspicion = Math.max(maxSenderSuspicion, suspicion);
            }
        }

        assertTrue(minSenderTrust < 0.98, "expected sender-specific remote trust adaptation under intrusion pressure");
        assertTrue(maxSenderSuspicion > 0.02, "expected sender suspicion build-up under intrusion pressure");
        assertTrue(
                quarantineEvents > 0 || recoveryEvents > 0,
                "expected quarantine/recovery signaling or sender trust adaptation events");
    }

    private void testJamModesCreateDistinctJammingProfiles() {
        List<Entity> entities = Scenarios.deceptionConfusion();
        SimulationState state = new SimulationState();
        for (Entity entity : entities) {
            state.entities.put(entity.entityId, entity);
        }
        state.simulationTimeS = 18.0;

        Entity jammer = state.entities.get("RED-DECEIVER");
        Entity helper = state.entities.get("RED-WING");
        assertTrue(jammer != null && helper != null, "expected RED jammer package entities");
        helper.emission.jammerTransmitting = false;
        helper.ew.jamMode = JamMode.NONE;

        String detectorId = "BLUE-LEAD";
        String targetId = "RED-WING";
        jammer.emission.jammerTransmitting = true;
        jammer.ew.jamPowerScore = 0.9;
        jammer.ew.jamBandwidthScore = 0.85;

        jammer.ew.jamMode = JamMode.SPOT;
        double spot = Sensors.computeJammingPressure(state, detectorId, targetId, config);
        jammer.ew.jamMode = JamMode.BARRAGE;
        double barrage = Sensors.computeJammingPressure(state, detectorId, targetId, config);
        jammer.ew.jamMode = JamMode.FOLLOWER;
        double follower = Sensors.computeJammingPressure(state, detectorId, targetId, config);
        jammer.ew.jamMode = JamMode.STANDOFF;
        double standoff = Sensors.computeJammingPressure(state, detectorId, targetId, config);

        assertTrue(
                spot > barrage + 0.002,
                String.format("expected focused SPOT pressure above BARRAGE (spot=%.3f barrage=%.3f)", spot, barrage));
        assertTrue(
                follower > standoff + 0.0001,
                String.format("expected FOLLOWER pressure above STANDOFF in this geometry (follower=%.3f standoff=%.3f)",
                        follower,
                        standoff));
    }

    private void testEwMultiVectorCombinesDeceptionAndIntrusion() {
        SimulationState state = run("ew_multi_vector", 55.0, 149L);
        long falseTargetEvents = state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_FALSE_TARGET_INJECTED)
                .count();
        long confusionEvents = state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_TRACK_CONFUSION)
                .count();
        long probingEvents = state.eventLog.stream().filter(e -> e.eventType == EventType.EW_PROBING).count();
        long intrusionEvents = state.eventLog.stream().filter(e -> e.eventType == EventType.EW_NETWORK_INTRUSION).count();

        boolean sawEscalatedStageEvent = state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_NETWORK_INTRUSION)
                .anyMatch(e -> {
                    String stage = e.details.get("stage_new");
                    if (stage == null || stage.isBlank()) {
                        stage = e.details.get("stage");
                    }
                    return "CONTESTED".equals(stage) || "COMPROMISED".equals(stage);
                });

        assertTrue(falseTargetEvents > 0, "expected false-target events in multi-vector EW scenario");
        assertTrue(confusionEvents > 0, "expected confusion/swap events in multi-vector EW scenario");
        assertTrue(probingEvents > 0, "expected probing events in multi-vector EW scenario");
        assertTrue(intrusionEvents > 0, "expected intrusion events in multi-vector EW scenario");
        assertTrue(sawEscalatedStageEvent, "expected staged network contest escalation event");
    }

    private void testEventTimelineViewRendersFilteredTimeline() {
        SimulationState state = run("ew_multi_vector", 35.0, 149L);
        String ewTimeline = EventTimelineView.render(state.eventLog, 30, "ew");
        String netTimeline = EventTimelineView.render(state.eventLog, 30, "network");
        assertTrue(
                ewTimeline.contains("timeline category=ew"),
                "expected EW timeline header");
        assertTrue(
                ewTimeline.contains("timeline by_type:"),
                "expected EW timeline type aggregation");
        assertTrue(
                netTimeline.contains("timeline category=network"),
                "expected network timeline header");
        assertTrue(
                netTimeline.contains("timeline by_second:"),
                "expected network timeline by-second buckets");
    }

    private void testEwDoctrineProfilesAutoSwitchUnderPressure() {
        SimulationState state = run("network_intrusion", 55.0, 191L);
        long profileSwitchEvents = state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_PROFILE_SWITCH)
                .count();
        boolean sawRecoveryOrAttackProfile = false;
        for (Entity entity : state.entities.values()) {
            if (!"BLUE".equals(entity.sideId)) {
                continue;
            }
            if ("HARDENED_RECOVERY".equals(entity.doctrine.ewProfileCurrent)
                    || "DECEPTIVE_NET_ATTACK".equals(entity.doctrine.ewProfileCurrent)
                    || "STEALTH_EMCON".equals(entity.doctrine.ewProfileCurrent)) {
                sawRecoveryOrAttackProfile = true;
                break;
            }
        }
        assertTrue(profileSwitchEvents > 0, "expected EW doctrine profile switch events under intrusion pressure");
        assertTrue(sawRecoveryOrAttackProfile, "expected non-balanced EW profile activation under pressure");
    }

    private void testEwDoctrineManualProfileOverrideApplies() {
        List<Entity> entities = Scenarios.networkIntrusion();
        Entity blueLead = null;
        for (Entity entity : entities) {
            if ("BLUE-LEAD".equals(entity.entityId)) {
                blueLead = entity;
                break;
            }
        }
        assertTrue(blueLead != null, "expected BLUE-LEAD in network_intrusion");
        blueLead.doctrine.ewProfileManual = "stealth_emcon";

        SimulationEngine engine = new SimulationEngine(config, entities, 211L);
        for (int i = 0; i < 16; i++) {
            engine.step();
        }

        assertTrue(
                "STEALTH_EMCON".equals(blueLead.doctrine.ewProfileCurrent),
                "expected manual EW profile override to hold active profile");
        assertTrue(!blueLead.emission.radarEmitting, "expected stealth profile to keep radar emission off");
        assertTrue(
                blueLead.ew.emconState == EmconState.EMCON_REDUCED || blueLead.ew.emconState == EmconState.EMCON_SILENT,
                "expected stealth profile to force reduced/silent EMCON");
    }

    private void testEwRoeDefensivePolicyGatesAggressiveProfiles() {
        EwDoctrineProfile gatedAggressive =
                SimulationEngine.applyEwRoeGate(EwDoctrineProfile.AGGRESSIVE_SPECTRUM, EwRoePolicy.DEFENSIVE);
        EwDoctrineProfile gatedDeceptive =
                SimulationEngine.applyEwRoeGate(EwDoctrineProfile.DECEPTIVE_NET_ATTACK, EwRoePolicy.DEFENSIVE);
        EwDoctrineProfile balancedPass =
                SimulationEngine.applyEwRoeGate(EwDoctrineProfile.BALANCED, EwRoePolicy.DEFENSIVE);
        EwDoctrineProfile offensivePass =
                SimulationEngine.applyEwRoeGate(EwDoctrineProfile.DECEPTIVE_NET_ATTACK, EwRoePolicy.OFFENSIVE);

        assertTrue(
                gatedAggressive == EwDoctrineProfile.STEALTH_EMCON,
                "defensive ROE should gate AGGRESSIVE_SPECTRUM into STEALTH_EMCON");
        assertTrue(
                gatedDeceptive == EwDoctrineProfile.STEALTH_EMCON,
                "defensive ROE should gate DECEPTIVE_NET_ATTACK into STEALTH_EMCON");
        assertTrue(
                balancedPass == EwDoctrineProfile.BALANCED,
                "defensive ROE should preserve non-aggressive baseline profile");
        assertTrue(
                offensivePass == EwDoctrineProfile.DECEPTIVE_NET_ATTACK,
                "offensive ROE should keep desired offensive profile");
    }

    private void testEccmNetworkHardenImprovesTrustUnderIntrusion() {
        List<Entity> eccmOffEntities = Scenarios.networkIntrusion();
        setEccmManualForSide(eccmOffEntities, "BLUE", "off");
        SimulationState offState = new SimulationEngine(config, eccmOffEntities, 271L).run(60.0);

        List<Entity> hardenedEntities = Scenarios.networkIntrusion();
        setEccmManualForSide(hardenedEntities, "BLUE", "network_harden");
        SimulationState hardenedState = new SimulationEngine(config, hardenedEntities, 271L).run(60.0);

        double minOffTrust = minNetworkTrustForSide(offState, "BLUE");
        double minHardenedTrust = minNetworkTrustForSide(hardenedState, "BLUE");
        long offSpoof = countSpoofEventsForReceiverSide(offState, "BLUE");
        long hardenedSpoof = countSpoofEventsForReceiverSide(hardenedState, "BLUE");
        long hardenedSwitches = hardenedState.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_ECCM_SWITCH)
                .count();

        assertTrue(hardenedSwitches > 0, "expected ECCM switch events when network_harden mode is active");
        assertTrue(
                minHardenedTrust > minOffTrust + 0.02,
                String.format(
                        "expected network_harden to preserve higher trust (off=%.3f hard=%.3f)",
                        minOffTrust,
                        minHardenedTrust));
        assertTrue(
                hardenedSpoof <= offSpoof,
                String.format(
                        "expected network_harden to reduce or hold spoof pressure (off=%d hard=%d)",
                        offSpoof,
                        hardenedSpoof));
    }

    private void testEccmBurnThroughImprovesTrackQualityUnderJamming() {
        List<Entity> entities = Scenarios.deceptionConfusion();
        SimulationState state = new SimulationState();
        for (Entity entity : entities) {
            state.entities.put(entity.entityId, entity);
        }
        state.simulationTimeS = 22.0;

        Entity detector = state.entities.get("BLUE-LEAD");
        Entity jammer = state.entities.get("RED-DECEIVER");
        Entity target = state.entities.get("RED-WING");
        assertTrue(detector != null && jammer != null && target != null, "expected BLUE-LEAD/RED-DECEIVER/RED-WING");
        detector.transform.positionM = new airbattle.Math3D.Vec3(0.0, 0.0, 9000.0);
        jammer.transform.positionM = new airbattle.Math3D.Vec3(32000.0, 5000.0, 9000.0);
        target.transform.positionM = new airbattle.Math3D.Vec3(35000.0, 0.0, 9000.0);
        detector.radarSensor.maxRangeScore = 1.0;
        detector.radarSensor.powerScore = 0.95;
        detector.radarSensor.antennaGainScore = 0.90;
        detector.radarSensor.jamResistanceScore = 0.20;
        jammer.emission.jammerTransmitting = true;
        jammer.ew.jamMode = JamMode.SPOT;
        jammer.ew.jamPowerScore = 0.95;
        jammer.ew.jamBandwidthScore = 0.90;

        detector.ew.eccmCurrent = EccmMode.OFF;
        detector.radarSensor.lastUpdateTimeS = -1e9;
        java.util.Map<String, java.util.List<Measurement>> offMap =
                Sensors.radarMeasurements(state, config, new java.util.Random(277L));
        double offJam = findRadarMeasurementJam(offMap, detector.entityId, "RED-WING");

        detector.ew.eccmCurrent = EccmMode.BURN_THROUGH;
        detector.radarSensor.lastUpdateTimeS = -1e9;
        java.util.Map<String, java.util.List<Measurement>> burnMap =
                Sensors.radarMeasurements(state, config, new java.util.Random(277L));
        double burnJam = findRadarMeasurementJam(burnMap, detector.entityId, "RED-WING");

        assertTrue(
                burnJam < offJam - 0.01,
                String.format(
                        "expected burn_through to reduce radar jamming contamination (off=%.3f burn=%.3f)",
                offJam,
                burnJam));
    }

    private void testEwCoopRoleAssignmentAndSyncSignals() {
        SimulationState state = run("ew_multi_vector", 30.0, 331L);
        long roleEvents = state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_COOP_ROLE_ASSIGN)
                .count();
        boolean redHasJammer = false;
        boolean redHasDeception = false;
        boolean redHasNetAttack = false;
        boolean redHasShooter = false;
        double maxRedSync = 0.0;
        for (Entity entity : state.entities.values()) {
            if (!"RED".equals(entity.sideId)) {
                continue;
            }
            maxRedSync = Math.max(maxRedSync, entity.ew.coopSyncScore);
            redHasJammer |= entity.ew.coopRoleCurrent == EwCoopRole.JAMMER_ESCORT;
            redHasDeception |= entity.ew.coopRoleCurrent == EwCoopRole.DECEPTION_NODE;
            redHasNetAttack |= entity.ew.coopRoleCurrent == EwCoopRole.NET_ATTACK;
            redHasShooter |= entity.ew.coopRoleCurrent == EwCoopRole.SHOOTER;
        }
        assertTrue(roleEvents > 0, "expected cooperative EW role-assignment events");
        assertTrue(
                redHasJammer || redHasDeception,
                "expected RED cooperative package to include jammer-escort or deception-node role");
        assertTrue(redHasNetAttack, "expected RED cooperative package to include net-attack role");
        int specializedRoles = (redHasJammer ? 1 : 0)
                + (redHasDeception ? 1 : 0)
                + (redHasNetAttack ? 1 : 0)
                + (redHasShooter ? 1 : 0);
        assertTrue(specializedRoles >= 2, "expected RED cooperative package to sustain at least two EW role types");
        assertTrue(maxRedSync > 0.35, "expected measurable cooperative sync score under multi-vector package");
    }

    private void testEwCoopBoostsJammingAndIntrusionPotential() {
        SimulationEngine engine = new SimulationEngine(config, Scenarios.ewMultiVector(), 337L);
        for (int i = 0; i < 14; i++) {
            engine.step();
        }
        SimulationState state = engine.getState();
        Entity jammer = state.entities.get("RED-DECEIVER");
        Entity attacker = state.entities.get("RED-INTRUDER");
        Entity detector = state.entities.get("BLUE-LEAD");
        Entity target = state.entities.get("BLUE-WING");
        Entity receiver = state.entities.get("BLUE-LEAD");
        assertTrue(
                jammer != null && attacker != null && detector != null && target != null && receiver != null,
                "expected ew_multi_vector entities for cooperative EW boost test");
        jammer.emission.jammerTransmitting = true;
        if (jammer.ew.jamMode == JamMode.NONE) {
            jammer.ew.jamMode = JamMode.SPOT;
        }
        double coopJamBoost = EwOps.cooperativeJammingBoost(state, jammer, detector, target);
        double coopIntrusionBoost = EwOps.cooperativeIntrusionBoost(state, attacker, receiver);

        for (Entity entity : state.entities.values()) {
            if ("RED".equals(entity.sideId)) {
                entity.ew.coopRoleCurrent = EwCoopRole.SUPPORT;
                entity.ew.coopSyncScore = 0.0;
            }
        }
        double baselineJamBoost = EwOps.cooperativeJammingBoost(state, jammer, detector, target);
        double baselineIntrusionBoost = EwOps.cooperativeIntrusionBoost(state, attacker, receiver);

        assertTrue(
                coopJamBoost > baselineJamBoost + 0.02,
                String.format(
                        "expected cooperative package to raise jamming support boost (coop=%.3f base=%.3f)",
                        coopJamBoost,
                        baselineJamBoost));
        assertTrue(
                coopIntrusionBoost > baselineIntrusionBoost + 0.02,
                String.format(
                        "expected cooperative package to raise intrusion support boost (coop=%.3f base=%.3f)",
                coopIntrusionBoost,
                baselineIntrusionBoost));
    }

    private void testEwDiagnosticsViewProvidesActionableSummary() {
        SimulationState state = run("network_intrusion", 40.0, 353L);
        String report = EwDiagnosticsView.render(state, "BLUE", 6);
        assertTrue(report.contains("ew_diag side=BLUE"), "expected ew diagnostics header for BLUE side");
        assertTrue(report.contains("role_mix:"), "expected role_mix section in ew diagnostics");
        assertTrue(report.contains("recommendations:"), "expected recommendations section in ew diagnostics");
        assertTrue(report.contains("recent_ew_events:"), "expected recent EW event section in ew diagnostics");
    }

    private void testScenarioCatalogMetadataCoverage() {
        List<String> scenarioNames = SimulationRunner.listScenarioNames();
        List<SimulationRunner.ScenarioInfo> infos = SimulationRunner.listScenarioInfos();
        assertTrue(!scenarioNames.isEmpty(), "expected non-empty scenario catalog");
        assertTrue(
                scenarioNames.size() == infos.size(),
                String.format(
                        "expected one-to-one scenario metadata coverage (names=%d infos=%d)",
                        scenarioNames.size(),
                        infos.size()));

        for (SimulationRunner.ScenarioInfo info : infos) {
            assertTrue(scenarioNames.contains(info.key()), "metadata key must exist in scenario registry: " + info.key());
            assertTrue(!info.titleEn().isBlank(), "titleEn must not be blank: " + info.key());
            assertTrue(!info.titleZh().isBlank(), "titleZh must not be blank: " + info.key());
            assertTrue(!info.briefEn().isBlank(), "briefEn must not be blank: " + info.key());
            assertTrue(!info.briefZh().isBlank(), "briefZh must not be blank: " + info.key());
            assertTrue(info.difficulty() >= 1 && info.difficulty() <= 5, "difficulty out of range: " + info.key());
            assertTrue(info.defaultDurationS() >= 20.0, "defaultDuration too small: " + info.key());
            assertTrue(!info.tags().isEmpty(), "scenario should carry at least one content tag: " + info.key());

            List<Entity> entities = Scenarios.buildScenario(info.key());
            assertTrue(!entities.isEmpty(), "scenario should build non-empty entities: " + info.key());
            boolean hasRecommendedSide = false;
            for (Entity entity : entities) {
                if (info.recommendedSide().equals(entity.sideId)) {
                    hasRecommendedSide = true;
                    break;
                }
            }
            assertTrue(
                    hasRecommendedSide,
                    "recommended side should appear in built scenario entities: " + info.key());
        }
    }

    private void testExpandedScenarioLibraryRuntimeSmoke() {
        List<String> keys = List.of(
                "clutter_challenge",
                "passive_hunter",
                "home_on_jam_tradeoff",
                "local_superiority_window",
                "lost_picture_recovery");
        long seed = 411L;
        for (String key : keys) {
            double duration = Math.min(55.0, Scenarios.defaultDurationForScenario(key));
            SimulationState state = run(key, duration, seed++);
            assertTrue(state.simulationTimeS >= duration - config.dt(), "scenario did not run expected duration: " + key);
            assertTrue(!state.superiority.isEmpty(), "scenario should produce superiority snapshots: " + key);

            int alive = 0;
            int trackCount = 0;
            for (Entity entity : state.entities.values()) {
                if (entity.alive) {
                    alive += 1;
                }
                trackCount += entity.trackManager.tracksByTarget.size();
            }
            assertTrue(alive >= 2, "scenario should keep at least two live entities by smoke horizon: " + key);
            assertTrue(trackCount > 0, "scenario should produce at least one retained track: " + key);
        }
    }

    private void testPassiveHunterRewardsPassiveAndRemoteSources() {
        SimulationState state = run("passive_hunter", 55.0, 431L);
        boolean hasPassiveSource = false;
        boolean hasRemoteSource = false;
        double hunterExposure = 1.0;
        for (Entity entity : state.entities.values()) {
            if ("BLUE-HUNTER".equals(entity.entityId)) {
                hunterExposure = entity.emission.exposureScore;
            }
            if (!"BLUE".equals(entity.sideId)) {
                continue;
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                hasPassiveSource |= track.sourceTypes.contains(SourceType.PASSIVE_RF);
                hasRemoteSource |= track.sourceTypes.contains(SourceType.REMOTE);
            }
        }
        assertTrue(
                hasPassiveSource || hasRemoteSource,
                "passive_hunter should create passive or remote-source contribution");
        assertTrue(
                hunterExposure < 0.90,
                String.format(
                        "passive_hunter should keep BLUE-HUNTER exposure bounded (exposure=%.3f)",
                        hunterExposure));
    }

    private void testHomeOnJamTradeoffShowsJammingExposureCost() {
        SimulationState state = run("home_on_jam_tradeoff", 45.0, 443L);
        double redJammerExposure = 0.0;
        double maxJamContamination = 0.0;
        for (Entity entity : state.entities.values()) {
            if ("RED-JAMMER".equals(entity.entityId)) {
                redJammerExposure = entity.emission.exposureScore;
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                maxJamContamination = Math.max(maxJamContamination, track.jammingContamination);
            }
        }
        assertTrue(
                redJammerExposure > 0.22,
                String.format(
                        "expected jammer exposure cost to be visible (exposure=%.3f)",
                        redJammerExposure));
        assertTrue(
                maxJamContamination > 0.002 || redJammerExposure > 0.40,
                String.format(
                        "expected measurable jamming contamination under home_on_jam_tradeoff (maxJam=%.3f)",
                        maxJamContamination));
    }

    private void testLostPictureRecoveryProducesTrackDropAndRebuildSignals() {
        SimulationState state = run("lost_picture_recovery", 70.0, 457L);
        long drops = state.eventLog.stream().filter(e -> e.eventType == EventType.TRACK_DROP).count();
        long births = state.eventLog.stream().filter(e -> e.eventType == EventType.TRACK_BIRTH).count();
        long updates = state.eventLog.stream().filter(e -> e.eventType == EventType.TRACK_UPDATE).count();
        double maxBlueStaleness = 0.0;
        for (Entity entity : state.entities.values()) {
            if (!"BLUE".equals(entity.sideId)) {
                continue;
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                maxBlueStaleness = Math.max(maxBlueStaleness, track.staleness);
            }
        }
        assertTrue(
                drops > 0 || maxBlueStaleness > 0.22,
                "lost_picture_recovery should show track-loss pressure via drops or high staleness");
        assertTrue(
                births > 0 && updates > 0,
                "lost_picture_recovery should still show track rebuild/update activity");
    }

    private void testAssetManifestLoadsAndResolvesCoreGlyphs() throws Exception {
        AssetManager manager = AssetManager.load(Path.of(AssetManager.DEFAULT_MANIFEST_PATH));
        assertTrue(!manager.usingFallbackManifest(), "expected on-disk asset manifest, not fallback");

        AssetManager.AssetSpec aircraft = manager.resolveEntityAsset("aircraft");
        AssetManager.AssetSpec awacs = manager.resolveEntityAsset("awacs");
        AssetManager.AssetSpec jammer = manager.resolveEntityAsset("jammer");
        AssetManager.AssetSpec missile = manager.resolveMissileAsset();

        assertTrue(aircraft.sizeM() > 100.0, "aircraft glyph size should be set");
        assertTrue(awacs.sizeM() > aircraft.sizeM(), "awacs glyph should be visually larger than fighter");
        assertTrue(jammer.points().size() >= 3, "jammer glyph should have polygon points");
        assertTrue(missile.points().size() >= 3, "missile glyph should have polygon points");
        assertTrue(aircraft.meshData() != null, "aircraft near asset should include mesh data");
    }

    private void testAssetLodSelectionChangesWithDepth() throws Exception {
        AssetManager manager = AssetManager.load(Path.of(AssetManager.DEFAULT_MANIFEST_PATH));
        AssetManager.AssetSpec aircraftNear = manager.resolveEntityAsset("aircraft", 25_000.0);
        AssetManager.AssetSpec aircraftMid = manager.resolveEntityAsset("aircraft", 150_000.0);
        AssetManager.AssetSpec aircraftFar = manager.resolveEntityAsset("aircraft", 320_000.0);
        AssetManager.AssetSpec missileNear = manager.resolveMissileAsset(20_000.0);
        AssetManager.AssetSpec missileFar = manager.resolveMissileAsset(260_000.0);

        assertTrue(
                !aircraftNear.assetId().equals(aircraftFar.assetId()),
                String.format(
                        "expected aircraft LOD id change with depth (near=%s far=%s)",
                        aircraftNear.assetId(),
                        aircraftFar.assetId()));
        assertTrue(
                !aircraftMid.assetId().isBlank(),
                "mid-range aircraft LOD should resolve a valid asset id");
        assertTrue(
                !missileNear.assetId().equals(missileFar.assetId()),
                String.format(
                        "expected missile LOD id change with depth (near=%s far=%s)",
                        missileNear.assetId(),
                        missileFar.assetId()));
    }

    private void testRunReportProvidesStructuredPostRunMetrics() {
        SimulationRunner.RunReport report =
                SimulationRunner.runScenarioReport(config, "clean_intercept", 28.0, 911L, "BLUE", 16);
        assertTrue("clean_intercept".equals(report.scenario()), "report scenario mismatch");
        assertTrue(report.simulatedTimeS() >= 27.0, "simulated duration should approach requested duration");
        assertTrue(report.totalEntities() >= report.aliveEntities(), "alive entity count must not exceed total entities");
        assertTrue(report.totalEvents() >= report.recentEvents().size(), "recent events cannot exceed total events");
        assertTrue(!report.sides().isEmpty(), "expected side reports in structured run report");
        boolean hasBlueSide = report.sides().stream().anyMatch(side -> "BLUE".equals(side.sideId()));
        assertTrue(hasBlueSide, "expected BLUE side snapshot in structured run report");
    }

    private void testReportWritersExportJsonMarkdownAndCatalog() throws Exception {
        SimulationRunner.RunReport report =
                SimulationRunner.runScenarioReport(config, "jammer_escort", 24.0, 917L, "BLUE", 12);
        Path dir = Files.createTempDirectory("airbattle_report_export_");
        Path json = dir.resolve("report.json");
        Path md = dir.resolve("report.md");
        Path catalog = dir.resolve("catalog.json");

        ReportWriters.writeRunReportJson(json, report);
        ReportWriters.writeRunReportMarkdown(md, report);
        ReportWriters.writeScenarioCatalogJson(catalog, SimulationRunner.listScenarioInfos());

        String jsonText = Files.readString(json);
        String mdText = Files.readString(md);
        String catalogText = Files.readString(catalog);

        assertTrue(jsonText.contains("\"scenario\""), "run report json should include scenario field");
        assertTrue(jsonText.contains("\"event_counts\""), "run report json should include event_counts");
        assertTrue(mdText.contains("# AirBattle Run Report"), "markdown report should include title header");
        assertTrue(mdText.contains("## Side Snapshot"), "markdown report should include side snapshot section");
        assertTrue(catalogText.contains("\"scenarios\""), "catalog export should include scenarios array");
        assertTrue(catalogText.contains("\"clean_intercept\""), "catalog export should include baseline scenario key");
    }

    private void testUserDataStoreMigrationAndRunHistory() throws Exception {
        Path dir = Files.createTempDirectory("airbattle_user_data_");
        Path legacyLog = dir.resolve("history.log");
        Files.writeString(legacyLog, "legacy run line A\nlegacy run line B\n");

        UserDataStore.MigrationResult migrated = UserDataStore.initializeOrMigrate(dir);
        assertTrue(migrated.schemaAfter() == UserDataStore.CURRENT_SCHEMA_VERSION, "user data schema should migrate to current");
        assertTrue(Files.isRegularFile(dir.resolve("run_history.jsonl")), "run_history.jsonl should exist after migration");
        assertTrue(Files.isRegularFile(dir.resolve("history.log.migrated")), "legacy history log should be renamed after migration");

        SimulationRunner.RunReport report =
                SimulationRunner.runScenarioReport(config, "network_degradation", 12.0, 923L, "BLUE", 8);
        UserDataStore.appendRunReport(dir, report);
        List<String> tail = UserDataStore.tailHistory(dir, 5);
        assertTrue(!tail.isEmpty(), "run history tail should not be empty");
        assertTrue(
                tail.stream().anyMatch(line -> line.contains("\"scenario\":\"network_degradation\"")),
                "run history should include appended scenario record");
    }

    private void testCampaignStateStoreMigrationAndMissionRecord() throws Exception {
        Path userDataDir = Files.createTempDirectory("airbattle_campaign_data_");
        Path profileDir = CampaignStateStore.profileDir(userDataDir, "alpha");
        Files.createDirectories(profileDir);
        Path legacy = profileDir.resolve("campaign_v1.properties");
        Files.writeString(
                legacy,
                "missions_played=3\n"
                        + "victories=1\n"
                        + "defeats=1\n"
                        + "draws=1\n"
                        + "average_score=0.55\n"
                        + "last_scenario=clean_intercept\n"
                        + "last_seed=42\n"
                        + "last_mission_score=0.52\n"
                        + "last_outcome=DRAW\n");

        CampaignStateStore.MigrationResult migration = CampaignStateStore.initializeOrMigrate(userDataDir, "alpha");
        assertTrue(
                migration.schemaAfter() == CampaignStateStore.CURRENT_SCHEMA_VERSION,
                "campaign schema should migrate to current");
        assertTrue(
                Files.isRegularFile(profileDir.resolve("campaign_v1.properties.migrated")),
                "legacy campaign file should be renamed after migration");

        CampaignStateStore.CampaignSnapshot before = CampaignStateStore.loadSnapshot(userDataDir, "alpha");
        assertTrue(before.missionsPlayed() == 3, "expected migrated missions_played=3");

        SimulationRunner.RunReport report =
                SimulationRunner.runScenarioReport(config, "clean_intercept", 10.0, 929L, "BLUE", 8);
        CampaignStateStore.CampaignSnapshot after =
                CampaignStateStore.recordMission(userDataDir, "alpha", report);

        assertTrue(
                after.missionsPlayed() == before.missionsPlayed() + 1,
                "campaign mission count should increment after recordMission");
        List<String> campaignTail = CampaignStateStore.tailHistory(userDataDir, "alpha", 5);
        assertTrue(!campaignTail.isEmpty(), "campaign history should have at least one line");
        assertTrue(
                campaignTail.stream().anyMatch(line -> line.contains("\"scenario\":\"clean_intercept\"")),
                "campaign history should include recorded scenario");
    }

    private void testCampaignNextMissionPlanningAndRender() throws Exception {
        Path userDataDir = Files.createTempDirectory("airbattle_campaign_next_");
        CampaignStateStore.initializeOrMigrate(userDataDir, "planner");
        CampaignStateStore.NextMissionPlan initialPlan = CampaignStateStore.planNextMission(userDataDir, "planner");
        assertTrue("clean_intercept".equals(initialPlan.scenario()), "fresh campaign should start from clean_intercept");

        SimulationRunner.RunReport report =
                SimulationRunner.runScenarioReport(config, "clean_intercept", 20.0, 947L, "BLUE", 8);
        CampaignStateStore.CampaignSnapshot after = CampaignStateStore.recordMission(userDataDir, "planner", report);
        CampaignStateStore.NextMissionPlan plan = CampaignStateStore.planNextMission(userDataDir, "planner");

        assertTrue(
                plan.scenario().equals(after.nextScenarioHint()),
                "planned next mission should match persisted nextScenarioHint");
        assertTrue(plan.defaultDurationS() > 0.0, "planned mission duration should be positive");

        String rendered = CampaignStateStore.renderNextMission(plan);
        assertTrue(
                rendered.contains("campaign_next scenario=" + plan.scenario()),
                "renderNextMission should include selected scenario");
        assertTrue(rendered.contains("next_zh="), "renderNextMission should include Chinese rationale");

        List<String> historyTail = CampaignStateStore.tailHistory(userDataDir, "planner", 5);
        assertTrue(
                historyTail.stream().anyMatch(line -> line.contains("\"next_scenario\":")),
                "campaign history should persist next_scenario field");
    }

    private void testCampaignDoctrineAdaptationAndBranchPersistence() throws Exception {
        Path userDataDir = Files.createTempDirectory("airbattle_campaign_doctrine_");
        CampaignStateStore.initializeOrMigrate(userDataDir, "doctrine");
        CampaignStateStore.CampaignSnapshot before = CampaignStateStore.loadSnapshot(userDataDir, "doctrine");
        assertTrue("BALANCED_PRESSURE".equals(before.enemyDoctrineKey()), "new campaign should start with balanced doctrine");

        SimulationRunner.RunReport report =
                SimulationRunner.runScenarioReport(config, "network_intrusion", 24.0, 971L, "BLUE", 8);
        CampaignStateStore.CampaignSnapshot after = CampaignStateStore.recordMission(userDataDir, "doctrine", report);
        CampaignStateStore.NextMissionPlan plan = CampaignStateStore.planNextMission(userDataDir, "doctrine");

        assertTrue(
                after.enemyAdaptationLevel() >= 0 && after.enemyAdaptationLevel() <= 5,
                "enemy adaptation level should remain bounded");
        assertTrue(
                after.networkThreatBias() >= 0.0
                        && after.networkThreatBias() <= 1.0
                        && after.deceptionThreatBias() >= 0.0
                        && after.deceptionThreatBias() <= 1.0,
                "campaign threat biases should remain normalized");
        assertTrue(!after.nextBranchKey().isBlank(), "next branch key should be persisted in campaign state");
        assertTrue(
                plan.doctrineKey().equals(after.enemyDoctrineKey()),
                "planned doctrine should match persisted doctrine state");
        assertTrue(
                plan.branchKey().equals(after.nextBranchKey()),
                "planned branch should match persisted next branch");

        String renderedStatus = CampaignStateStore.renderStatus(after);
        String renderedNext = CampaignStateStore.renderNextMission(plan);
        assertTrue(renderedStatus.contains("doctrine="), "campaign status should print doctrine fields");
        assertTrue(renderedNext.contains("branch="), "campaign next output should print branch fields");

        List<String> historyTail = CampaignStateStore.tailHistory(userDataDir, "doctrine", 5);
        assertTrue(
                historyTail.stream().anyMatch(line -> line.contains("\"enemy_doctrine\":")),
                "campaign history should persist doctrine fields");
    }

    private void testCampaignRoadmapAndPathReplayViews() throws Exception {
        Path userDataDir = Files.createTempDirectory("airbattle_campaign_views_");
        CampaignStateStore.initializeOrMigrate(userDataDir, "views");

        SimulationRunner.RunReport r1 =
                SimulationRunner.runScenarioReport(config, "clean_intercept", 16.0, 977L, "BLUE", 8);
        CampaignStateStore.CampaignSnapshot s1 = CampaignStateStore.recordMission(userDataDir, "views", r1);
        SimulationRunner.RunReport r2 =
                SimulationRunner.runScenarioReport(config, "network_intrusion", 20.0, 983L, "BLUE", 8);
        CampaignStateStore.CampaignSnapshot s2 = CampaignStateStore.recordMission(userDataDir, "views", r2);

        String roadmap = CampaignStateStore.renderRoadmap(s2);
        String mermaid = CampaignStateStore.renderRoadmapMermaid(s2);
        String pathReplay = CampaignStateStore.renderPathReplay(userDataDir, "views", 10);

        assertTrue(roadmap.contains("campaign_roadmap profile=views"), "roadmap should include profile header");
        assertTrue(roadmap.contains("doctrine_route doctrine="), "roadmap should include doctrine routes");

        assertTrue(mermaid.contains("flowchart TD"), "mermaid output should declare flowchart");
        assertTrue(mermaid.contains("next:"), "mermaid output should include current next-node marker");

        assertTrue(pathReplay.contains("campaign_path profile=views"), "path replay should include profile header");
        assertTrue(pathReplay.contains("#1 scenario="), "path replay should include numbered mission lines");
        assertTrue(pathReplay.contains("doctrine="), "path replay should include doctrine field");
        assertTrue(pathReplay.contains("branch="), "path replay should include branch field");
    }

    private void testMissionScoringProvidesObjectiveDepth() {
        String scenario = "network_degradation";
        InitialCounts counts = initialCounts(scenario, "BLUE");
        SimulationState state = run(scenario, 30.0, 17L);
        MissionScoring.MissionScore score = MissionScoring.evaluate(
                state, "BLUE", counts.friendlyInitial, counts.enemyInitial, 30.0, scenario);

        assertTrue(score.totalScore() >= 0.0 && score.totalScore() <= 1.0, "score should remain normalized");
        assertTrue(score.objectives().size() >= 4, "expected multi-objective scoring depth");
        assertTrue(
                score.victoryThreshold() > score.defeatThreshold(),
                "victory threshold should be higher than defeat threshold");
        boolean hasNetworkObjective = score.objectives().stream().anyMatch(o -> "NETWORK_INTEGRITY".equals(o.key()));
        assertTrue(hasNetworkObjective, "expected scenario-specific objective set");
    }

    private void testFlightPresetApiAppliesExpectedCommands() {
        SimulationRunner.LiveSession session = SimulationRunner.createLiveSession(config, "clean_intercept", 241L);
        session.setFlightPreset("BLUE-1", "energy");
        SimulationRunner.FrameSnapshot snapEnergy = session.snapshot("BLUE", 40.0, 0);
        SimulationRunner.EntitySnapshot blueEnergy = findEntitySnapshot(snapEnergy.entities(), "BLUE-1");
        assertTrue(blueEnergy != null, "expected BLUE-1 in live session snapshot");
        assertTrue(blueEnergy.flightModelEnabled(), "expected flight model on after preset apply");
        assertTrue(Math.abs(blueEnergy.throttle() - 1.0) < 1e-6, "expected energy preset throttle=1.0");
        assertTrue(Math.abs(blueEnergy.turnRateDegPerS()) < 1e-6, "expected energy preset turn cmd=0");
        assertTrue(Math.abs(blueEnergy.climbRateMps() - 15.0) < 1e-6, "expected energy preset climb cmd=15");

        session.setFlightPreset("BLUE-1", "defensive");
        SimulationRunner.FrameSnapshot snapDef = session.snapshot("BLUE", 40.0, 0);
        SimulationRunner.EntitySnapshot blueDef = findEntitySnapshot(snapDef.entities(), "BLUE-1");
        assertTrue(blueDef != null, "expected BLUE-1 in live session snapshot");
        assertTrue(Math.abs(blueDef.throttle() - 0.84) < 1e-6, "expected defensive preset throttle=0.84");
        assertTrue(Math.abs(blueDef.turnRateDegPerS() - 18.0) < 1e-6, "expected defensive preset turn cmd=18");
        assertTrue(Math.abs(blueDef.climbRateMps() - 6.0) < 1e-6, "expected defensive preset climb cmd=6");
    }

    private void testLiveControlApiClampsAndToggles() {
        SimulationRunner.LiveSession session = SimulationRunner.createLiveSession(config, "clean_intercept", 247L);
        List<String> blueEntities = session.listEntitiesForSide("BLUE");
        assertTrue(!blueEntities.isEmpty(), "expected BLUE entity list");
        assertTrue("BLUE-1".equals(blueEntities.get(0)), "expected sorted BLUE entity ids");
        assertTrue(session.isAlive("BLUE-1"), "expected BLUE-1 alive at live session start");

        session.setThrottle("BLUE-1", 1.7);
        session.setTurnRate("BLUE-1", 95.0);
        session.setClimbRate("BLUE-1", -240.0);
        session.setRadar("BLUE-1", false);
        session.setJammer("BLUE-1", true);
        SimulationRunner.FrameSnapshot snapshotOn = session.snapshot("BLUE", 40.0, 0);
        SimulationRunner.EntitySnapshot blueOn = findEntitySnapshot(snapshotOn.entities(), "BLUE-1");
        assertTrue(blueOn != null, "expected BLUE-1 snapshot for live controls");
        assertTrue(Math.abs(blueOn.throttle() - 1.0) < 1e-6, "expected throttle clamp upper bound");
        assertTrue(Math.abs(blueOn.turnRateDegPerS() - 60.0) < 1e-6, "expected turn-rate clamp upper bound");
        assertTrue(Math.abs(blueOn.climbRateMps() + 100.0) < 1e-6, "expected climb-rate clamp lower bound");
        assertTrue(!blueOn.radarOn(), "expected radar toggle off");
        assertTrue(blueOn.jammerOn(), "expected jammer toggle on");

        session.setJammer("BLUE-1", false);
        session.setFlightModel("BLUE-1", false);
        SimulationRunner.FrameSnapshot snapshotOff = session.snapshot("BLUE", 40.0, 0);
        SimulationRunner.EntitySnapshot blueOff = findEntitySnapshot(snapshotOff.entities(), "BLUE-1");
        assertTrue(blueOff != null, "expected BLUE-1 snapshot after disabling flight model");
        assertTrue(!blueOff.flightModelEnabled(), "expected flight model disabled state");
        assertTrue(Math.abs(blueOff.throttle() - 0.5) < 1e-6, "expected flight-model-off throttle reset");
        assertTrue(Math.abs(blueOff.turnRateDegPerS()) < 1e-6, "expected flight-model-off turn reset");
        assertTrue(Math.abs(blueOff.climbRateMps()) < 1e-6, "expected flight-model-off climb reset");
        assertTrue(!blueOff.jammerOn(), "expected jammer toggle off");
    }

    private void testFlightPresetEnergyOutclimbsCruise() {
        List<Entity> energyEntities = Scenarios.cleanIntercept();
        List<Entity> cruiseEntities = Scenarios.cleanIntercept();
        Entity energyBlue = null;
        for (Entity entity : energyEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                energyBlue = entity;
                break;
            }
        }
        Entity cruiseBlue = null;
        for (Entity entity : cruiseEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                cruiseBlue = entity;
                break;
            }
        }
        assertTrue(energyBlue != null && cruiseBlue != null, "expected BLUE-1 in clean_intercept copies");
        energyBlue.flightModelEnabled = true;
        energyBlue.throttleCommand = 1.0;
        energyBlue.turnRateCommandDegPerS = 0.0;
        energyBlue.climbRateCommandMps = 15.0;

        cruiseBlue.flightModelEnabled = true;
        cruiseBlue.throttleCommand = 0.62;
        cruiseBlue.turnRateCommandDegPerS = 0.0;
        cruiseBlue.climbRateCommandMps = 0.0;

        SimulationEngine energyEngine = new SimulationEngine(config, energyEntities, 257L);
        for (int i = 0; i < 220; i++) {
            energyEngine.step();
        }
        SimulationEngine cruiseEngine = new SimulationEngine(config, cruiseEntities, 257L);
        for (int i = 0; i < 220; i++) {
            cruiseEngine.step();
        }

        assertTrue(
                energyBlue.transform.positionM.z() > cruiseBlue.transform.positionM.z() + 120.0,
                String.format(
                        "expected energy preset profile to gain more altitude than cruise (energy=%.1f cruise=%.1f)",
                        energyBlue.transform.positionM.z(),
                        cruiseBlue.transform.positionM.z()));
    }

    private void testSimpleFlightModelChangesHeadingAndSpeed() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in clean_intercept");

        blue.flightModelEnabled = true;
        blue.throttleCommand = 0.95;
        blue.turnRateCommandDegPerS = 8.0;
        double initialSpeed = planarSpeed(blue.kinematics.velocityMps);
        double initialHeading = Math.atan2(blue.kinematics.velocityMps.y(), blue.kinematics.velocityMps.x());

        SimulationEngine engine = new SimulationEngine(config, entities, 23L);
        for (int i = 0; i < 20; i++) {
            engine.step();
        }

        double finalSpeed = planarSpeed(blue.kinematics.velocityMps);
        double finalHeading = Math.atan2(blue.kinematics.velocityMps.y(), blue.kinematics.velocityMps.x());
        double headingDelta = Math.abs(wrapAngle(finalHeading - initialHeading));

        assertTrue(
                headingDelta > Math.toRadians(2.0),
                String.format(
                        "expected heading change from turn command (deltaDeg=%.2f)",
                        Math.toDegrees(headingDelta)));
        assertTrue(
                finalSpeed > initialSpeed - 80.0,
                String.format(
                        "expected speed to remain controllable under moderate turn (initial=%.2f final=%.2f)",
                        initialSpeed,
                        finalSpeed));
    }

    private void testSimpleFlightModelRespondsToClimbCommand() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in clean_intercept");

        blue.flightModelEnabled = true;
        blue.throttleCommand = 0.7;
        blue.climbRateCommandMps = 35.0;
        double initialAlt = blue.transform.positionM.z();
        SimulationEngine engine = new SimulationEngine(config, entities, 31L);
        for (int i = 0; i < 25; i++) {
            engine.step();
        }

        double finalAlt = blue.transform.positionM.z();
        assertTrue(
                finalAlt > initialAlt + 3.0,
                String.format(
                        "expected climb command to increase altitude (initial=%.1f final=%.1f vz=%.1f)",
                        initialAlt,
                        finalAlt,
                        blue.kinematics.velocityMps.z()));
        assertTrue(blue.kinematics.velocityMps.z() > 1.0, "expected positive vertical velocity after climb command");
    }

    private void testEnergyEnvelopeLimitsTurnAndConsumesSpeed() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in clean_intercept");

        blue.flightModelEnabled = true;
        blue.throttleCommand = 0.85;
        blue.turnRateCommandDegPerS = 28.0;
        double initialSpeed = planarSpeed(blue.kinematics.velocityMps);

        SimulationEngine engine = new SimulationEngine(config, entities, 37L);
        for (int i = 0; i < 25; i++) {
            engine.step();
        }

        double finalSpeed = planarSpeed(blue.kinematics.velocityMps);
        assertTrue(
                Math.abs(blue.lastActualTurnRateDegPerS) < Math.abs(blue.turnRateCommandDegPerS),
                "expected energy envelope to limit actual turn rate below command");
        assertTrue(
                finalSpeed < initialSpeed + 35.0,
                String.format(
                        "expected high-turn induced drag to cap speed growth (initial=%.1f final=%.1f)",
                        initialSpeed,
                        finalSpeed));
        assertTrue(blue.lastTurnEnvelope <= 1.0 && blue.lastTurnEnvelope >= 0.15, "expected normalized turn envelope");
    }

    private void testAltitudeDensityReducesTurnAuthorityAndSpecificExcessAccel() {
        List<Entity> lowAltEntities = Scenarios.cleanIntercept();
        Entity low = null;
        for (Entity entity : lowAltEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                low = entity;
                break;
            }
        }
        assertTrue(low != null, "expected BLUE-1 in low-alt scenario");
        low.transform.positionM = new airbattle.Math3D.Vec3(
                low.transform.positionM.x(), low.transform.positionM.y(), 2_000.0);
        low.flightModelEnabled = true;
        low.throttleCommand = 0.82;
        low.turnRateCommandDegPerS = 22.0;

        SimulationEngine lowEngine = new SimulationEngine(config, lowAltEntities, 41L);
        for (int i = 0; i < 25; i++) {
            lowEngine.step();
        }

        List<Entity> highAltEntities = Scenarios.cleanIntercept();
        Entity high = null;
        for (Entity entity : highAltEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                high = entity;
                break;
            }
        }
        assertTrue(high != null, "expected BLUE-1 in high-alt scenario");
        high.transform.positionM = new airbattle.Math3D.Vec3(
                high.transform.positionM.x(), high.transform.positionM.y(), 16_000.0);
        high.flightModelEnabled = true;
        high.throttleCommand = 0.82;
        high.turnRateCommandDegPerS = 22.0;

        SimulationEngine highEngine = new SimulationEngine(config, highAltEntities, 43L);
        for (int i = 0; i < 25; i++) {
            highEngine.step();
        }

        assertTrue(high.lastAirDensityRatio < low.lastAirDensityRatio, "expected lower density ratio at high altitude");
        assertTrue(
                Math.abs(high.lastActualTurnRateDegPerS) < Math.abs(low.lastActualTurnRateDegPerS),
                "expected reduced turn authority at high altitude");
        assertTrue(
                high.lastNormalLoadG <= low.lastNormalLoadG,
                "expected lower achievable normal-load at high altitude");
    }

    private void testClimbCommandConsumesEnergyComparedToLevelFlight() {
        List<Entity> climbEntities = Scenarios.cleanIntercept();
        Entity climb = null;
        for (Entity entity : climbEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                climb = entity;
                break;
            }
        }
        assertTrue(climb != null, "expected BLUE-1 in climb scenario");
        climb.flightModelEnabled = true;
        climb.throttleCommand = 0.72;
        climb.turnRateCommandDegPerS = 0.0;
        climb.climbRateCommandMps = 45.0;
        SimulationEngine climbEngine = new SimulationEngine(config, climbEntities, 47L);
        for (int i = 0; i < 35; i++) {
            climbEngine.step();
        }
        double climbSpeed = planarSpeed(climb.kinematics.velocityMps);
        double climbAlt = climb.transform.positionM.z();

        List<Entity> levelEntities = Scenarios.cleanIntercept();
        Entity level = null;
        for (Entity entity : levelEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                level = entity;
                break;
            }
        }
        assertTrue(level != null, "expected BLUE-1 in level-flight scenario");
        level.flightModelEnabled = true;
        level.throttleCommand = 0.72;
        level.turnRateCommandDegPerS = 0.0;
        level.climbRateCommandMps = 0.0;
        SimulationEngine levelEngine = new SimulationEngine(config, levelEntities, 49L);
        for (int i = 0; i < 35; i++) {
            levelEngine.step();
        }
        double levelSpeed = planarSpeed(level.kinematics.velocityMps);
        double levelAlt = level.transform.positionM.z();

        assertTrue(
                climbAlt > levelAlt + 8.0,
                String.format(
                        "expected sustained climb profile to gain altitude (climbAlt=%.1f levelAlt=%.1f)",
                        climbAlt,
                        levelAlt));
        assertTrue(
                climbSpeed <= levelSpeed + 20.0,
                String.format(
                        "expected climb profile to keep speed in controllable band (climbSpeed=%.1f levelSpeed=%.1f)",
                        climbSpeed,
                        levelSpeed));
    }

    private void testBankResponseBuildsUnderTurnCommand() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in clean_intercept");
        blue.flightModelEnabled = true;
        blue.throttleCommand = 0.78;
        blue.turnRateCommandDegPerS = 20.0;
        SimulationEngine engine = new SimulationEngine(config, entities, 53L);
        for (int i = 0; i < 20; i++) {
            engine.step();
        }

        assertTrue(Math.abs(blue.lastBankAngleDeg) > 4.0, "expected bank angle response under turn command");
        assertTrue(
                Math.signum(blue.lastBankAngleDeg) == Math.signum(blue.lastActualTurnRateDegPerS),
                "expected bank angle and turn direction to align");
    }

    private void testTransonicDragRiseReducesHighMachAcceleration() {
        List<Entity> lowMachEntities = Scenarios.cleanIntercept();
        Entity low = null;
        for (Entity entity : lowMachEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                low = entity;
                break;
            }
        }
        assertTrue(low != null, "expected BLUE-1 in low-mach scenario");
        low.kinematics.velocityMps = new airbattle.Math3D.Vec3(250.0, 0.0, 0.0);
        low.flightModelEnabled = true;
        low.throttleCommand = 0.92;
        low.turnRateCommandDegPerS = 0.0;
        low.climbRateCommandMps = 0.0;
        SimulationEngine lowEngine = new SimulationEngine(config, lowMachEntities, 59L);
        for (int i = 0; i < 30; i++) {
            lowEngine.step();
        }
        double lowDelta = planarSpeed(low.kinematics.velocityMps) - 250.0;

        List<Entity> highMachEntities = Scenarios.cleanIntercept();
        Entity high = null;
        for (Entity entity : highMachEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                high = entity;
                break;
            }
        }
        assertTrue(high != null, "expected BLUE-1 in high-mach scenario");
        high.kinematics.velocityMps = new airbattle.Math3D.Vec3(330.0, 0.0, 0.0);
        high.flightModelEnabled = true;
        high.throttleCommand = 0.92;
        high.turnRateCommandDegPerS = 0.0;
        high.climbRateCommandMps = 0.0;
        SimulationEngine highEngine = new SimulationEngine(config, highMachEntities, 61L);
        for (int i = 0; i < 30; i++) {
            highEngine.step();
        }
        double highDelta = planarSpeed(high.kinematics.velocityMps) - 330.0;

        assertTrue(high.lastMach > low.lastMach, "expected high-mach case to remain faster in mach terms");
        assertTrue(
                highDelta < lowDelta,
                String.format("expected transonic drag rise to reduce acceleration (low=%.2f high=%.2f)", lowDelta, highDelta));
    }

    private void testLowSpeedStallFactorReducesTurnAuthority() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in low-speed stall scenario");
        blue.kinematics.velocityMps = new airbattle.Math3D.Vec3(190.0, 0.0, 0.0);
        blue.flightModelEnabled = true;
        blue.throttleCommand = 0.65;
        blue.turnRateCommandDegPerS = 25.0;
        blue.climbRateCommandMps = 15.0;
        SimulationEngine engine = new SimulationEngine(config, entities, 67L);
        for (int i = 0; i < 25; i++) {
            engine.step();
        }

        assertTrue(blue.lastStallFactor < 0.80, "expected degraded stall factor near low-speed envelope edge");
        assertTrue(
                Math.abs(blue.lastActualTurnRateDegPerS) < Math.abs(blue.turnRateCommandDegPerS),
                "expected low-speed stall regime to reduce actual turn authority");
    }

    private void testThrottleResponseLagCreatesCommandActualGap() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in throttle-response scenario");
        blue.flightModelEnabled = true;
        blue.lastThrottleActual = 0.18;
        blue.throttleCommand = 1.0;
        blue.turnRateCommandDegPerS = 0.0;
        blue.climbRateCommandMps = 0.0;

        SimulationEngine engine = new SimulationEngine(config, entities, 71L);
        engine.step();
        double first = blue.lastThrottleActual;
        for (int i = 0; i < 24; i++) {
            engine.step();
        }
        double settled = blue.lastThrottleActual;

        assertTrue(first > 0.18, "expected first-step throttle rise toward command");
        assertTrue(first < 0.90, "expected first-step throttle lag (not instant full throttle)");
        assertTrue(settled > first, "expected throttle to continue converging after first step");
    }

    private void testHighMachGLimitReducesTurnLoad() {
        List<Entity> lowMachEntities = Scenarios.cleanIntercept();
        Entity low = null;
        for (Entity entity : lowMachEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                low = entity;
                break;
            }
        }
        assertTrue(low != null, "expected BLUE-1 in low-mach g-limit scenario");
        low.kinematics.velocityMps = new airbattle.Math3D.Vec3(250.0, 0.0, 0.0);
        low.flightModelEnabled = true;
        low.throttleCommand = 0.92;
        low.turnRateCommandDegPerS = 24.0;
        low.climbRateCommandMps = 0.0;
        SimulationEngine lowEngine = new SimulationEngine(config, lowMachEntities, 73L);
        for (int i = 0; i < 35; i++) {
            lowEngine.step();
        }

        List<Entity> highMachEntities = Scenarios.cleanIntercept();
        Entity high = null;
        for (Entity entity : highMachEntities) {
            if ("BLUE-1".equals(entity.entityId)) {
                high = entity;
                break;
            }
        }
        assertTrue(high != null, "expected BLUE-1 in high-mach g-limit scenario");
        high.kinematics.velocityMps = new airbattle.Math3D.Vec3(365.0, 0.0, 0.0);
        high.flightModelEnabled = true;
        high.throttleCommand = 0.92;
        high.turnRateCommandDegPerS = 24.0;
        high.climbRateCommandMps = 0.0;
        SimulationEngine highEngine = new SimulationEngine(config, highMachEntities, 79L);
        for (int i = 0; i < 35; i++) {
            highEngine.step();
        }

        assertTrue(high.lastMach > low.lastMach, "expected high-mach case to remain faster in Mach terms");
        assertTrue(
                high.lastMachGAuthority < low.lastMachGAuthority,
                "expected compressibility g-authority factor to shrink at higher Mach");
        assertTrue(
                Math.abs(high.lastActualTurnRateDegPerS) < Math.abs(low.lastActualTurnRateDegPerS),
                "expected high Mach to reduce sustainable turn performance under same command");
    }

    private void testGOnsetLimitPreventsInstantLoadSpike() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in g-onset scenario");
        blue.flightModelEnabled = true;
        blue.throttleCommand = 0.85;
        blue.turnRateCommandDegPerS = 26.0;
        blue.climbRateCommandMps = 0.0;
        SimulationEngine engine = new SimulationEngine(config, entities, 83L);

        engine.step();
        double firstStepG = blue.lastNormalLoadG;
        for (int i = 0; i < 20; i++) {
            engine.step();
        }
        double builtG = blue.lastNormalLoadG;

        double maxFirstStep = 1.0 + config.flight.gOnsetLimitPerS() * config.dt() + 0.05;
        assertTrue(firstStepG <= maxFirstStep, "expected first-step g build to obey onset limit");
        assertTrue(builtG > firstStepG + 0.35, "expected g to build over time, not jump instantly");
    }

    private void testAttitudeAnglesRespondToTurnAndClimbCommands() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in attitude-response scenario");
        blue.flightModelEnabled = true;
        blue.throttleCommand = 0.82;
        blue.turnRateCommandDegPerS = 17.0;
        blue.climbRateCommandMps = 22.0;

        SimulationEngine engine = new SimulationEngine(config, entities, 89L);
        for (int i = 0; i < 28; i++) {
            engine.step();
        }

        assertTrue(Math.abs(blue.transform.rollDeg) > 4.0, "expected roll attitude under turn command");
        assertTrue(Math.abs(blue.transform.pitchDeg) > 2.0, "expected pitch attitude under climb command");
        assertTrue(Math.abs(blue.transform.yawDeg) > 2.0, "expected yaw heading evolution under sustained turn");
        assertTrue(
                Math.abs(blue.lastYawRateDegPerS) > 1.0,
                "expected non-zero yaw rate in turning flight");
    }

    private void testAoaAndSideslipRemainBoundedInAggressiveManeuver() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in aoa-beta scenario");
        blue.flightModelEnabled = true;
        blue.throttleCommand = 0.90;
        blue.turnRateCommandDegPerS = 24.0;
        blue.climbRateCommandMps = 28.0;

        SimulationEngine engine = new SimulationEngine(config, entities, 97L);
        for (int i = 0; i < 35; i++) {
            engine.step();
        }

        assertTrue(
                Math.abs(blue.lastAngleOfAttackDeg) <= 45.0,
                "expected aoa proxy to remain in bounded physical range");
        assertTrue(
                Math.abs(blue.lastSideslipDeg) <= 45.0,
                "expected sideslip proxy to remain in bounded physical range");
        assertTrue(blue.attitudeInitialized, "expected attitude state to initialize in 6DOF-lite model");
    }

    private void testControlSurfaceCommandsDriveAngularDynamics() {
        List<Entity> entities = Scenarios.cleanIntercept();
        Entity blue = null;
        for (Entity entity : entities) {
            if ("BLUE-1".equals(entity.entityId)) {
                blue = entity;
                break;
            }
        }
        assertTrue(blue != null, "expected BLUE-1 in control-surface dynamics scenario");
        blue.flightModelEnabled = true;
        blue.throttleCommand = 0.86;
        blue.turnRateCommandDegPerS = 20.0;
        blue.climbRateCommandMps = 18.0;
        SimulationEngine engine = new SimulationEngine(config, entities, 101L);
        double maxAil = 0.0;
        double maxEle = 0.0;
        double maxRollRate = 0.0;
        double maxPitchRate = 0.0;
        double maxYawRate = 0.0;
        for (int i = 0; i < 30; i++) {
            engine.step();
            maxAil = Math.max(maxAil, Math.abs(blue.lastAileronCommand));
            maxEle = Math.max(maxEle, Math.abs(blue.lastElevatorCommand));
            maxRollRate = Math.max(maxRollRate, Math.abs(blue.lastRollRateDegPerS));
            maxPitchRate = Math.max(maxPitchRate, Math.abs(blue.lastPitchRateDegPerS));
            maxYawRate = Math.max(maxYawRate, Math.abs(blue.lastYawRateDegPerS));
        }

        assertTrue(maxAil > 0.05, "expected non-zero aileron command under turn demand");
        assertTrue(maxEle > 0.05, "expected non-zero elevator command under climb demand");
        assertTrue(maxRollRate > 1.0, "expected roll-rate response from control moments");
        assertTrue(maxPitchRate > 1.0, "expected pitch-rate response from control moments");
        assertTrue(maxYawRate > 1.0, "expected yaw-rate response from control moments");
    }

    private void testLiveSessionSnapshotIncludesTrackStalenessAndMissiles() {
        SimulationRunner.LiveSession session = SimulationRunner.createLiveSession(config, "clean_intercept", 11L);
        session.stepTicks(220);
        SimulationRunner.FrameSnapshot snapshot = session.snapshot("BLUE", 40.0, 12);
        assertTrue(snapshot.core() != null, "expected core snapshot payload");
        assertTrue(snapshot.derived() != null, "expected derived snapshot payload");
        assertTrue(snapshot.debug() != null, "expected debug snapshot payload");

        assertTrue(!snapshot.tracks().isEmpty(), "expected track snapshots");
        assertTrue(
                snapshot.tracks().stream().allMatch(t -> t.staleness() >= 0.0 && t.staleness() <= 1.0),
                "expected normalized track staleness");
        assertTrue(
                snapshot.tracks().stream().allMatch(t ->
                        t.positionSigmaM() > 0.0
                                && t.velocitySigmaMps() > 0.0
                                && t.jammingContamination() >= 0.0
                                && t.jammingContamination() <= 1.0
                                && t.sourceSummary() != null
                                && !t.sourceSummary().isBlank()),
                "expected track snapshot uncertainty/provenance payload");
        assertTrue(!snapshot.missiles().isEmpty(), "expected missile snapshots");
        assertTrue(
                snapshot.missiles().stream().allMatch(m ->
                        m.progress() >= 0.0
                                && m.progress() <= 1.0
                                && m.supportQuality() >= 0.0
                                && m.supportQuality() <= 1.0),
                "expected normalized missile progress/support values");

        Map<String, SimulationRunner.EntitySnapshot> entityById = new HashMap<>();
        for (SimulationRunner.EntitySnapshot entity : snapshot.entities()) {
            entityById.put(entity.entityId(), entity);
        }
        boolean hasTruthDrivenMissilePosition = false;
        for (SimulationRunner.MissileSnapshot missile : snapshot.missiles()) {
            SimulationRunner.EntitySnapshot shooter = entityById.get(missile.shooterEntityId());
            SimulationRunner.EntitySnapshot target = entityById.get(missile.targetEntityId());
            if (shooter == null || target == null) {
                continue;
            }
            double legacyX = shooter.x() + (target.x() - shooter.x()) * missile.progress();
            double legacyY = shooter.y() + (target.y() - shooter.y()) * missile.progress();
            double zLinear = shooter.z() + (target.z() - shooter.z()) * missile.progress();
            double legacyArc = 2000.0 * 4.0 * missile.progress() * (1.0 - missile.progress());
            double legacyZ = Math.max(0.0, zLinear + legacyArc);
            double dx = missile.x() - legacyX;
            double dy = missile.y() - legacyY;
            double dz = missile.z() - legacyZ;
            double deltaM = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (deltaM > 25.0) {
                hasTruthDrivenMissilePosition = true;
                break;
            }
        }
        assertTrue(
                hasTruthDrivenMissilePosition,
                "expected missile snapshot positions to diverge from legacy UI interpolation path");
    }

    private static void setEccmManualForSide(List<Entity> entities, String sideId, String manualMode) {
        for (Entity entity : entities) {
            if (entity.sideId.equals(sideId)) {
                entity.ew.eccmManual = manualMode;
            }
        }
    }

    private static double minNetworkTrustForSide(SimulationState state, String sideId) {
        double min = 1.0;
        for (Entity entity : state.entities.values()) {
            if (!sideId.equals(entity.sideId) || entity.network == null) {
                continue;
            }
            min = Math.min(min, entity.network.trustIntegrity);
        }
        return min;
    }

    private static long countSpoofEventsForReceiverSide(SimulationState state, String receiverSideId) {
        return state.eventLog.stream()
                .filter(e -> e.eventType == EventType.EW_REMOTE_TRUST_ATTACK)
                .filter(e -> {
                    String receiver = e.details.get("receiver");
                    if (receiver == null || receiver.isBlank()) {
                        return false;
                    }
                    Entity entity = state.entities.get(receiver);
                    return entity != null && receiverSideId.equals(entity.sideId);
                })
                .count();
    }

    private static double avgTrackQualityForSide(SimulationState state, String sideId) {
        double sum = 0.0;
        int count = 0;
        for (Entity entity : state.entities.values()) {
            if (!sideId.equals(entity.sideId) || !entity.alive) {
                continue;
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                sum += track.trackQuality;
                count += 1;
            }
        }
        return count == 0 ? 0.0 : sum / count;
    }

    private static double findRadarMeasurementJam(
            java.util.Map<String, java.util.List<Measurement>> radarMap, String detectorId, String targetId) {
        java.util.List<Measurement> list = radarMap.get(detectorId);
        if (list == null || list.isEmpty()) {
            return 0.0;
        }
        for (Measurement measurement : list) {
            if (targetId.equals(measurement.targetEntityId)) {
                return measurement.jammingContamination;
            }
        }
        return list.get(0).jammingContamination;
    }

    private InitialCounts initialCounts(String scenario, String playerSide) {
        int friendly = 0;
        int enemy = 0;
        for (Entity entity : Scenarios.buildScenario(scenario)) {
            if (entity.sideId.equals(playerSide)) {
                friendly += 1;
            } else {
                enemy += 1;
            }
        }
        return new InitialCounts(friendly, enemy);
    }

    private static final class InitialCounts {
        final int friendlyInitial;
        final int enemyInitial;

        InitialCounts(int friendlyInitial, int enemyInitial) {
            this.friendlyInitial = friendlyInitial;
            this.enemyInitial = enemyInitial;
        }
    }

    private static double planarSpeed(airbattle.Math3D.Vec3 v) {
        return Math.hypot(v.x(), v.y());
    }

    private static SimulationRunner.EntitySnapshot findEntitySnapshot(
            List<SimulationRunner.EntitySnapshot> entities, String entityId) {
        for (SimulationRunner.EntitySnapshot entity : entities) {
            if (entity.entityId().equals(entityId)) {
                return entity;
            }
        }
        return null;
    }

    private static double wrapAngle(double rad) {
        while (rad > Math.PI) {
            rad -= 2.0 * Math.PI;
        }
        while (rad < -Math.PI) {
            rad += 2.0 * Math.PI;
        }
        return rad;
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
