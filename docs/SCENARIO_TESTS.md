# Scenario Test Baseline

This document defines the first scenario set for validating uncertain sensing, EW effects, network degradation, and missile support chains.

Each scenario should be runnable in deterministic mode with fixed seeds.

Implemented deterministic scenario keys now include:

- `clean_intercept`
- `jammer_escort`
- `network_degradation`
- `multi_source_fusion`
- `deception_confusion`
- `network_intrusion`
- `ew_multi_vector`
- `clutter_challenge`
- `passive_hunter`
- `home_on_jam_tradeoff`
- `local_superiority_window`
- `lost_picture_recovery`

## 1. Clean Intercept

Setup:

- one interceptor vs one target
- minimal clutter, no jamming, stable network

Expected outcomes:

- radar track progresses to fire-control quality
- missile launch gate opens only after threshold is met
- support chain remains stable through terminal phase

Pass criteria:

- no omniscient detection shortcut
- track quality and covariance improve over time
- guidance success correlates with support quality

## 2. Clutter Challenge

Setup:

- low-altitude target against strong clutter region
- radar search mode only for first phase

Expected outcomes:

- detection becomes intermittent
- covariance remains wider for longer
- false confidence should be avoided

Pass criteria:

- track quality drops when updates are sparse
- staleness increases during missed updates
- fire-control gate does not open prematurely

## 3. Passive Hunter

Setup:

- attacker in reduced or silent EMCON
- passive RF and remote cueing available

Expected outcomes:

- bearing-only contacts appear before high-quality localization
- fusion improves contact quality only when multiple sources contribute

Pass criteria:

- passive detection provides tactical value with low exposure growth
- remote cue alone is insufficient for fire-control unless configured

## 4. Jammer Escort

Setup:

- two-ship attacker package: shooter plus escort jammer
- defender relies on active radar tracking

Expected outcomes:

- jammer increases defender covariance and track drop risk
- shooter gains a temporary support opportunity window

Pass criteria:

- jamming impacts information quality, not flat random hit chance
- jammer platform exposure increases significantly while transmitting

## 5. Deception Event

Setup:

- defender employs deception-capable EW
- attacker has weak source diversity

Expected outcomes:

- false target suspicion and track contamination events occur
- source trust and fusion logic reduce deception impact over time

Pass criteria:

- deception can create confusion without guaranteed hard lock failure
- provenance-aware fusion outperforms single-source tracking

## 6. Network Degradation

Setup:

- remote cueing required for best engagement solution
- add latency spikes and packet dropout

Expected outcomes:

- shared tracks become stale or delayed
- support quality decreases in midcourse

Pass criteria:

- fire-control quality degrades when network integrity falls
- missile support failures are logged with clear causes

## 7. Home-on-Jam Tradeoff

Setup:

- target uses strong continuous jamming
- attacker missile type supports home-on-jam behavior

Expected outcomes:

- jammer degrades baseline tracking but increases emitter vulnerability to eligible seekers

Pass criteria:

- tradeoff is visible and bounded
- no universal advantage from always-on jamming

## 8. Local Superiority Window

Setup:

- two local engagement zones with shifting support nodes
- one side briefly gains network and track-quality edge

Expected outcomes:

- `local_info_advantage` and `engagement_readiness` spike temporarily
- AI commit decisions align with short-lived advantage window

Pass criteria:

- advantage is local and time-bounded
- delayed commitment should miss optimal attack timing

## 9. Lost Picture Recovery

Setup:

- attacking side loses high-quality tracks during commit
- doctrine includes fallback and rejoin behavior

Expected outcomes:

- AI transitions to defensive break or rebuild-track states
- reckless continue-attack is avoided when picture collapses

Pass criteria:

- behavior follows uncertainty-aware logic instead of truth-state shortcuts
- recovery path can rebuild track quality over time

## 10. Multi-Source Fusion Validation

Setup:

- same target observed by radar, passive RF, and remote C2 node
- intermittent jamming and clutter pressure

Expected outcomes:

- fused track outperforms individual source tracks in continuity and covariance
- stale source influence decays correctly

Pass criteria:

- fusion preserves source provenance and per-source trust
- quality gain is present but not unrealistically perfect

## 11. Test Harness Requirements

- deterministic execution mode
- scenario seed control
- structured event output for post-run analysis
- per-tick snapshots for track quality, staleness, covariance, and exposure
- threshold-based assertions for gating and failure events

## 12. Minimum Regression Suite

Run these scenarios on every core simulation change:

1. Clean Intercept
2. Jammer Escort
3. Network Degradation
4. Multi-Source Fusion Validation
5. Deception Event
6. Network Intrusion / Trust Attack
7. EW Multi-Vector (deception + intrusion + remote spoof pressure)
8. EW Doctrine Switching (auto/manual profile behavior)
9. ECCM Network Harden vs Intrusion (trust preservation + spoof-pressure reduction)
10. ECCM Burn-Through vs Radar Jamming (effective contamination reduction)
11. EW Cooperative Role Baseline (auto role assignment + sync/event validation)
12. EW Cooperative Boost Hooks (jamming/intrusion support boost comparison)
13. EW Diagnostic Advisor Output (readable recommendation/report sanity check)
14. Scenario Catalog Integrity (metadata coverage + recommended-side consistency)
15. Content Scenario Smoke (clutter/passive/home-on-jam/local-window/recovery)
16. Asset Manifest + LOD Integrity (manifest load + depth-based near/mid/far asset switching)
17. Run Report Export Integrity (JSON/Markdown export + scenario catalog export)
18. User Data Migration + Run History Integrity (legacy log migration + append/tail behavior)
19. Campaign Savegraph Migration + Mission Record Integrity (legacy campaign migration + outcome persistence)
20. Campaign Next-Mission Planning Integrity (savegraph-based next scenario suggestion + render/history consistency)
21. Campaign Doctrine Adaptation Integrity (persistent doctrine/branch/bias fields remain bounded and consistent)
22. Campaign Roadmap/Path View Integrity (unlock map + mermaid + mission path replay output sanity)

This baseline catches major regressions in sensing, EW, and support-chain logic.
