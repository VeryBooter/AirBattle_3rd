/*
 * EN: Loads/validates all simulation parameters from properties into typed config records.
 * 中文：从配置文件加载并校验所有仿真参数，封装为强类型配置记录。
 */
package airbattle;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class Config {
    public final double tickHz;
    public final Radar radar;
    public final Track track;
    public final Ew ew;
    public final Network network;
    public final Missile missile;
    public final Flight flight;

    public Config(
            double tickHz,
            Radar radar,
            Track track,
            Ew ew,
            Network network,
            Missile missile,
            Flight flight) {
        this.tickHz = tickHz;
        this.radar = radar;
        this.track = track;
        this.ew = ew;
        this.network = network;
        this.missile = missile;
        this.flight = flight;
    }

    public double dt() {
        return 1.0 / tickHz;
    }

    public static Config load(Path path) throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            p.load(in);
        }

        double tickHz = d(p, "tick_hz");
        Radar radar = new Radar(
                d(p, "radar.max_range_m"),
                d(p, "radar.detect_threshold"),
                d(p, "radar.track_threshold"),
                d(p, "radar.fire_control_threshold"),
                d(p, "radar.mode_bonus_search"),
                d(p, "radar.mode_bonus_track"),
                d(p, "radar.mode_bonus_tws"));
        Track track = new Track(
                d(p, "track.staleness_growth_rate"),
                d(p, "track.quality_decay_rate"),
                d(p, "track.fusion_gain_scale"),
                d(p, "track.jamming_penalty_scale"),
                d(p, "track.deception_penalty_scale"));
        Ew ew = new Ew(
                d(p, "ew.radar_exposure_cost"),
                d(p, "ew.datalink_exposure_cost"),
                d(p, "ew.jamming_exposure_cost"),
                d(p, "ew.emcon_reduced_bonus"),
                d(p, "ew.emcon_silent_bonus"),
                d(p, "ew.passive_detect_threshold"),
                d(p, "ew.passive_range_m"),
                d(p, "ew.jamming_range_m"),
                d(p, "ew.deception_false_target_base_probability"),
                d(p, "ew.track_confusion_base_probability"),
                d(p, "ew.intrusion_range_m"),
                d(p, "ew.intrusion_trust_decay_rate"),
                d(p, "ew.probing_suspicion_gain_rate"),
                d(p, "ew.network_trust_recovery_rate"),
                d(p, "ew.intrusion_min_trust_floor"),
                d(p, "ew.remote_spoof_probability"));
        Network network = new Network(
                i(p, "network.base_latency_ms"),
                i(p, "network.latency_jitter_ms"),
                d(p, "network.congestion_scale"),
                d(p, "network.dropout_floor"));
        Missile missile = new Missile(
                d(p, "missile.support_quality_min_midcourse"),
                d(p, "missile.support_chain_penalty_scale"),
                d(p, "missile.terminal_time_s"),
                d(p, "missile.endgame_time_s"));
        Flight flight = new Flight(
                d(p, "flight.air_density_scale_height_m"),
                d(p, "flight.min_density_ratio"),
                d(p, "flight.thrust_altitude_exponent"),
                d(p, "flight.turn_authority_density_exponent"),
                d(p, "flight.parasitic_drag_quadratic_scale"),
                d(p, "flight.induced_drag_factor"),
                d(p, "flight.turn_response_rate_per_s"),
                d(p, "flight.throttle_response_rate_per_s"),
                d(p, "flight.climb_energy_cost_scale"),
                d(p, "flight.descent_energy_recovery_scale"),
                d(p, "flight.envelope_floor"),
                d(p, "flight.g_onset_limit_per_s"),
                d(p, "flight.roll_rate_limit_deg_per_s"),
                d(p, "flight.pitch_rate_limit_deg_per_s"),
                d(p, "flight.yaw_rate_limit_deg_per_s"),
                d(p, "flight.max_pitch_deg"),
                d(p, "flight.stall_onset_speed_scale"),
                d(p, "flight.stall_turn_authority_exponent"),
                d(p, "flight.stall_induced_drag_scale"),
                d(p, "flight.stall_sink_rate_mps"),
                d(p, "flight.speed_of_sound_mps"),
                d(p, "flight.transonic_mach_start"),
                d(p, "flight.transonic_mach_end"),
                d(p, "flight.transonic_drag_scale"),
                d(p, "flight.aoa_drag_scale"),
                d(p, "flight.sideslip_drag_scale"),
                d(p, "flight.inertia_xx_kgm2"),
                d(p, "flight.inertia_yy_kgm2"),
                d(p, "flight.inertia_zz_kgm2"),
                d(p, "flight.control_moment_roll_nm"),
                d(p, "flight.control_moment_pitch_nm"),
                d(p, "flight.control_moment_yaw_nm"),
                d(p, "flight.moment_damping_roll_nms"),
                d(p, "flight.moment_damping_pitch_nms"),
                d(p, "flight.moment_damping_yaw_nms"),
                d(p, "flight.alpha_stability_moment_nm_per_rad"),
                d(p, "flight.beta_stability_moment_nm_per_rad"),
                d(p, "flight.side_force_beta_scale"),
                d(p, "flight.side_force_rudder_scale"),
                d(p, "flight.high_mach_g_limit_start"),
                d(p, "flight.high_mach_g_limit_end"),
                d(p, "flight.high_mach_min_g_factor"));
        Config config = new Config(tickHz, radar, track, ew, network, missile, flight);
        validate(config);
        return config;
    }

    private static double d(Properties p, String key) {
        String raw = p.getProperty(key);
        if (raw == null) {
            throw new IllegalArgumentException("Missing config key: " + key);
        }
        return Double.parseDouble(raw);
    }

    private static int i(Properties p, String key) {
        String raw = p.getProperty(key);
        if (raw == null) {
            throw new IllegalArgumentException("Missing config key: " + key);
        }
        return Integer.parseInt(raw);
    }

    private static void validate(Config c) {
        requirePositive("tick_hz", c.tickHz);

        requirePositive("radar.max_range_m", c.radar.maxRangeM());
        requireUnitRange("radar.detect_threshold", c.radar.detectThreshold());
        requireUnitRange("radar.track_threshold", c.radar.trackThreshold());
        requireUnitRange("radar.fire_control_threshold", c.radar.fireControlThreshold());

        requireNonNegative("track.staleness_growth_rate", c.track.stalenessGrowthRate());
        requireNonNegative("track.quality_decay_rate", c.track.qualityDecayRate());
        requireUnitRange("track.fusion_gain_scale", c.track.fusionGainScale());
        requireUnitRange("track.jamming_penalty_scale", c.track.jammingPenaltyScale());
        requireUnitRange("track.deception_penalty_scale", c.track.deceptionPenaltyScale());

        requireUnitRange("ew.radar_exposure_cost", c.ew.radarExposureCost());
        requireUnitRange("ew.datalink_exposure_cost", c.ew.datalinkExposureCost());
        requireUnitRange("ew.jamming_exposure_cost", c.ew.jammingExposureCost());
        requireUnitRange("ew.emcon_reduced_bonus", c.ew.emconReducedBonus());
        requireUnitRange("ew.emcon_silent_bonus", c.ew.emconSilentBonus());
        requireUnitRange("ew.passive_detect_threshold", c.ew.passiveDetectThreshold());
        requirePositive("ew.passive_range_m", c.ew.passiveRangeM());
        requirePositive("ew.jamming_range_m", c.ew.jammingRangeM());
        requireUnitRange(
                "ew.deception_false_target_base_probability", c.ew.deceptionFalseTargetBaseProbability());
        requireUnitRange("ew.track_confusion_base_probability", c.ew.trackConfusionBaseProbability());
        requirePositive("ew.intrusion_range_m", c.ew.intrusionRangeM());
        requireUnitRange("ew.intrusion_trust_decay_rate", c.ew.intrusionTrustDecayRate());
        requireUnitRange("ew.probing_suspicion_gain_rate", c.ew.probingSuspicionGainRate());
        requireUnitRange("ew.network_trust_recovery_rate", c.ew.networkTrustRecoveryRate());
        requireUnitRange("ew.intrusion_min_trust_floor", c.ew.intrusionMinTrustFloor());
        requireUnitRange("ew.remote_spoof_probability", c.ew.remoteSpoofProbability());

        requireNonNegativeInt("network.base_latency_ms", c.network.baseLatencyMs());
        requireNonNegativeInt("network.latency_jitter_ms", c.network.latencyJitterMs());
        requireUnitRange("network.congestion_scale", c.network.congestionScale());
        requireUnitRange("network.dropout_floor", c.network.dropoutFloor());

        requireUnitRange("missile.support_quality_min_midcourse", c.missile.supportQualityMinMidcourse());
        requireUnitRange("missile.support_chain_penalty_scale", c.missile.supportChainPenaltyScale());
        requirePositive("missile.terminal_time_s", c.missile.terminalTimeS());
        requirePositive("missile.endgame_time_s", c.missile.endgameTimeS());
        if (c.missile.endgameTimeS() < c.missile.terminalTimeS()) {
            throw new IllegalArgumentException(
                    "missile.endgame_time_s must be >= missile.terminal_time_s");
        }

        requirePositive("flight.air_density_scale_height_m", c.flight.airDensityScaleHeightM());
        requireUnitRange("flight.min_density_ratio", c.flight.minDensityRatio());
        requireNonNegative("flight.thrust_altitude_exponent", c.flight.thrustAltitudeExponent());
        requireNonNegative("flight.turn_authority_density_exponent", c.flight.turnAuthorityDensityExponent());
        requireNonNegative("flight.parasitic_drag_quadratic_scale", c.flight.parasiticDragQuadraticScale());
        requireNonNegative("flight.induced_drag_factor", c.flight.inducedDragFactor());
        requirePositive("flight.turn_response_rate_per_s", c.flight.turnResponseRatePerS());
        requirePositive("flight.throttle_response_rate_per_s", c.flight.throttleResponseRatePerS());
        requireNonNegative("flight.climb_energy_cost_scale", c.flight.climbEnergyCostScale());
        requireNonNegative("flight.descent_energy_recovery_scale", c.flight.descentEnergyRecoveryScale());
        requireUnitRange("flight.envelope_floor", c.flight.envelopeFloor());
        requirePositive("flight.g_onset_limit_per_s", c.flight.gOnsetLimitPerS());
        requirePositive("flight.roll_rate_limit_deg_per_s", c.flight.rollRateLimitDegPerS());
        requirePositive("flight.pitch_rate_limit_deg_per_s", c.flight.pitchRateLimitDegPerS());
        requirePositive("flight.yaw_rate_limit_deg_per_s", c.flight.yawRateLimitDegPerS());
        requirePositive("flight.max_pitch_deg", c.flight.maxPitchDeg());
        requirePositive("flight.stall_onset_speed_scale", c.flight.stallOnsetSpeedScale());
        requireNonNegative(
                "flight.stall_turn_authority_exponent", c.flight.stallTurnAuthorityExponent());
        requireNonNegative("flight.stall_induced_drag_scale", c.flight.stallInducedDragScale());
        requireNonNegative("flight.stall_sink_rate_mps", c.flight.stallSinkRateMps());
        requirePositive("flight.speed_of_sound_mps", c.flight.speedOfSoundMps());
        requirePositive("flight.transonic_mach_start", c.flight.transonicMachStart());
        requirePositive("flight.transonic_mach_end", c.flight.transonicMachEnd());
        if (c.flight.transonicMachEnd() <= c.flight.transonicMachStart()) {
            throw new IllegalArgumentException(
                    "flight.transonic_mach_end must be > flight.transonic_mach_start");
        }
        requireNonNegative("flight.transonic_drag_scale", c.flight.transonicDragScale());
        requireNonNegative("flight.aoa_drag_scale", c.flight.aoaDragScale());
        requireNonNegative("flight.sideslip_drag_scale", c.flight.sideslipDragScale());
        requirePositive("flight.inertia_xx_kgm2", c.flight.inertiaXxKgm2());
        requirePositive("flight.inertia_yy_kgm2", c.flight.inertiaYyKgm2());
        requirePositive("flight.inertia_zz_kgm2", c.flight.inertiaZzKgm2());
        requireNonNegative("flight.control_moment_roll_nm", c.flight.controlMomentRollNm());
        requireNonNegative("flight.control_moment_pitch_nm", c.flight.controlMomentPitchNm());
        requireNonNegative("flight.control_moment_yaw_nm", c.flight.controlMomentYawNm());
        requireNonNegative("flight.moment_damping_roll_nms", c.flight.momentDampingRollNms());
        requireNonNegative("flight.moment_damping_pitch_nms", c.flight.momentDampingPitchNms());
        requireNonNegative("flight.moment_damping_yaw_nms", c.flight.momentDampingYawNms());
        requireNonNegative(
                "flight.alpha_stability_moment_nm_per_rad", c.flight.alphaStabilityMomentNmPerRad());
        requireNonNegative(
                "flight.beta_stability_moment_nm_per_rad", c.flight.betaStabilityMomentNmPerRad());
        requireNonNegative("flight.side_force_beta_scale", c.flight.sideForceBetaScale());
        requireNonNegative("flight.side_force_rudder_scale", c.flight.sideForceRudderScale());
        requirePositive("flight.high_mach_g_limit_start", c.flight.highMachGLimitStart());
        requirePositive("flight.high_mach_g_limit_end", c.flight.highMachGLimitEnd());
        if (c.flight.highMachGLimitEnd() <= c.flight.highMachGLimitStart()) {
            throw new IllegalArgumentException(
                    "flight.high_mach_g_limit_end must be > flight.high_mach_g_limit_start");
        }
        requireUnitRange("flight.high_mach_min_g_factor", c.flight.highMachMinGFactor());
    }

    private static void requirePositive(String key, double value) {
        if (value <= 0.0) {
            throw new IllegalArgumentException("Config " + key + " must be > 0, got " + value);
        }
    }

    private static void requireNonNegative(String key, double value) {
        if (value < 0.0) {
            throw new IllegalArgumentException("Config " + key + " must be >= 0, got " + value);
        }
    }

    private static void requireUnitRange(String key, double value) {
        if (value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException("Config " + key + " must be in [0,1], got " + value);
        }
    }

    private static void requireNonNegativeInt(String key, int value) {
        if (value < 0) {
            throw new IllegalArgumentException("Config " + key + " must be >= 0, got " + value);
        }
    }

    public record Radar(
            double maxRangeM,
            double detectThreshold,
            double trackThreshold,
            double fireControlThreshold,
            double modeBonusSearch,
            double modeBonusTrack,
            double modeBonusTws) {}

    public record Track(
            double stalenessGrowthRate,
            double qualityDecayRate,
            double fusionGainScale,
            double jammingPenaltyScale,
            double deceptionPenaltyScale) {}

    public record Ew(
            double radarExposureCost,
            double datalinkExposureCost,
            double jammingExposureCost,
            double emconReducedBonus,
            double emconSilentBonus,
            double passiveDetectThreshold,
            double passiveRangeM,
            double jammingRangeM,
            double deceptionFalseTargetBaseProbability,
            double trackConfusionBaseProbability,
            double intrusionRangeM,
            double intrusionTrustDecayRate,
            double probingSuspicionGainRate,
            double networkTrustRecoveryRate,
            double intrusionMinTrustFloor,
            double remoteSpoofProbability) {}

    public record Network(
            int baseLatencyMs,
            int latencyJitterMs,
            double congestionScale,
            double dropoutFloor) {}

    public record Missile(
            double supportQualityMinMidcourse,
            double supportChainPenaltyScale,
            double terminalTimeS,
            double endgameTimeS) {}

    public record Flight(
            double airDensityScaleHeightM,
            double minDensityRatio,
            double thrustAltitudeExponent,
            double turnAuthorityDensityExponent,
            double parasiticDragQuadraticScale,
            double inducedDragFactor,
            double turnResponseRatePerS,
            double throttleResponseRatePerS,
            double climbEnergyCostScale,
            double descentEnergyRecoveryScale,
            double envelopeFloor,
            double gOnsetLimitPerS,
            double rollRateLimitDegPerS,
            double pitchRateLimitDegPerS,
            double yawRateLimitDegPerS,
            double maxPitchDeg,
            double stallOnsetSpeedScale,
            double stallTurnAuthorityExponent,
            double stallInducedDragScale,
            double stallSinkRateMps,
            double speedOfSoundMps,
            double transonicMachStart,
            double transonicMachEnd,
            double transonicDragScale,
            double aoaDragScale,
            double sideslipDragScale,
            double inertiaXxKgm2,
            double inertiaYyKgm2,
            double inertiaZzKgm2,
            double controlMomentRollNm,
            double controlMomentPitchNm,
            double controlMomentYawNm,
            double momentDampingRollNms,
            double momentDampingPitchNms,
            double momentDampingYawNms,
            double alphaStabilityMomentNmPerRad,
            double betaStabilityMomentNmPerRad,
            double sideForceBetaScale,
            double sideForceRudderScale,
            double highMachGLimitStart,
            double highMachGLimitEnd,
            double highMachMinGFactor) {}
}
