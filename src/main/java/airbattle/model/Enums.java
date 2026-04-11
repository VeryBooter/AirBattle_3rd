/*
 * EN: Central enum definitions for radar/EW/track/missile/event states across the model.
 * 中文：模型层核心枚举定义，统一雷达/EW/航迹/导弹/事件状态语义。
 */
package airbattle.model;

enum RadarMode {
    SEARCH,
    TRACK,
    TWS
}

enum EmconState {
    EMCON_OFF,
    EMCON_REDUCED,
    EMCON_SILENT
}

enum JamMode {
    NONE,
    SPOT,
    BARRAGE,
    SWEEP,
    ESCORT,
    STANDOFF,
    FOLLOWER
}

enum EwDoctrineProfile {
    BALANCED,
    AGGRESSIVE_SPECTRUM,
    STEALTH_EMCON,
    DECEPTIVE_NET_ATTACK,
    HARDENED_RECOVERY
}

enum EwRoePolicy {
    DEFENSIVE,
    BALANCED,
    OFFENSIVE
}

enum EccmMode {
    OFF,
    AGILE_FILTER,
    BURN_THROUGH,
    NETWORK_HARDEN
}

enum EwCoopRole {
    SUPPORT,
    ESM_SCOUT,
    JAMMER_ESCORT,
    DECEPTION_NODE,
    NET_ATTACK,
    SHOOTER
}

enum SourceType {
    RADAR,
    PASSIVE_RF,
    IRST,
    VISUAL,
    REMOTE
}

enum TrackState {
    NO_CONTACT,
    SUSPECT,
    TENTATIVE_TRACK,
    TRACK,
    FIRE_CONTROL_TRACK,
    BROKEN_TRACK
}

enum SeekerType {
    ACTIVE_RADAR,
    SEMI_ACTIVE_RADAR,
    PASSIVE_ARH,
    IR,
    COMMAND
}

enum MissilePhase {
    LAUNCH,
    MIDCOURSE,
    TERMINAL,
    ENDGAME
}

enum EventType {
    TRACK_BIRTH,
    TRACK_UPDATE,
    TRACK_DROP,
    EW_FALSE_TARGET_INJECTED,
    EW_TRACK_CONFUSION,
    EW_PROBING,
    EW_NETWORK_INTRUSION,
    EW_REMOTE_TRUST_ATTACK,
    EW_REMOTE_QUARANTINE,
    EW_REMOTE_RECOVERY,
    EW_PROFILE_SWITCH,
    EW_ECCM_SWITCH,
    EW_COOP_ROLE_ASSIGN,
    DATALINK_DELAY,
    DATALINK_DROPOUT,
    REMOTE_FUSION_UPDATE,
    MISSILE_LAUNCH,
    MISSILE_SUPPORT_LOST,
    MISSILE_ENDGAME,
    ENTITY_KILLED
}
