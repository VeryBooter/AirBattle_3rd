/*
 * EN: Data-driven campaign threat library that selects next-mission branches and adapts enemy doctrine.
 * 中文：数据驱动的战役威胁库，用于选择下一任务分支并进行敌方条令适应。
 */
package airbattle.campaign;

import airbattle.model.SimulationRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

final class ThreatLibrary {
    private static final Path LIBRARY_PATH = Path.of("configs", "campaign_threat_library.properties");
    private static final int MAX_TIER_SLOT = 4;
    private static final int MAX_ADAPTATION_LEVEL = 5;
    private static final String DOCTRINE_BALANCED = "BALANCED_PRESSURE";
    private static final String DOCTRINE_NETWORK = "NETWORK_ATTACK";
    private static final String DOCTRINE_DECEPTION = "DECEPTION_HEAVY";
    private static final String DOCTRINE_MULTI_VECTOR = "MULTI_VECTOR";
    private static volatile LibraryData cache;

    private ThreatLibrary() {}

    record DoctrineState(String doctrineKey, int adaptationLevel, double networkBias, double deceptionBias) {}

    record NextDirective(String scenario, String branchKey, String doctrineKey, String rationaleEn, String rationaleZh) {}

    record DoctrineTierRoute(String doctrineKey, int tierSlot, List<String> scenarios) {}

    record LibraryView(
            String fallbackScenario,
            String startScenario,
            String recoveryLowScenario,
            String recoveryHighScenario,
            String drawLowScenario,
            String drawHighScenario,
            List<DoctrineTierRoute> doctrineRoutes) {}

    static DoctrineState adaptDoctrine(
            CampaignStateStore.CampaignSnapshot before,
            SimulationRunner.RunReport report,
            String outcome,
            double threatLevel,
            int progressionTier) {
        double networkBias = clamp01(before.networkThreatBias());
        double deceptionBias = clamp01(before.deceptionThreatBias());
        int adaptation = clampAdaptation(before.enemyAdaptationLevel());

        SimulationRunner.ScenarioInfo info = SimulationRunner.getScenarioInfo(report.scenario());
        List<String> tags = info == null ? List.of() : info.tags();
        for (String rawTag : tags) {
            String tag = rawTag == null ? "" : rawTag.trim().toLowerCase(Locale.ROOT);
            if ("network".equals(tag) || "intrusion".equals(tag) || "trust".equals(tag) || "staleness".equals(tag)) {
                networkBias += 0.08;
            }
            if ("deception".equals(tag)
                    || "clutter".equals(tag)
                    || "uncertainty".equals(tag)
                    || "recovery".equals(tag)
                    || "passive".equals(tag)) {
                deceptionBias += 0.08;
            }
            if ("ew".equals(tag) || "jamming".equals(tag) || "combined_arms".equals(tag)) {
                networkBias += 0.03;
                deceptionBias += 0.03;
            }
        }

        if ("VICTORY".equals(outcome)) {
            adaptation += 1;
            networkBias += 0.03;
            deceptionBias += 0.03;
            if (threatLevel >= 0.75) {
                networkBias += 0.02;
                deceptionBias += 0.02;
            }
        } else if ("DEFEAT".equals(outcome)) {
            adaptation -= 1;
            networkBias -= 0.05;
            deceptionBias -= 0.05;
        } else {
            networkBias += 0.01;
            deceptionBias += 0.01;
            if (threatLevel >= 0.70) {
                adaptation += 1;
            }
        }

        adaptation = Math.max(adaptation, clampAdaptation(progressionTier / 2));
        adaptation = clampAdaptation(adaptation);
        networkBias = clamp01(networkBias);
        deceptionBias = clamp01(deceptionBias);

        String doctrineKey = selectDoctrine(outcome, threatLevel, adaptation, networkBias, deceptionBias);
        return new DoctrineState(doctrineKey, adaptation, networkBias, deceptionBias);
    }

    static NextDirective plan(CampaignStateStore.CampaignSnapshot snapshot) {
        LibraryData library = loadLibrary();
        String branch = branchFor(snapshot);
        String doctrine = normalizeDoctrine(snapshot.enemyDoctrineKey());

        List<String> candidates;
        if ("start".equals(branch)) {
            candidates = List.of(library.startScenario());
        } else if ("recovery_high".equals(branch)) {
            candidates = List.of(library.recoveryHighScenario());
        } else if ("recovery_low".equals(branch)) {
            candidates = List.of(library.recoveryLowScenario());
        } else if ("draw_high".equals(branch)) {
            candidates = List.of(library.drawHighScenario());
        } else if ("draw_low".equals(branch)) {
            candidates = List.of(library.drawLowScenario());
        } else {
            int tierSlot = clampTierSlot(snapshot.progressionTier() + (snapshot.enemyAdaptationLevel() / 2));
            candidates = library.doctrineTierCandidates(doctrine, tierSlot);
        }

        String scenario = pickScenario(candidates, snapshot.lastScenario(), library.fallbackScenario());
        String rationaleEn = rationaleEn(branch, doctrine, snapshot);
        String rationaleZh = rationaleZh(branch, doctrine, snapshot);
        return new NextDirective(scenario, branch, doctrine, rationaleEn, rationaleZh);
    }

    static LibraryView describeLibrary() {
        LibraryData library = loadLibrary();
        List<DoctrineTierRoute> routes = new ArrayList<>();
        List<String> doctrines = List.of(
                DOCTRINE_BALANCED,
                DOCTRINE_NETWORK,
                DOCTRINE_DECEPTION,
                DOCTRINE_MULTI_VECTOR);
        for (String doctrine : doctrines) {
            for (int tier = 0; tier <= MAX_TIER_SLOT; tier++) {
                List<String> scenarios = new ArrayList<>(library.doctrineTierCandidates(doctrine, tier));
                routes.add(new DoctrineTierRoute(doctrine, tier, scenarios));
            }
        }
        return new LibraryView(
                library.fallbackScenario(),
                library.startScenario(),
                library.recoveryLowScenario(),
                library.recoveryHighScenario(),
                library.drawLowScenario(),
                library.drawHighScenario(),
                routes);
    }

    private static String rationaleEn(String branch, String doctrine, CampaignStateStore.CampaignSnapshot snapshot) {
        if ("start".equals(branch)) {
            return "Campaign start: begin with baseline intercept to establish picture discipline.";
        }
        if ("recovery_high".equals(branch)) {
            return "Recovery branch under high threat: prioritize passive recovery and exposure control.";
        }
        if ("recovery_low".equals(branch)) {
            return "Recovery branch under manageable threat: rebuild support window with escort EW package.";
        }
        if ("draw_high".equals(branch)) {
            return "Draw at high pressure: stress-test network resilience before recommit.";
        }
        if ("draw_low".equals(branch)) {
            return "Draw at moderate pressure: improve clutter confidence before escalation.";
        }
        if (DOCTRINE_NETWORK.equals(doctrine)) {
            return String.format(
                    Locale.ROOT,
                    "Enemy doctrine shifts toward network trust attacks (adapt=%d, net_bias=%.2f).",
                    snapshot.enemyAdaptationLevel(),
                    snapshot.networkThreatBias());
        }
        if (DOCTRINE_DECEPTION.equals(doctrine)) {
            return String.format(
                    Locale.ROOT,
                    "Enemy doctrine shifts toward deception pressure (adapt=%d, dec_bias=%.2f).",
                    snapshot.enemyAdaptationLevel(),
                    snapshot.deceptionThreatBias());
        }
        if (DOCTRINE_MULTI_VECTOR.equals(doctrine)) {
            return String.format(
                    Locale.ROOT,
                    "Enemy doctrine escalates to multi-vector EMSO package (adapt=%d, threat=%.2f).",
                    snapshot.enemyAdaptationLevel(),
                    snapshot.threatLevel());
        }
        return String.format(
                Locale.ROOT,
                "Balanced pressure branch: maintain fusion/readiness tempo (adapt=%d).",
                snapshot.enemyAdaptationLevel());
    }

    private static String rationaleZh(String branch, String doctrine, CampaignStateStore.CampaignSnapshot snapshot) {
        if ("start".equals(branch)) {
            return "战役起步：先做标准拦截，建立态势纪律。";
        }
        if ("recovery_high".equals(branch)) {
            return "高威胁恢复分支：优先被动恢复与暴露控制。";
        }
        if ("recovery_low".equals(branch)) {
            return "可控威胁恢复分支：通过电子护航重建支持窗口。";
        }
        if ("draw_high".equals(branch)) {
            return "高压平局：先压测链路韧性，再考虑重新投入。";
        }
        if ("draw_low".equals(branch)) {
            return "中压平局：先提升杂波态势可信度，再升级对抗强度。";
        }
        if (DOCTRINE_NETWORK.equals(doctrine)) {
            return String.format(
                    Locale.ROOT,
                    "敌方条令转向网络信任攻击（适应=%d，网络偏置=%.2f）。",
                    snapshot.enemyAdaptationLevel(),
                    snapshot.networkThreatBias());
        }
        if (DOCTRINE_DECEPTION.equals(doctrine)) {
            return String.format(
                    Locale.ROOT,
                    "敌方条令转向诱骗压制（适应=%d，诱骗偏置=%.2f）。",
                    snapshot.enemyAdaptationLevel(),
                    snapshot.deceptionThreatBias());
        }
        if (DOCTRINE_MULTI_VECTOR.equals(doctrine)) {
            return String.format(
                    Locale.ROOT,
                    "敌方条令升级为多向电磁组合拳（适应=%d，威胁=%.2f）。",
                    snapshot.enemyAdaptationLevel(),
                    snapshot.threatLevel());
        }
        return String.format(
                Locale.ROOT,
                "均衡压力分支：保持融合与节奏控制（适应=%d）。",
                snapshot.enemyAdaptationLevel());
    }

    private static String branchFor(CampaignStateStore.CampaignSnapshot snapshot) {
        if (snapshot.missionsPlayed() <= 0) {
            return "start";
        }
        if ("DEFEAT".equals(snapshot.lastOutcome())) {
            return snapshot.threatLevel() >= 0.65 ? "recovery_high" : "recovery_low";
        }
        if ("DRAW".equals(snapshot.lastOutcome())) {
            return snapshot.threatLevel() >= 0.75 ? "draw_high" : "draw_low";
        }
        return "doctrine";
    }

    private static String pickScenario(List<String> candidates, String lastScenario, String fallback) {
        String fallbackScenario = validOrFallback(fallback, "clean_intercept");
        if (candidates == null || candidates.isEmpty()) {
            return fallbackScenario;
        }
        String last = lastScenario == null ? "" : lastScenario.trim().toLowerCase(Locale.ROOT);
        String firstValid = null;
        for (String candidate : candidates) {
            String normalized = validOrFallback(candidate, "");
            if (normalized.isBlank()) {
                continue;
            }
            if (firstValid == null) {
                firstValid = normalized;
            }
            if (!normalized.equals(last)) {
                return normalized;
            }
        }
        return firstValid == null ? fallbackScenario : firstValid;
    }

    private static String validOrFallback(String scenario, String fallback) {
        String value = scenario == null ? "" : scenario.trim().toLowerCase(Locale.ROOT);
        if (!value.isBlank() && SimulationRunner.hasScenario(value)) {
            return value;
        }
        String fb = fallback == null ? "" : fallback.trim().toLowerCase(Locale.ROOT);
        if (!fb.isBlank() && SimulationRunner.hasScenario(fb)) {
            return fb;
        }
        return "clean_intercept";
    }

    private static String selectDoctrine(
            String outcome, double threatLevel, int adaptationLevel, double networkBias, double deceptionBias) {
        if (threatLevel >= 0.82 || adaptationLevel >= 4) {
            return DOCTRINE_MULTI_VECTOR;
        }
        if ("DEFEAT".equals(outcome) && threatLevel < 0.45) {
            return DOCTRINE_BALANCED;
        }
        if (networkBias >= deceptionBias + 0.08 && networkBias >= 0.46) {
            return DOCTRINE_NETWORK;
        }
        if (deceptionBias >= networkBias + 0.08 && deceptionBias >= 0.46) {
            return DOCTRINE_DECEPTION;
        }
        return DOCTRINE_BALANCED;
    }

    private static String normalizeDoctrine(String rawDoctrine) {
        if (rawDoctrine == null || rawDoctrine.isBlank()) {
            return DOCTRINE_BALANCED;
        }
        String normalized = rawDoctrine.trim().toUpperCase(Locale.ROOT);
        if (DOCTRINE_NETWORK.equals(normalized)
                || DOCTRINE_DECEPTION.equals(normalized)
                || DOCTRINE_MULTI_VECTOR.equals(normalized)) {
            return normalized;
        }
        return DOCTRINE_BALANCED;
    }

    private static LibraryData loadLibrary() {
        LibraryData value = cache;
        if (value != null) {
            return value;
        }
        synchronized (ThreatLibrary.class) {
            if (cache == null) {
                cache = loadLibraryFromDiskOrDefault();
            }
            return cache;
        }
    }

    private static LibraryData loadLibraryFromDiskOrDefault() {
        Properties defaults = defaultProperties();
        Properties merged = new Properties();
        for (Map.Entry<Object, Object> entry : defaults.entrySet()) {
            merged.put(entry.getKey(), entry.getValue());
        }
        if (Files.isRegularFile(LIBRARY_PATH)) {
            try (var in = Files.newInputStream(LIBRARY_PATH)) {
                Properties loaded = new Properties();
                loaded.load(in);
                for (Map.Entry<Object, Object> entry : loaded.entrySet()) {
                    merged.put(entry.getKey(), entry.getValue());
                }
            } catch (IOException ignored) {
                // Keep defaults if optional file is unreadable.
            }
        }

        Map<String, Map<Integer, List<String>>> doctrineMap = new TreeMap<>();
        List<String> doctrines = List.of(
                DOCTRINE_BALANCED,
                DOCTRINE_NETWORK,
                DOCTRINE_DECEPTION,
                DOCTRINE_MULTI_VECTOR);
        for (String doctrine : doctrines) {
            Map<Integer, List<String>> byTier = new TreeMap<>();
            for (int tier = 0; tier <= MAX_TIER_SLOT; tier++) {
                String key = "doctrine." + doctrine + ".tier" + tier;
                byTier.put(tier, parseScenarioList(merged.getProperty(key)));
            }
            doctrineMap.put(doctrine, byTier);
        }

        return new LibraryData(
                validOrFallback(merged.getProperty("fallback.scenario"), "clean_intercept"),
                validOrFallback(merged.getProperty("start.scenario"), "clean_intercept"),
                validOrFallback(merged.getProperty("recovery.low.scenario"), "jammer_escort"),
                validOrFallback(merged.getProperty("recovery.high.scenario"), "passive_hunter"),
                validOrFallback(merged.getProperty("draw.low.scenario"), "clutter_challenge"),
                validOrFallback(merged.getProperty("draw.high.scenario"), "network_degradation"),
                doctrineMap);
    }

    private static Properties defaultProperties() {
        Properties properties = new Properties();
        properties.setProperty("fallback.scenario", "clean_intercept");
        properties.setProperty("start.scenario", "clean_intercept");
        properties.setProperty("recovery.low.scenario", "jammer_escort");
        properties.setProperty("recovery.high.scenario", "passive_hunter");
        properties.setProperty("draw.low.scenario", "clutter_challenge");
        properties.setProperty("draw.high.scenario", "network_degradation");

        properties.setProperty("doctrine.BALANCED_PRESSURE.tier0", "multi_source_fusion");
        properties.setProperty("doctrine.BALANCED_PRESSURE.tier1", "home_on_jam_tradeoff,network_intrusion");
        properties.setProperty("doctrine.BALANCED_PRESSURE.tier2", "network_intrusion,local_superiority_window");
        properties.setProperty("doctrine.BALANCED_PRESSURE.tier3", "local_superiority_window,lost_picture_recovery");
        properties.setProperty("doctrine.BALANCED_PRESSURE.tier4", "ew_multi_vector,lost_picture_recovery");

        properties.setProperty("doctrine.NETWORK_ATTACK.tier0", "network_degradation");
        properties.setProperty("doctrine.NETWORK_ATTACK.tier1", "network_intrusion,network_degradation");
        properties.setProperty("doctrine.NETWORK_ATTACK.tier2", "network_intrusion,lost_picture_recovery");
        properties.setProperty("doctrine.NETWORK_ATTACK.tier3", "lost_picture_recovery,ew_multi_vector");
        properties.setProperty("doctrine.NETWORK_ATTACK.tier4", "ew_multi_vector,local_superiority_window");

        properties.setProperty("doctrine.DECEPTION_HEAVY.tier0", "deception_confusion");
        properties.setProperty("doctrine.DECEPTION_HEAVY.tier1", "clutter_challenge,deception_confusion");
        properties.setProperty("doctrine.DECEPTION_HEAVY.tier2", "home_on_jam_tradeoff,deception_confusion");
        properties.setProperty("doctrine.DECEPTION_HEAVY.tier3", "lost_picture_recovery,ew_multi_vector");
        properties.setProperty("doctrine.DECEPTION_HEAVY.tier4", "ew_multi_vector,local_superiority_window");

        properties.setProperty("doctrine.MULTI_VECTOR.tier0", "ew_multi_vector");
        properties.setProperty("doctrine.MULTI_VECTOR.tier1", "ew_multi_vector,local_superiority_window");
        properties.setProperty("doctrine.MULTI_VECTOR.tier2", "ew_multi_vector,lost_picture_recovery");
        properties.setProperty("doctrine.MULTI_VECTOR.tier3", "local_superiority_window,lost_picture_recovery");
        properties.setProperty("doctrine.MULTI_VECTOR.tier4", "ew_multi_vector");
        return properties;
    }

    private static List<String> parseScenarioList(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String[] parts = raw.split(",");
        List<String> out = new ArrayList<>();
        for (String part : parts) {
            String normalized = part == null ? "" : part.trim().toLowerCase(Locale.ROOT);
            if (!normalized.isBlank()) {
                out.add(normalized);
            }
        }
        return out;
    }

    private static int clampTierSlot(int tier) {
        if (tier < 0) {
            return 0;
        }
        if (tier > MAX_TIER_SLOT) {
            return MAX_TIER_SLOT;
        }
        return tier;
    }

    private static int clampAdaptation(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > MAX_ADAPTATION_LEVEL) {
            return MAX_ADAPTATION_LEVEL;
        }
        return value;
    }

    private static double clamp01(double value) {
        if (value < 0.0) {
            return 0.0;
        }
        if (value > 1.0) {
            return 1.0;
        }
        return value;
    }

    private record LibraryData(
            String fallbackScenario,
            String startScenario,
            String recoveryLowScenario,
            String recoveryHighScenario,
            String drawLowScenario,
            String drawHighScenario,
            Map<String, Map<Integer, List<String>>> doctrineTierScenarios) {
        List<String> doctrineTierCandidates(String doctrineRaw, int tierRaw) {
            String doctrine = normalizeDoctrine(doctrineRaw);
            int tier = clampTierSlot(tierRaw);
            Map<Integer, List<String>> byTier = doctrineTierScenarios.get(doctrine);
            if (byTier == null || byTier.isEmpty()) {
                return List.of(fallbackScenario);
            }
            List<String> tierList = byTier.get(tier);
            if (tierList != null && !tierList.isEmpty()) {
                return tierList;
            }
            for (int i = tier; i >= 0; i--) {
                List<String> fallbackTier = byTier.get(i);
                if (fallbackTier != null && !fallbackTier.isEmpty()) {
                    return fallbackTier;
                }
            }
            return List.of(fallbackScenario);
        }
    }
}
