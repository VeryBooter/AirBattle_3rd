/*
 * EN: Top-level software 3D render surface extracted from Battle3DViewer for modularization.
 * 中文：从 Battle3DViewer 抽离出的软件 3D 渲染面板，便于模块化演进。
 */
package airbattle.viewer;

import static airbattle.Math3D.clamp;

import airbattle.AssetManager;
import airbattle.model.SimulationRunner;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JPanel;

final class RenderPanel extends JPanel {
    private final String playerSide;
    private final AssetManager assetManager;
    private SimulationRunner.FrameSnapshot snapshot;
    private String selectedEntityId;
    private boolean paused;
    private double simSpeed;
    private double missionDurationS;
    private ViewerFrame.Outcome outcome = ViewerFrame.Outcome.ONGOING;
    private ViewerFrame.CameraMode cameraMode = ViewerFrame.CameraMode.ORBIT;
    private ViewerFrame.SideFilter sideFilter = ViewerFrame.SideFilter.ALL;
    private boolean focusSelected;
    private boolean showTerrain = true;
    private boolean showGrid = true;
    private boolean showTracks = true;
    private boolean showTrackDebug = true;
    private boolean showMissiles = true;
    private boolean showEvents = true;
    private boolean showTrails = true;
    private boolean showMfd = true;
    private boolean showHmd = true;
    private boolean showRings = true;
    private boolean showLegend = true;
    private boolean showHelp = true;
    private boolean showTelemetry = false;
    private final Map<String, List<Vec3>> entityTrails = new HashMap<>();
    private final Map<String, List<Vec3>> missileTrails = new HashMap<>();
    private final Map<String, PickCandidate> pickCandidates = new HashMap<>();
    private double yawRad = Math.toRadians(35.0);
    private double pitchRad = Math.toRadians(22.0);
    private double cameraDistanceM = 140_000.0;
    private final Font uiFont;
    private final Font smallUiFont;

    RenderPanel(String playerSide) {
        this.playerSide = playerSide;
        this.assetManager = AssetManager.loadDefaultOrFallback();
        this.uiFont = pickUiFont(14f);
        this.smallUiFont = uiFont.deriveFont(13f);
        setPreferredSize(new java.awt.Dimension(1440, 900));
        setFont(uiFont);
        setBackground(new Color(8, 12, 20));
    }

    void setSnapshot(
            SimulationRunner.FrameSnapshot snapshot,
            String selectedEntityId,
            boolean paused,
            double simSpeed,
            double missionDurationS,
            ViewerFrame.Outcome outcome,
            ViewerFrame.CameraMode cameraMode,
            ViewerFrame.SideFilter sideFilter,
            boolean focusSelected,
            boolean showTerrain,
            boolean showGrid,
            boolean showTracks,
            boolean showTrackDebug,
            boolean showMissiles,
            boolean showEvents,
            boolean showTrails,
            boolean showMfd,
            boolean showHmd,
            boolean showRings,
            boolean showLegend,
            boolean showHelp,
            boolean showTelemetry) {
        this.snapshot = snapshot;
        this.selectedEntityId = selectedEntityId;
        this.paused = paused;
        this.simSpeed = simSpeed;
        this.missionDurationS = missionDurationS;
        this.outcome = outcome;
        this.cameraMode = cameraMode;
        this.sideFilter = sideFilter;
        this.focusSelected = focusSelected;
        this.showTerrain = showTerrain;
        this.showGrid = showGrid;
        this.showTracks = showTracks;
        this.showTrackDebug = showTrackDebug;
        this.showMissiles = showMissiles;
        this.showEvents = showEvents;
        this.showTrails = showTrails;
        this.showMfd = showMfd;
        this.showHmd = showHmd;
        this.showRings = showRings;
        this.showLegend = showLegend;
        this.showHelp = showHelp;
        this.showTelemetry = showTelemetry;
        updateTrails(snapshot);
    }

    String pickControllableEntityAt(int sx, int sy, String playerSide) {
        String best = null;
        double bestDist2 = Double.POSITIVE_INFINITY;
        for (Map.Entry<String, PickCandidate> entry : pickCandidates.entrySet()) {
            PickCandidate c = entry.getValue();
            if (!c.alive || !playerSide.equals(c.sideId)) {
                continue;
            }
            double dx = c.sx - sx;
            double dy = c.sy - sy;
            double d2 = dx * dx + dy * dy;
            if (d2 < bestDist2) {
                bestDist2 = d2;
                best = entry.getKey();
            }
        }
        return bestDist2 <= 32.0 * 32.0 ? best : null;
    }

    void adjustYaw(double delta) {
        yawRad += delta;
    }

    void adjustPitch(double delta) {
        pitchRad = clamp(pitchRad + delta, Math.toRadians(-5.0), Math.toRadians(70.0));
    }

    void adjustDistance(double delta) {
        cameraDistanceM = Math.max(30_000.0, cameraDistanceM + delta);
    }

    void resetCamera() {
        yawRad = Math.toRadians(35.0);
        pitchRad = Math.toRadians(22.0);
        cameraDistanceM = 140_000.0;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(uiFont);

        GradientPaint bg = new GradientPaint(
                0, 0, new Color(12, 20, 30),
                0, getHeight(), new Color(5, 8, 14));
        g2.setPaint(bg);
        g2.fillRect(0, 0, getWidth(), getHeight());

        if (snapshot == null) {
            g2.dispose();
            return;
        }

        Vec3 focus = focusPoint(snapshot.entities(), selectedEntityId, playerSide, focusSelected);
        SimulationRunner.EntitySnapshot selected = selectedEntity(snapshot.entities(), selectedEntityId);
        Camera camera;
        if (cameraMode == ViewerFrame.CameraMode.TOPDOWN) {
            camera = Camera.topDown(focus, yawRad, cameraDistanceM, getWidth(), getHeight());
        } else if (cameraMode == ViewerFrame.CameraMode.CHASE) {
            camera = Camera.chase(selected, focus, cameraDistanceM, getWidth(), getHeight());
        } else {
            camera = Camera.aroundFocus(focus, yawRad, pitchRad, cameraDistanceM, getWidth(), getHeight());
        }

        if (showTerrain) {
            drawTerrainContours(g2, camera, focus);
        }
        if (showGrid) {
            drawGroundGrid(g2, camera, focus);
        }
        if (showTrails) {
            drawTrails(g2, camera, snapshot.entities(), playerSide, sideFilter);
        }
        if (showTracks) {
            drawTracks(g2, camera, snapshot.tracks(), playerSide, sideFilter, showTrackDebug);
        }
        if (showMissiles) {
            drawMissiles(g2, camera, snapshot.missiles(), snapshot.entities(), playerSide, sideFilter);
        }
        if (showRings) {
            drawThreatRings(g2, camera, selected);
        }
        drawEntities(g2, camera, snapshot.entities(), selectedEntityId, playerSide, sideFilter);
        if (showHmd) {
            drawHmdOverlay(g2, camera, selected, snapshot.entities());
        }
        drawHud(g2);
        if (showEvents) {
            drawEvents(g2, snapshot.recentEvents());
        }
        if (showMfd) {
            drawMfdPanels(g2, selected, snapshot.tracks(), snapshot.missiles(), snapshot.entities(), showTelemetry);
        }
        if (showLegend) {
            drawLegend(g2);
        }
        drawOutcomeBanner(g2);

        g2.dispose();
    }

    private void updateTrails(SimulationRunner.FrameSnapshot s) {
        Set<String> keepEntity = new HashSet<>();
        for (SimulationRunner.EntitySnapshot entity : s.entities()) {
            if (!entity.alive()) {
                continue;
            }
            keepEntity.add(entity.entityId());
            appendTrail(entityTrails, entity.entityId(), new Vec3(entity.x(), entity.y(), entity.z()), 52);
        }
        entityTrails.keySet().removeIf(id -> !keepEntity.contains(id));

        Set<String> keepMissile = new HashSet<>();
        for (SimulationRunner.MissileSnapshot missile : s.missiles()) {
            if (!missile.active() && missile.result().isEmpty()) {
                continue;
            }
            keepMissile.add(missile.missileId());
            appendTrail(missileTrails, missile.missileId(), new Vec3(missile.x(), missile.y(), missile.z()), 36);
        }
        missileTrails.keySet().removeIf(id -> !keepMissile.contains(id));
    }

    private static void appendTrail(Map<String, List<Vec3>> trailMap, String id, Vec3 p, int maxPoints) {
        List<Vec3> trail = trailMap.computeIfAbsent(id, ignored -> new ArrayList<>());
        if (!trail.isEmpty()) {
            Vec3 last = trail.get(trail.size() - 1);
            double dx = last.x - p.x;
            double dy = last.y - p.y;
            double dz = last.z - p.z;
            if (dx * dx + dy * dy + dz * dz < 9.0) {
                return;
            }
        }
        trail.add(p);
        if (trail.size() > maxPoints) {
            trail.remove(0);
        }
    }

    private void drawTrails(
            Graphics2D g2,
            Camera camera,
            List<SimulationRunner.EntitySnapshot> entities,
            String playerSide,
            ViewerFrame.SideFilter sideFilter) {
        Map<String, SimulationRunner.EntitySnapshot> entityById = new HashMap<>();
        for (SimulationRunner.EntitySnapshot entity : entities) {
            entityById.put(entity.entityId(), entity);
        }
        for (Map.Entry<String, List<Vec3>> e : entityTrails.entrySet()) {
            SimulationRunner.EntitySnapshot entity = entityById.get(e.getKey());
            if (entity == null || !isVisibleSide(entity.sideId(), playerSide, sideFilter)) {
                continue;
            }
            Color color = entity.sideId().equals(playerSide) ? new Color(80, 230, 120) : new Color(240, 90, 90);
            drawTrailPath(g2, camera, e.getValue(), color, 190);
        }

        Map<String, SimulationRunner.MissileSnapshot> missileById = new HashMap<>();
        for (SimulationRunner.MissileSnapshot missile : snapshot.missiles()) {
            missileById.put(missile.missileId(), missile);
        }
        for (Map.Entry<String, List<Vec3>> e : missileTrails.entrySet()) {
            SimulationRunner.MissileSnapshot missile = missileById.get(e.getKey());
            if (missile == null || !isVisibleSide(missile.sideId(), playerSide, sideFilter)) {
                continue;
            }
            drawTrailPath(g2, camera, e.getValue(), missileColor(missile.phase(), missile.result()), 160);
        }
    }

    private static void drawTrailPath(
            Graphics2D g2, Camera camera, List<Vec3> trail, Color baseColor, int maxAlpha) {
        if (trail.size() < 2) {
            return;
        }
        for (int i = 1; i < trail.size(); i++) {
            Projected pa = camera.project(trail.get(i - 1));
            Projected pb = camera.project(trail.get(i));
            if (pa == null || pb == null) {
                continue;
            }
            double t = (double) i / (double) (trail.size() - 1);
            int alpha = (int) Math.round(maxAlpha * (0.15 + 0.85 * t));
            alpha = (int) clamp(alpha, 20.0, 255.0);
            g2.setColor(new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(), alpha));
            g2.drawLine((int) pa.sx, (int) pa.sy, (int) pb.sx, (int) pb.sy);
        }
    }

    private void drawThreatRings(Graphics2D g2, Camera camera, SimulationRunner.EntitySnapshot selected) {
        if (selected == null) {
            return;
        }
        Vec3 center = new Vec3(selected.x(), selected.y(), Math.max(0.0, selected.z()));
        double[] rings = {30_000.0, 60_000.0, 120_000.0};
        for (int i = 0; i < rings.length; i++) {
            double r = rings[i];
            int alpha = 140 - i * 28;
            g2.setColor(new Color(255, 190, 80, alpha));
            drawCircleProjected(g2, camera, center, r, 56);
            Vec3 labelPos = new Vec3(center.x + 0.78 * r, center.y + 0.26 * r, center.z);
            Projected pl = camera.project(labelPos);
            if (pl != null) {
                g2.drawString((int) Math.round(r / 1000.0) + "km", (int) pl.sx + 2, (int) pl.sy - 2);
            }
        }
    }

    private static void drawCircleProjected(Graphics2D g2, Camera camera, Vec3 center, double radiusM, int segments) {
        Projected prev = null;
        for (int i = 0; i <= segments; i++) {
            double a = 2.0 * Math.PI * i / segments;
            Vec3 p = new Vec3(
                    center.x + radiusM * Math.cos(a),
                    center.y + radiusM * Math.sin(a),
                    center.z);
            Projected pr = camera.project(p);
            if (prev != null && pr != null) {
                g2.drawLine((int) prev.sx, (int) prev.sy, (int) pr.sx, (int) pr.sy);
            }
            prev = pr;
        }
    }

    private void drawHmdOverlay(
            Graphics2D g2,
            Camera camera,
            SimulationRunner.EntitySnapshot selected,
            List<SimulationRunner.EntitySnapshot> entities) {
        int cx = getWidth() / 2;
        int cy = getHeight() / 2;
        g2.setColor(new Color(120, 250, 170, 170));
        g2.drawLine(cx - 14, cy, cx + 14, cy);
        g2.drawLine(cx, cy - 14, cx, cy + 14);
        g2.drawOval(cx - 26, cy - 26, 52, 52);

        if (selected == null) {
            return;
        }
        ThreatInfo threat = nearestHostile(selected, entities);
        if (threat == null) {
            return;
        }
        SimulationRunner.EntitySnapshot hostile = threat.hostile();
        double dx = hostile.x() - selected.x();
        double dy = hostile.y() - selected.y();
        double dz = hostile.z() - selected.z();
        double bearing = Math.toDegrees(Math.atan2(dy, dx));
        double elev = Math.toDegrees(Math.atan2(dz, Math.hypot(dx, dy)));
        Projected pt = camera.project(new Vec3(hostile.x(), hostile.y(), hostile.z()));
        if (pt != null) {
            int x = (int) pt.sx;
            int y = (int) pt.sy;
            g2.drawRect(x - 12, y - 12, 24, 24);
            g2.drawLine(cx, cy, x, y);
        }

        String threatText = String.format(
                "HMD威胁 %s  %.1fkm  方位%+.0f°  俯仰%+.0f°",
                hostile.entityId(),
                threat.rangeM() / 1000.0,
                bearing,
                elev);
        int chipW = 410;
        int chipH = 30;
        int chipX = (getWidth() - chipW) / 2;
        int chipY = getHeight() - chipH - 52;
        drawPanel(g2, chipX, chipY, chipW, chipH, "");
        g2.setFont(smallUiFont);
        g2.setColor(new Color(245, 188, 150));
        g2.drawString(abbreviate(threatText, 34), chipX + 12, chipY + 20);
        g2.setFont(uiFont);
    }

    private void drawMfdPanels(
            Graphics2D g2,
            SimulationRunner.EntitySnapshot selected,
            List<SimulationRunner.TrackSnapshot> tracks,
            List<SimulationRunner.MissileSnapshot> missiles,
            List<SimulationRunner.EntitySnapshot> entities,
            boolean showTelemetry) {
        int margin = 14;
        int leftW = 390;
        int leftH = showTelemetry ? 252 : 214;
        int leftX = margin;
        int leftY = getHeight() - leftH - margin;
        drawPanel(g2, leftX, leftY, leftW, leftH, "MFD-L 本机状态");

        int ly = leftY + 34;
        if (selected == null) {
            g2.setColor(new Color(220, 230, 245));
            g2.drawString("未选中单位", leftX + 12, ly);
        } else {
            double speed = Math.sqrt(
                    selected.vx() * selected.vx()
                            + selected.vy() * selected.vy()
                            + selected.vz() * selected.vz());
            g2.setColor(new Color(220, 230, 245));
            g2.drawString(
                    String.format(
                            "%s  高度 %.0fm  速度 %.1fm/s",
                            selected.entityId(), selected.z(), speed),
                    leftX + 12,
                    ly);
            ly += 20;
            drawBar(g2, leftX + 12, ly, 170, 10, selected.throttle(), new Color(95, 205, 255), "油门指令");
            drawBar(g2, leftX + 204, ly, 170, 10, selected.throttleActual(), new Color(130, 235, 255), "油门实际");
            ly += 24;
            drawBar(g2, leftX + 12, ly, 170, 10, clamp(Math.abs(selected.turnRateDegPerS()) / 60.0), new Color(190, 160, 255), "转向指令");
            drawBar(g2, leftX + 204, ly, 170, 10, clamp(Math.abs(selected.actualTurnRateDegPerS()) / 60.0), new Color(140, 230, 170), "转向实际");
            ly += 24;
            drawBar(g2, leftX + 12, ly, 170, 10, clamp(selected.turnEnvelope()), new Color(255, 220, 120), "能量包线");
            drawBar(g2, leftX + 204, ly, 170, 10, clamp(selected.exposure()), new Color(255, 120, 120), "暴露度");
            ly += 24;
            g2.setColor(new Color(210, 220, 235));
            g2.drawString(
                    String.format(
                            "雷达=%s  干扰=%s  飞控=%s  导弹=%d",
                            selected.radarOn() ? "开/" + selected.radarMode() : "关",
                            selected.jammerOn() ? "开" : "关",
                            onOff(selected.flightModelEnabled()),
                            selected.missiles()),
                    leftX + 12,
                    ly);
            ly += 18;
            g2.drawString(
                    String.format(
                            "网络信任=%.2f  探测疑度=%.2f  入侵=%s",
                            selected.networkTrust(),
                            selected.networkProbeSuspicion(),
                            selected.networkIntrusionStage()),
                    leftX + 12,
                    ly);
            ly += 18;
            g2.drawString(
                    String.format(
                            "EW条令=%s  角色=%s  同步=%.2f",
                            selected.ewProfileCurrent(),
                            selected.ewCoopRole(),
                            selected.ewCoopSyncScore()),
                    leftX + 12,
                    ly);
            ly += 18;

            if (showTelemetry) {
                g2.setFont(smallUiFont);
                g2.drawString(
                        String.format(
                                "姿态 航向%+.0f 俯仰%+.0f 横滚%+.0f 倾角%+.1f",
                                selected.yawDeg(),
                                selected.pitchDeg(),
                                selected.rollDeg(),
                                selected.bankAngleDeg()),
                        leftX + 12,
                        ly);
                ly += 16;
                g2.drawString(
                        String.format(
                                "气动 M=%.2f G系数=%.2f 失速=%.2f nz=%.2fg",
                                selected.mach(),
                                selected.machGAuthority(),
                                selected.stallFactor(),
                                selected.normalLoadG()),
                        leftX + 12,
                        ly);
                ly += 16;
                g2.drawString(
                        String.format(
                                "控制 AoA=%+.1f 侧滑=%+.1f 副翼=%.2f 升降=%.2f 方向=%.2f",
                                selected.angleOfAttackDeg(),
                                selected.sideslipDeg(),
                                selected.aileronCommand(),
                                selected.elevatorCommand(),
                                selected.rudderCommand()),
                        leftX + 12,
                        ly);
                ly += 16;
                g2.drawString(
                        String.format(
                                "性能 SEP=%.2f ρ=%.2f 爬升=%.1fm/s",
                                selected.specificExcessAccelMps2(),
                                selected.airDensityRatio(),
                                selected.climbRateMps()),
                        leftX + 12,
                        ly);
                g2.setFont(uiFont);
            }
        }

        int rightW = 420;
        int rightH = showTelemetry ? 330 : 300;
        int rightX = getWidth() - rightW - margin;
        int rightY = getHeight() - rightH - margin;
        drawPanel(g2, rightX, rightY, rightW, rightH, "MFD-R 航迹 / 武器");

        List<SimulationRunner.TrackSnapshot> ownTracks = new ArrayList<>();
        for (SimulationRunner.TrackSnapshot t : tracks) {
            if (t.ownerSideId().equals(playerSide)) {
                ownTracks.add(t);
            }
        }
        ownTracks.sort((a, b) -> {
            int cmp = Double.compare(b.fireControlQuality(), a.fireControlQuality());
            if (cmp != 0) {
                return cmp;
            }
            return Double.compare(a.staleness(), b.staleness());
        });
        int ty = rightY + 34;
        g2.setColor(new Color(205, 222, 245));
        g2.drawString("重点航迹：", rightX + 12, ty);
        ty += 16;
        int trackRows = Math.min(showTelemetry ? 4 : 3, ownTracks.size());
        for (int i = 0; i < trackRows; i++) {
            SimulationRunner.TrackSnapshot t = ownTracks.get(i);
            g2.drawString(
                    String.format(
                            "%s 质=%.2f 火控=%.2f 陈旧=%.2f",
                            t.targetEntityId(),
                            t.trackQuality(),
                            t.fireControlQuality(),
                            t.staleness()),
                    rightX + 12,
                    ty);
            ty += 14;
            g2.setColor(new Color(175, 198, 230));
            g2.drawString(
                    String.format(
                            "σ=%.0fm 来源=%s",
                            t.positionSigmaM(),
                            abbreviate(t.sourceSummary(), 20)),
                    rightX + 12,
                    ty);
            ty += 14;
            g2.setColor(new Color(205, 222, 245));
        }
        if (ownTracks.isEmpty()) {
            g2.setColor(new Color(170, 185, 210));
            g2.drawString("暂无有效航迹", rightX + 12, ty);
            ty += 14;
        }

        ty += 10;
        g2.setColor(new Color(205, 222, 245));
        g2.drawString("导弹：", rightX + 12, ty);
        ty += 16;
        List<SimulationRunner.MissileSnapshot> orderedMissiles = new ArrayList<>(missiles);
        orderedMissiles.sort((a, b) -> {
            int activeCmp = Boolean.compare(b.active(), a.active());
            if (activeCmp != 0) {
                return activeCmp;
            }
            return Double.compare(b.supportQuality(), a.supportQuality());
        });
        int missileRows = Math.min(showTelemetry ? 5 : 4, orderedMissiles.size());
        for (int i = 0; i < missileRows; i++) {
            SimulationRunner.MissileSnapshot m = orderedMissiles.get(i);
            SimulationRunner.EntitySnapshot target = selectedEntity(entities, m.targetEntityId());
            String targetSide = target == null ? "?" : target.sideId();
            g2.setColor(new Color(210, 220, 235));
            g2.drawString(
                    String.format(
                            "%s -> %s(%s) %s",
                            abbreviate(m.shooterEntityId(), 10),
                            abbreviate(m.targetEntityId(), 10),
                            targetSide,
                            missilePhaseLabel(m.phase())),
                    rightX + 12,
                    ty);
            ty += 14;
            g2.setColor(new Color(175, 198, 230));
            g2.drawString(
                    String.format(
                            "支持=%.2f 锁定=%.2f %s",
                            m.supportQuality(),
                            m.lockConfidence(),
                            m.active() ? "飞行中" : (m.result().isEmpty() ? "待命" : m.result())),
                    rightX + 12,
                    ty);
            ty += 14;
        }
        if (orderedMissiles.isEmpty()) {
            g2.setColor(new Color(170, 185, 210));
            g2.drawString("暂无导弹对象", rightX + 12, ty);
        }
    }

    private void drawGroundGrid(Graphics2D g2, Camera camera, Vec3 focus) {
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(new Color(46, 62, 84));
        double step = 25_000.0;
        int lines = 8;
        for (int i = -lines; i <= lines; i++) {
            Vec3 a = new Vec3(focus.x + i * step, focus.y - lines * step, 0.0);
            Vec3 b = new Vec3(focus.x + i * step, focus.y + lines * step, 0.0);
            drawLineProjected(g2, camera, a, b);

            Vec3 c = new Vec3(focus.x - lines * step, focus.y + i * step, 0.0);
            Vec3 d = new Vec3(focus.x + lines * step, focus.y + i * step, 0.0);
            drawLineProjected(g2, camera, c, d);
        }
    }

    private void drawTracks(
            Graphics2D g2,
            Camera camera,
            List<SimulationRunner.TrackSnapshot> tracks,
            String playerSide,
            ViewerFrame.SideFilter sideFilter,
            boolean showTrackDebug) {
        for (SimulationRunner.TrackSnapshot track : tracks) {
            if (!isVisibleSide(track.ownerSideId(), playerSide, sideFilter)) {
                continue;
            }
            Projected p = camera.project(new Vec3(track.x(), track.y(), track.z()));
            if (p == null) {
                continue;
            }
            float alpha = (float) clamp(0.18 + 0.7 * track.trackQuality(), 0.12, 0.88);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g2.setColor(track.fireControlQuality() >= 0.7 ? new Color(0, 220, 255) : new Color(0, 140, 210));
            int r = track.fireControlQuality() >= 0.7 ? 5 : 3;
            g2.fillOval((int) p.sx - r, (int) p.sy - r, r * 2, r * 2);
            int halo = Math.max(4, (int) Math.round(8.0 + 16.0 * track.staleness()));
            g2.setColor(new Color(120, 180, 230, 120));
            g2.drawOval((int) p.sx - halo, (int) p.sy - halo, halo * 2, halo * 2);

            if (showTrackDebug) {
                int sigmaPx = projectedRadiusPx(
                        camera,
                        new Vec3(track.x(), track.y(), track.z()),
                        clamp(track.positionSigmaM(), 80.0, 25_000.0));
                if (sigmaPx >= 4) {
                    int sigmaAlpha = (int) Math.round(35.0 + 75.0 * (1.0 - clamp(track.trackQuality())));
                    g2.setColor(new Color(175, 205, 250, sigmaAlpha));
                    g2.drawOval((int) p.sx - sigmaPx, (int) p.sy - sigmaPx, sigmaPx * 2, sigmaPx * 2);
                }

                if (track.trackQuality() >= 0.5 || track.fireControlQuality() >= 0.35) {
                    g2.setColor(new Color(188, 212, 242, 185));
                    String badge = track.sourceSummary();
                    if (track.jammingContamination() >= 0.35) {
                        badge += " JAM";
                    }
                    g2.drawString(badge, (int) p.sx + 7, (int) p.sy + 11);
                }
            }
        }
        g2.setComposite(AlphaComposite.SrcOver);
    }

    private void drawMissiles(
            Graphics2D g2,
            Camera camera,
            List<SimulationRunner.MissileSnapshot> missiles,
            List<SimulationRunner.EntitySnapshot> entities,
            String playerSide,
            ViewerFrame.SideFilter sideFilter) {
        Map<String, SimulationRunner.EntitySnapshot> entityById = new HashMap<>();
        for (SimulationRunner.EntitySnapshot entity : entities) {
            entityById.put(entity.entityId(), entity);
        }
        for (SimulationRunner.MissileSnapshot missile : missiles) {
            if (!isVisibleSide(missile.sideId(), playerSide, sideFilter)) {
                continue;
            }
            if (!missile.active() && missile.result().isEmpty()) {
                continue;
            }
            Projected pm = camera.project(new Vec3(missile.x(), missile.y(), missile.z()));
            if (pm == null) {
                continue;
            }
            Color color = missileColor(missile.phase(), missile.result());
            SimulationRunner.EntitySnapshot target = entityById.get(missile.targetEntityId());
            double headingRad = target == null
                    ? 0.0
                    : Math.atan2(target.y() - missile.y(), target.x() - missile.x());
            double pitchRad = 0.0;
            if (target != null) {
                double dz = target.z() - missile.z();
                double horizontal = Math.hypot(target.x() - missile.x(), target.y() - missile.y());
                pitchRad = Math.atan2(dz, Math.max(1.0, horizontal));
            }
            AssetManager.AssetSpec missileAsset = assetManager.resolveMissileAsset(pm.depth());
            boolean missileGlyphDrawn = drawGlyph(
                    g2,
                    camera,
                    missileAsset,
                    new Vec3(missile.x(), missile.y(), missile.z()),
                    headingRad,
                    pitchRad,
                    0.0,
                    color,
                    0.72,
                    0.88);
            if (!missileGlyphDrawn) {
                g2.setColor(color);
                int s = missile.active() ? 5 : 4;
                int[] xs = {(int) pm.sx, (int) pm.sx + s, (int) pm.sx, (int) pm.sx - s};
                int[] ys = {(int) pm.sy - s, (int) pm.sy, (int) pm.sy + s, (int) pm.sy};
                g2.fillPolygon(xs, ys, 4);
            }

            if (target != null && target.alive()) {
                Projected pt = camera.project(new Vec3(target.x(), target.y(), target.z()));
                if (pt != null) {
                    int alpha = (int) Math.round(70.0 + 130.0 * clamp(missile.supportQuality()));
                    g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
                    g2.drawLine((int) pm.sx, (int) pm.sy, (int) pt.sx, (int) pt.sy);
                }
            }
        }
    }

    private void drawEntities(
            Graphics2D g2,
            Camera camera,
            List<SimulationRunner.EntitySnapshot> entities,
            String selectedEntityId,
            String playerSide,
            ViewerFrame.SideFilter sideFilter) {
        List<EntityDraw> draws = new ArrayList<>();
        pickCandidates.clear();
        for (SimulationRunner.EntitySnapshot e : entities) {
            if (!isVisibleSide(e.sideId(), playerSide, sideFilter)) {
                continue;
            }
            Projected p = camera.project(new Vec3(e.x(), e.y(), e.z()));
            if (p == null) {
                continue;
            }
            draws.add(new EntityDraw(e, p));
            pickCandidates.put(e.entityId(), new PickCandidate(p.sx, p.sy, e.sideId(), e.alive()));
        }
        draws.sort(Comparator.comparingDouble(d -> -d.projected.depth));

        for (EntityDraw draw : draws) {
            SimulationRunner.EntitySnapshot e = draw.entity;
            Projected p = draw.projected;
            Color color;
            if (!e.alive()) {
                color = new Color(120, 120, 120);
            } else if (e.sideId().equals(playerSide)) {
                color = new Color(80, 230, 120);
            } else {
                color = new Color(240, 90, 90);
            }
            int radius = e.entityId().equals(selectedEntityId) ? 8 : 6;
            AssetManager.AssetSpec glyph = resolveEntityGlyph(e, p.depth());
            double yawRad = resolveHeadingRad(e);
            double pitchRad = Math.toRadians(e.pitchDeg());
            double rollRad = Math.toRadians(e.rollDeg());
            boolean glyphDrawn = drawGlyph(
                    g2,
                    camera,
                    glyph,
                    new Vec3(e.x(), e.y(), e.z()),
                    yawRad,
                    pitchRad,
                    rollRad,
                    color,
                    0.50,
                    0.90);
            if (!glyphDrawn) {
                g2.setColor(color);
                g2.fillOval((int) p.sx - radius, (int) p.sy - radius, radius * 2, radius * 2);
            }
            if (e.entityId().equals(selectedEntityId)) {
                g2.setColor(new Color(250, 245, 120));
                g2.drawOval((int) p.sx - (radius + 4), (int) p.sy - (radius + 4), (radius + 4) * 2, (radius + 4) * 2);
            }

            Vec3 vTip = new Vec3(e.x() + e.vx() * 8.0, e.y() + e.vy() * 8.0, e.z() + e.vz() * 8.0);
            Projected pv = camera.project(vTip);
            if (pv != null) {
                g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 170));
                g2.drawLine((int) p.sx, (int) p.sy, (int) pv.sx, (int) pv.sy);
            }
            g2.setColor(new Color(220, 230, 240));
            g2.drawString(e.entityId(), (int) p.sx + 8, (int) p.sy - 8);
        }
    }

    private AssetManager.AssetSpec resolveEntityGlyph(SimulationRunner.EntitySnapshot entity, double depthM) {
        String category = entity.category();
        if (entity.jammerOn()) {
            category = "jammer";
        }
        return assetManager.resolveEntityAsset(category, depthM);
    }

    private static double resolveHeadingRad(SimulationRunner.EntitySnapshot entity) {
        double speed = Math.hypot(entity.vx(), entity.vy());
        if (speed >= 1e-3) {
            return Math.atan2(entity.vy(), entity.vx());
        }
        return Math.toRadians(entity.yawDeg());
    }

    private static boolean drawGlyphPolygon(
            Graphics2D g2,
            Camera camera,
            AssetManager.AssetSpec spec,
            Vec3 center,
            double headingRad,
            Color sideTint,
            double sizeScale,
            double alphaScale) {
        List<AssetManager.Point2> points = spec.points();
        if (points == null || points.size() < 3) {
            return false;
        }
        int[] xs = new int[points.size()];
        int[] ys = new int[points.size()];
        double cos = Math.cos(headingRad);
        double sin = Math.sin(headingRad);
        double scale = Math.max(30.0, spec.sizeM() * Math.max(0.05, sizeScale));
        for (int i = 0; i < points.size(); i++) {
            AssetManager.Point2 local = points.get(i);
            double lx = local.x() * scale;
            double ly = local.y() * scale;
            double wx = center.x + lx * cos - ly * sin;
            double wy = center.y + lx * sin + ly * cos;
            Projected projected = camera.project(new Vec3(wx, wy, center.z));
            if (projected == null) {
                return false;
            }
            xs[i] = (int) projected.sx;
            ys[i] = (int) projected.sy;
        }
        Color specColor = new Color(spec.red(), spec.green(), spec.blue());
        Color mixed = mix(specColor, sideTint, 0.56);
        int fillAlpha = (int) Math.round(255.0 * clamp(alphaScale, 0.10, 1.0));
        g2.setColor(new Color(mixed.getRed(), mixed.getGreen(), mixed.getBlue(), fillAlpha));
        g2.fillPolygon(xs, ys, points.size());
        Color outline = mix(mixed, Color.BLACK, 0.40);
        g2.setColor(new Color(outline.getRed(), outline.getGreen(), outline.getBlue(), fillAlpha));
        g2.drawPolygon(xs, ys, points.size());
        return true;
    }

    private static boolean drawGlyph(
            Graphics2D g2,
            Camera camera,
            AssetManager.AssetSpec spec,
            Vec3 center,
            double yawRad,
            double pitchRad,
            double rollRad,
            Color sideTint,
            double sizeScale,
            double alphaScale) {
        if (spec.meshData() != null) {
            boolean drawnMesh = drawGlyphMesh(
                    g2, camera, spec, center, yawRad, pitchRad, rollRad, sideTint, sizeScale, alphaScale);
            if (drawnMesh) {
                return true;
            }
        }
        return drawGlyphPolygon(g2, camera, spec, center, yawRad, sideTint, sizeScale, alphaScale);
    }

    private static boolean drawGlyphMesh(
            Graphics2D g2,
            Camera camera,
            AssetManager.AssetSpec spec,
            Vec3 center,
            double yawRad,
            double pitchRad,
            double rollRad,
            Color sideTint,
            double sizeScale,
            double alphaScale) {
        AssetManager.MeshData mesh = spec.meshData();
        if (mesh == null || mesh.vertices().size() < 3 || mesh.faces().isEmpty()) {
            return false;
        }
        List<AssetManager.Point3> vertices = mesh.vertices();
        Vec3[] world = new Vec3[vertices.size()];
        Projected[] projected = new Projected[vertices.size()];
        int projectedCount = 0;
        double scale = Math.max(30.0, spec.sizeM() * Math.max(0.05, sizeScale));
        for (int i = 0; i < vertices.size(); i++) {
            AssetManager.Point3 local = vertices.get(i);
            Vec3 localScaled = new Vec3(local.x() * scale, local.y() * scale, local.z() * scale);
            Vec3 rotated = rotateLocal(localScaled, yawRad, pitchRad, rollRad);
            Vec3 worldPos = new Vec3(center.x + rotated.x, center.y + rotated.y, center.z + rotated.z);
            world[i] = worldPos;
            projected[i] = camera.project(worldPos);
            if (projected[i] != null) {
                projectedCount += 1;
            }
        }
        if (projectedCount < 3) {
            return false;
        }

        List<MeshFaceDraw> draws = new ArrayList<>();
        Vec3 lightDir = normalize(new Vec3(-0.32, -0.24, 0.92));
        Vec3 viewDir = normalize(camera.forward);
        Color specColor = new Color(spec.red(), spec.green(), spec.blue());
        Color mixed = mix(specColor, sideTint, 0.56);
        for (AssetManager.MeshFace face : mesh.faces()) {
            List<Integer> idx = face.indices();
            if (idx.size() < 3) {
                continue;
            }
            int[] xs = new int[idx.size()];
            int[] ys = new int[idx.size()];
            double depth = 0.0;
            boolean valid = true;
            for (int i = 0; i < idx.size(); i++) {
                int vertexIndex = idx.get(i);
                if (vertexIndex < 0 || vertexIndex >= projected.length) {
                    valid = false;
                    break;
                }
                Projected p = projected[vertexIndex];
                if (p == null) {
                    valid = false;
                    break;
                }
                xs[i] = (int) p.sx;
                ys[i] = (int) p.sy;
                depth += p.depth;
            }
            if (!valid) {
                continue;
            }
            Vec3 a = world[idx.get(0)];
            Vec3 b = world[idx.get(1)];
            Vec3 c = world[idx.get(2)];
            Vec3 normal = normalize(cross(sub(b, a), sub(c, a)));
            if (length(normal) < 1e-6) {
                continue;
            }
            double lambert = Math.max(0.0, dot(normal, lightDir));
            double viewTerm = Math.abs(dot(normal, viewDir));
            double roughness = spec.materialRoughness();
            double metallic = spec.materialMetallic();
            double brightness = clamp(
                    0.24 + 0.56 * lambert + 0.12 * viewTerm + 0.08 * (1.0 - roughness) + 0.05 * metallic,
                    0.14,
                    1.0);
            int alpha = (int) Math.round(255.0 * clamp(alphaScale, 0.10, 1.0));
            Color fill = shade(mixed, brightness, alpha);
            Color stroke = shade(mixed, brightness * 0.72, alpha);
            draws.add(new MeshFaceDraw(xs, ys, idx.size(), depth / idx.size(), fill, stroke));
        }
        if (draws.isEmpty()) {
            return false;
        }
        draws.sort((a, b) -> Double.compare(b.depth, a.depth));
        for (MeshFaceDraw draw : draws) {
            g2.setColor(draw.fill);
            g2.fillPolygon(draw.xs, draw.ys, draw.n);
            g2.setColor(draw.stroke);
            g2.drawPolygon(draw.xs, draw.ys, draw.n);
        }
        return true;
    }

    private static Vec3 rotateLocal(Vec3 local, double yawRad, double pitchRad, double rollRad) {
        double cy = Math.cos(yawRad);
        double sy = Math.sin(yawRad);
        double cp = Math.cos(pitchRad);
        double sp = Math.sin(pitchRad);
        double cr = Math.cos(rollRad);
        double sr = Math.sin(rollRad);

        double x1 = local.x * cy - local.y * sy;
        double y1 = local.x * sy + local.y * cy;
        double z1 = local.z;

        double x2 = x1 * cp + z1 * sp;
        double y2 = y1;
        double z2 = -x1 * sp + z1 * cp;

        double x3 = x2;
        double y3 = y2 * cr - z2 * sr;
        double z3 = y2 * sr + z2 * cr;
        return new Vec3(x3, y3, z3);
    }

    private static Vec3 sub(Vec3 a, Vec3 b) {
        return new Vec3(a.x - b.x, a.y - b.y, a.z - b.z);
    }

    private static Vec3 cross(Vec3 a, Vec3 b) {
        return new Vec3(
                a.y * b.z - a.z * b.y,
                a.z * b.x - a.x * b.z,
                a.x * b.y - a.y * b.x);
    }

    private static double dot(Vec3 a, Vec3 b) {
        return a.x * b.x + a.y * b.y + a.z * b.z;
    }

    private static double length(Vec3 v) {
        return Math.sqrt(dot(v, v));
    }

    private static Vec3 normalize(Vec3 v) {
        double len = length(v);
        if (len < 1e-8) {
            return new Vec3(0.0, 0.0, 0.0);
        }
        return new Vec3(v.x / len, v.y / len, v.z / len);
    }

    private static Color shade(Color c, double brightness, int alpha) {
        double b = clamp(brightness, 0.0, 1.0);
        int r = (int) Math.round(clamp(c.getRed() * b, 0.0, 255.0));
        int g = (int) Math.round(clamp(c.getGreen() * b, 0.0, 255.0));
        int bl = (int) Math.round(clamp(c.getBlue() * b, 0.0, 255.0));
        int a = (int) Math.round(clamp(alpha, 0.0, 255.0));
        return new Color(r, g, bl, a);
    }

    private static Color mix(Color a, Color b, double weightB) {
        double wb = clamp(weightB, 0.0, 1.0);
        double wa = 1.0 - wb;
        int r = (int) Math.round(a.getRed() * wa + b.getRed() * wb);
        int g = (int) Math.round(a.getGreen() * wa + b.getGreen() * wb);
        int bl = (int) Math.round(a.getBlue() * wa + b.getBlue() * wb);
        return new Color((int) clamp(r, 0.0, 255.0), (int) clamp(g, 0.0, 255.0), (int) clamp(bl, 0.0, 255.0));
    }

    private void drawHud(Graphics2D g2) {
        int x = 14;
        int y = 14;
        int panelW = 420;
        List<String> lines = new ArrayList<>();

        SimulationRunner.EntitySnapshot selected = selectedEntity(snapshot.entities(), selectedEntityId);
        lines.add(String.format(
                "时间 %.1fs / %.1fs  %s  倍速 %.1fx",
                snapshot.timeS(),
                missionDurationS,
                paused ? "暂停" : "运行",
                simSpeed));
        lines.add(String.format(
                "任务分 %.3f  (胜利 %.2f / 失败 %.2f)",
                snapshot.missionScore(),
                snapshot.victoryThreshold(),
                snapshot.defeatThreshold()));
        lines.add(String.format(
                "存活: 友军 %d  敌军 %d",
                snapshot.friendlyAlive(),
                snapshot.enemyAlive()));
        if (selected != null) {
            double speed = Math.sqrt(
                    selected.vx() * selected.vx()
                            + selected.vy() * selected.vy()
                            + selected.vz() * selected.vz());
            lines.add(String.format(
                    "选中 %s  高度 %.0fm  速度 %.0fm/s",
                    selected.entityId(),
                    selected.z(),
                    speed));
            lines.add(String.format(
                    "雷达 %s  干扰 %s  飞控 %s  导弹 %d",
                    selected.radarOn() ? selected.radarMode() : "关",
                    onOff(selected.jammerOn()),
                    onOff(selected.flightModelEnabled()),
                    selected.missiles()));
        } else {
            lines.add("未选中单位：左键点选或 TAB 切换。");
        }

        int panelH = 36 + lines.size() * 16;
        drawPanel(g2, x, y, panelW, panelH, "战术概览");
        g2.setColor(new Color(220, 230, 245));
        int ly = y + 34;
        for (String line : lines) {
            g2.drawString(abbreviate(line, 42), x + 12, ly);
            ly += 16;
        }

        drawQuickHintStrip(g2);
        if (showTelemetry) {
            drawTelemetryPanel(g2, getWidth() - 420 - 14, 220, selected);
        } else if (showHelp) {
            drawHelpPanel(g2, x, y + panelH + 8, panelW);
        }
    }

    private void drawTelemetryPanel(Graphics2D g2, int x, int y, SimulationRunner.EntitySnapshot selected) {
        List<String> lines = new ArrayList<>();
        lines.add(String.format(
                "时间 %.1f/%.1fs | %s | 倍速 %.1fx",
                snapshot.timeS(),
                missionDurationS,
                paused ? "暂停中" : "运行中",
                simSpeed));
        lines.add(String.format(
                "任务分 %.3f | 胜利阈值 %.2f | 失败阈值 %.2f",
                snapshot.missionScore(),
                snapshot.victoryThreshold(),
                snapshot.defeatThreshold()));
        lines.add(String.format("存活 友军 %d / 敌军 %d", snapshot.friendlyAlive(), snapshot.enemyAlive()));
        lines.add(String.format(
                "相机 %s | 过滤 %s | 焦点 %s | 视距 %.0fkm",
                cameraModeLabel(cameraMode),
                sideFilterLabel(sideFilter),
                focusSelected ? "选中单位" : "友军中心",
                cameraDistanceM / 1000.0));
        long activeMissiles = snapshot.missiles().stream().filter(SimulationRunner.MissileSnapshot::active).count();
        long hitMissiles = snapshot.missiles().stream().filter(m -> "hit".equals(m.result())).count();
        long missMissiles = snapshot.missiles().stream().filter(m -> "miss".equals(m.result())).count();
        lines.add(String.format(
                "导弹 活跃=%d 命中=%d 脱靶=%d 总计=%d",
                activeMissiles,
                hitMissiles,
                missMissiles,
                snapshot.missiles().size()));
        lines.add(String.format(
                "图层 航迹=%s 导弹=%s 威胁圈=%s MFD=%s HMD=%s 事件=%s",
                onOff(showTracks),
                onOff(showMissiles),
                onOff(showRings),
                onOff(showMfd),
                onOff(showHmd),
                onOff(showEvents)));
        lines.add(String.format("目标: %s", objectiveSummary(snapshot.objectives(), 3)));
        if (selected != null) {
            lines.add(String.format(
                    "气动 M=%.2f G系数=%.2f 失速=%.2f 暴露=%.2f 网络=%.2f",
                    selected.mach(),
                    selected.machGAuthority(),
                    selected.stallFactor(),
                    selected.exposure(),
                    selected.networkTrust()));
        }

        int w = 420;
        int h = 34 + lines.size() * 16;
        drawPanel(g2, x, y, w, h, "详细遥测 (F2)");
        g2.setColor(new Color(205, 222, 245));
        g2.setFont(smallUiFont);
        int ly = y + 34;
        for (String line : lines) {
            g2.drawString(abbreviate(line, 56), x + 12, ly);
            ly += 16;
        }
        g2.setFont(uiFont);
    }

    private void drawHelpPanel(Graphics2D g2, int x, int y, int w) {
        int h = 108;
        drawPanel(g2, x, y, w, h, "操作帮助（F1 隐藏）");
        g2.setFont(smallUiFont);
        g2.setColor(new Color(208, 224, 246));
        int ty = y + 34;
        g2.drawString("鼠标: 左键选单位 | 右键拖拽视角 | 滚轮缩放", x + 12, ty);
        ty += 16;
        g2.drawString("基础: SPACE 暂停 | [ ] 调速 | TAB 切单位 | Q 退出", x + 12, ty);
        ty += 16;
        g2.drawString("飞行: W/S 油门 | A/D 转向 | Shift+W/S 爬升 | C/B 归零", x + 12, ty);
        ty += 16;
        g2.drawString("航电: R 雷达 | E 干扰 | F 飞控 | 1/2/3/4 机动预设", x + 12, ty);
        ty += 16;
        g2.drawString("面板: F2 遥测 | F3 事件 | F4 图例 | Z MFD | H HMD", x + 12, ty);
        g2.setFont(uiFont);
    }

    private void drawQuickHintStrip(Graphics2D g2) {
        String hint = "TAB 切单位 | W/S 油门 A/D 转向 | R 雷达 E 干扰 | F1 帮助 F2 遥测 F3 事件";
        int w = Math.min(860, getWidth() - 28);
        int h = 28;
        int x = (getWidth() - w) / 2;
        int y = getHeight() - h - 12;
        drawPanel(g2, x, y, w, h, "");
        g2.setFont(smallUiFont);
        g2.setColor(new Color(208, 224, 246));
        g2.drawString(abbreviate(hint, 64), x + 12, y + 19);
        g2.setFont(uiFont);
    }

    private static String objectiveSummary(List<SimulationRunner.ObjectiveSnapshot> objectives, int maxItems) {
        if (objectives.isEmpty()) {
            return "暂无";
        }
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(maxItems, objectives.size());
        for (int i = 0; i < limit; i++) {
            SimulationRunner.ObjectiveSnapshot objective = objectives.get(i);
            if (i > 0) {
                sb.append(" | ");
            }
            sb.append(objective.met() ? "√" : "·");
            sb.append(abbreviate(objective.key(), 10));
            sb.append(" ");
            sb.append(String.format("%.2f/%.2f", objective.value(), objective.target()));
        }
        if (objectives.size() > limit) {
            sb.append(" ...");
        }
        return sb.toString();
    }

    private void drawEvents(Graphics2D g2, List<String> events) {
        if (events.isEmpty()) {
            return;
        }
        int lines = Math.min(6, events.size());
        int w = 420;
        int h = 34 + lines * 16;
        int x = getWidth() - w - 14;
        int y = showTelemetry ? 440 : 220;
        drawPanel(g2, x, y, w, h, "事件日志");
        g2.setFont(smallUiFont);
        g2.setColor(new Color(170, 190, 220));
        int ty = y + 34;
        int start = Math.max(0, events.size() - lines);
        for (int i = start; i < events.size(); i++) {
            g2.drawString(abbreviate(events.get(i), 44), x + 12, ty);
            ty += 16;
        }
        g2.setFont(uiFont);
    }

    private void drawLegend(Graphics2D g2) {
        int w = 350;
        int h = 196;
        int x = getWidth() - w - 14;
        int y = 14;
        g2.setColor(new Color(12, 18, 28, 205));
        g2.fillRoundRect(x, y, w, h, 14, 14);
        g2.setColor(new Color(130, 160, 200, 220));
        g2.setStroke(new BasicStroke(1.6f));
        g2.drawRoundRect(x, y, w, h, 14, 14);

        int tx = x + 12;
        int ty = y + 18;
        g2.setColor(new Color(220, 232, 246));
        g2.drawString("图例", tx, ty);
        ty += 16;

        drawLegendSwatch(g2, tx, ty, new Color(80, 230, 120), "友方单位");
        ty += 15;
        drawLegendSwatch(g2, tx, ty, new Color(240, 90, 90), "敌方单位");
        ty += 15;
        drawLegendSwatch(g2, tx, ty, new Color(0, 220, 255), "高火控航迹");
        ty += 15;
        drawLegendSwatch(g2, tx, ty, new Color(120, 180, 230), "航迹时效光环");
        ty += 15;
        drawLegendSwatch(g2, tx, ty, new Color(175, 205, 250), "航迹不确定度σ圈");
        ty += 15;
        drawLegendSwatch(g2, tx, ty, new Color(188, 212, 242), "航迹来源徽标");
        ty += 15;
        drawLegendSwatch(g2, tx, ty, new Color(245, 220, 110), "导弹发射");
        ty += 15;
        drawLegendSwatch(g2, tx, ty, new Color(90, 220, 245), "导弹中段");
        ty += 15;
        drawLegendSwatch(g2, tx, ty, new Color(250, 150, 95), "导弹末制导");
        ty += 15;
        drawLegendSwatch(g2, tx, ty, new Color(245, 110, 110), "导弹末段");
    }

    private void drawOutcomeBanner(Graphics2D g2) {
        if (outcome == ViewerFrame.Outcome.ONGOING) {
            return;
        }
        String text;
        Color color;
        if (outcome == ViewerFrame.Outcome.VICTORY) {
            text = "任务结果：胜利";
            color = new Color(100, 230, 140, 220);
        } else if (outcome == ViewerFrame.Outcome.DEFEAT) {
            text = "任务结果：失败";
            color = new Color(240, 110, 110, 220);
        } else {
            text = "任务结果：平局";
            color = new Color(220, 210, 140, 220);
        }
        int w = 460;
        int h = 54;
        int x = (getWidth() - w) / 2;
        int y = 20;
        g2.setColor(new Color(15, 18, 25, 195));
        g2.fillRoundRect(x, y, w, h, 18, 18);
        g2.setColor(color);
        g2.setStroke(new BasicStroke(2f));
        g2.drawRoundRect(x, y, w, h, 18, 18);
        g2.drawString(text, x + 16, y + 30);
        g2.drawString("按 Q 退出，或继续观察态势。", x + 16, y + 47);
    }

    private void drawTerrainContours(Graphics2D g2, Camera camera, Vec3 focus) {
        double span = 180_000.0;
        double step = 30_000.0;
        int segments = 14;
        g2.setStroke(new BasicStroke(1f));
        for (int i = -6; i <= 6; i++) {
            double x = focus.x + i * step;
            for (int s = -segments; s < segments; s++) {
                double y0 = focus.y + span * s / segments;
                double y1 = focus.y + span * (s + 1) / segments;
                Vec3 a = terrainPoint(x, y0);
                Vec3 b = terrainPoint(x, y1);
                drawTerrainSegment(g2, camera, a, b);
            }
        }
        for (int i = -6; i <= 6; i++) {
            double y = focus.y + i * step;
            for (int s = -segments; s < segments; s++) {
                double x0 = focus.x + span * s / segments;
                double x1 = focus.x + span * (s + 1) / segments;
                Vec3 a = terrainPoint(x0, y);
                Vec3 b = terrainPoint(x1, y);
                drawTerrainSegment(g2, camera, a, b);
            }
        }
    }

    private void drawLineProjected(Graphics2D g2, Camera camera, Vec3 a, Vec3 b) {
        Projected pa = camera.project(a);
        Projected pb = camera.project(b);
        if (pa == null || pb == null) {
            return;
        }
        g2.drawLine((int) pa.sx, (int) pa.sy, (int) pb.sx, (int) pb.sy);
    }

    private static int projectedRadiusPx(Camera camera, Vec3 center, double radiusM) {
        if (radiusM <= 1.0) {
            return 0;
        }
        Projected pc = camera.project(center);
        if (pc == null) {
            return 0;
        }
        Projected px = camera.project(new Vec3(center.x + radiusM, center.y, center.z));
        if (px != null) {
            int rx = (int) Math.round(Math.abs(px.sx - pc.sx));
            if (rx > 0) {
                return rx;
            }
        }
        Projected py = camera.project(new Vec3(center.x, center.y + radiusM, center.z));
        if (py != null) {
            return (int) Math.round(Math.abs(py.sy - pc.sy));
        }
        return 0;
    }

    private static void drawTerrainSegment(Graphics2D g2, Camera camera, Vec3 a, Vec3 b) {
        Projected pa = camera.project(a);
        Projected pb = camera.project(b);
        if (pa == null || pb == null) {
            return;
        }
        double avgH = (a.z + b.z) * 0.5;
        int tone = (int) clamp(55.0 + avgH * 0.03, 50.0, 135.0);
        g2.setColor(new Color(tone - 10, tone, tone - 20, 85));
        g2.drawLine((int) pa.sx, (int) pa.sy, (int) pb.sx, (int) pb.sy);
    }

    private static void drawLegendSwatch(Graphics2D g2, int x, int y, Color color, String label) {
        g2.setColor(color);
        g2.fillRect(x, y - 8, 10, 10);
        g2.setColor(new Color(220, 232, 246));
        g2.drawString(label, x + 16, y);
    }

    private static void drawPanel(Graphics2D g2, int x, int y, int w, int h, String title) {
        g2.setColor(new Color(10, 16, 25, 212));
        g2.fillRoundRect(x, y, w, h, 14, 14);
        g2.setColor(new Color(118, 152, 198, 220));
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(x, y, w, h, 14, 14);
        g2.setColor(new Color(220, 232, 246));
        g2.drawString(title, x + 12, y + 18);
    }

    private static void drawBar(
            Graphics2D g2, int x, int y, int w, int h, double value, Color fill, String label) {
        double v = clamp(value);
        g2.setColor(new Color(36, 49, 67));
        g2.fillRect(x, y, w, h);
        g2.setColor(new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 220));
        g2.fillRect(x, y, (int) Math.round(w * v), h);
        g2.setColor(new Color(205, 218, 238));
        g2.drawRect(x, y, w, h);
        g2.drawString(label + " " + String.format("%.2f", v), x, y - 2);
    }

    private ThreatInfo nearestHostile(
            SimulationRunner.EntitySnapshot selected, List<SimulationRunner.EntitySnapshot> entities) {
        SimulationRunner.EntitySnapshot nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (SimulationRunner.EntitySnapshot entity : entities) {
            if (!entity.alive() || entity.sideId().equals(selected.sideId())) {
                continue;
            }
            double dx = entity.x() - selected.x();
            double dy = entity.y() - selected.y();
            double dz = entity.z() - selected.z();
            double r = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (r < best) {
                best = r;
                nearest = entity;
            }
        }
        return nearest == null ? null : new ThreatInfo(nearest, best);
    }

    private static SimulationRunner.EntitySnapshot selectedEntity(
            List<SimulationRunner.EntitySnapshot> entities, String selectedEntityId) {
        if (selectedEntityId == null) {
            return null;
        }
        for (SimulationRunner.EntitySnapshot entity : entities) {
            if (entity.entityId().equals(selectedEntityId)) {
                return entity;
            }
        }
        return null;
    }

    private static Vec3 focusPoint(
            List<SimulationRunner.EntitySnapshot> entities,
            String selectedEntityId,
            String playerSide,
            boolean focusSelected) {
        if (focusSelected && selectedEntityId != null) {
            for (SimulationRunner.EntitySnapshot e : entities) {
                if (e.entityId().equals(selectedEntityId)) {
                    return new Vec3(e.x(), e.y(), e.z());
                }
            }
        }
        double sx = 0.0;
        double sy = 0.0;
        double sz = 0.0;
        int n = 0;
        for (SimulationRunner.EntitySnapshot e : entities) {
            if (!e.alive() || !e.sideId().equals(playerSide)) {
                continue;
            }
            sx += e.x();
            sy += e.y();
            sz += e.z();
            n += 1;
        }
        if (n == 0) {
            return new Vec3(0.0, 0.0, 0.0);
        }
        return new Vec3(sx / n, sy / n, sz / n);
    }

    private static boolean isVisibleSide(
            String sideId, String playerSide, ViewerFrame.SideFilter sideFilter) {
        if (sideFilter == ViewerFrame.SideFilter.ALL) {
            return true;
        }
        if (sideFilter == ViewerFrame.SideFilter.FRIENDLY) {
            return sideId.equals(playerSide);
        }
        return !sideId.equals(playerSide);
    }

    private static String abbreviate(String text, int maxChars) {
        if (text == null || text.isEmpty() || maxChars <= 1) {
            return "-";
        }
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, Math.max(1, maxChars - 3)) + "...";
    }

    private static Font pickUiFont(float size) {
        String[] candidates = {
            "PingFang SC",
            "Noto Sans CJK SC",
            "Microsoft YaHei",
            "Heiti SC",
            "Source Han Sans SC",
            Font.SANS_SERIF
        };
        String probe = "空战战术视图导弹航迹操作";
        for (String name : candidates) {
            Font f = new Font(name, Font.PLAIN, Math.round(size));
            if (f.canDisplayUpTo(probe) < 0) {
                return f;
            }
        }
        return new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(size));
    }

    private static String onOff(boolean v) {
        return v ? "开" : "关";
    }

    private static String cameraModeLabel(ViewerFrame.CameraMode mode) {
        return switch (mode) {
            case ORBIT -> "环绕";
            case TOPDOWN -> "俯视";
            case CHASE -> "跟随";
        };
    }

    private static String sideFilterLabel(ViewerFrame.SideFilter filter) {
        return switch (filter) {
            case ALL -> "全部";
            case FRIENDLY -> "仅友方";
            case HOSTILE -> "仅敌方";
        };
    }

    private static String missilePhaseLabel(String phase) {
        return switch (phase) {
            case "LAUNCH" -> "发射";
            case "MIDCOURSE" -> "中段";
            case "TERMINAL" -> "末制导";
            case "ENDGAME" -> "末段";
            default -> phase;
        };
    }

    private static Color missileColor(String phase, String result) {
        if ("hit".equals(result)) {
            return new Color(255, 180, 70);
        }
        if ("miss".equals(result)) {
            return new Color(170, 170, 170);
        }
        return switch (phase) {
            case "LAUNCH" -> new Color(245, 220, 110);
            case "MIDCOURSE" -> new Color(90, 220, 245);
            case "TERMINAL" -> new Color(250, 150, 95);
            case "ENDGAME" -> new Color(245, 110, 110);
            default -> new Color(210, 210, 210);
        };
    }

    private static Vec3 terrainPoint(double x, double y) {
        return new Vec3(x, y, terrainHeightM(x, y));
    }

    private static double terrainHeightM(double x, double y) {
        double h1 = 1400.0 * Math.sin(x / 48_000.0) * Math.cos(y / 42_000.0);
        double h2 = 700.0 * Math.sin((x + y) / 95_000.0);
        double h3 = 350.0 * Math.cos((x - y) / 61_000.0);
        return Math.max(0.0, h1 + h2 + h3);
    }

    private record PickCandidate(double sx, double sy, String sideId, boolean alive) {}

    private record EntityDraw(SimulationRunner.EntitySnapshot entity, Projected projected) {}

    private record ThreatInfo(SimulationRunner.EntitySnapshot hostile, double rangeM) {}

    private static final class MeshFaceDraw {
        private final int[] xs;
        private final int[] ys;
        private final int n;
        private final double depth;
        private final Color fill;
        private final Color stroke;

        private MeshFaceDraw(int[] xs, int[] ys, int n, double depth, Color fill, Color stroke) {
            this.xs = xs;
            this.ys = ys;
            this.n = n;
            this.depth = depth;
            this.fill = fill;
            this.stroke = stroke;
        }
    }
}

final class Vec3 {
    final double x;
    final double y;
    final double z;

    Vec3(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    double x() {
        return x;
    }

    double y() {
        return y;
    }

    double z() {
        return z;
    }
}

final class Projected {
    final double sx;
    final double sy;
    final double depth;

    Projected(double sx, double sy, double depth) {
        this.sx = sx;
        this.sy = sy;
        this.depth = depth;
    }

    double sx() {
        return sx;
    }

    double sy() {
        return sy;
    }

    double depth() {
        return depth;
    }
}

final class Camera {
    final Vec3 eye;
    final Vec3 right;
    final Vec3 up;
    final Vec3 forward;
    final double focal;
    final int width;
    final int height;

    private Camera(Vec3 eye, Vec3 right, Vec3 up, Vec3 forward, double focal, int width, int height) {
        this.eye = eye;
        this.right = right;
        this.up = up;
        this.forward = forward;
        this.focal = focal;
        this.width = width;
        this.height = height;
    }

    static Camera aroundFocus(
            Vec3 focus, double yawRad, double pitchRad, double distanceM, int viewportWidth, int viewportHeight) {
        double dx = Math.cos(pitchRad) * Math.cos(yawRad);
        double dy = Math.cos(pitchRad) * Math.sin(yawRad);
        double dz = Math.sin(pitchRad);
        Vec3 eye = new Vec3(
                focus.x + distanceM * dx,
                focus.y + distanceM * dy,
                Math.max(2000.0, focus.z + distanceM * dz));
        return fromEyeFocus(eye, focus, viewportWidth, viewportHeight);
    }

    static Camera topDown(Vec3 focus, double yawRad, double distanceM, int viewportWidth, int viewportHeight) {
        double sideOffset = distanceM * 0.18;
        Vec3 eye = new Vec3(
                focus.x + sideOffset * Math.cos(yawRad),
                focus.y + sideOffset * Math.sin(yawRad),
                Math.max(20_000.0, focus.z + distanceM * 1.1));
        return fromEyeFocus(eye, focus, viewportWidth, viewportHeight);
    }

    static Camera chase(
            SimulationRunner.EntitySnapshot selected,
            Vec3 fallbackFocus,
            double distanceM,
            int viewportWidth,
            int viewportHeight) {
        if (selected == null || !selected.alive()) {
            return aroundFocus(
                    fallbackFocus,
                    Math.toRadians(35.0),
                    Math.toRadians(22.0),
                    distanceM,
                    viewportWidth,
                    viewportHeight);
        }
        double vx = selected.vx();
        double vy = selected.vy();
        double vz = selected.vz();
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        Vec3 velDir = speed < 1e-3 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(vx / speed, vy / speed, vz / speed);
        Vec3 focus = new Vec3(selected.x(), selected.y(), selected.z());
        Vec3 eye = new Vec3(
                focus.x - velDir.x * 35_000.0,
                focus.y - velDir.y * 35_000.0,
                Math.max(2_500.0, focus.z + 9_000.0 - velDir.z * 12_000.0));
        return fromEyeFocus(eye, focus, viewportWidth, viewportHeight);
    }

    private static Camera fromEyeFocus(Vec3 eye, Vec3 focus, int viewportWidth, int viewportHeight) {
        Vec3 forward = normalize(new Vec3(focus.x - eye.x, focus.y - eye.y, focus.z - eye.z));
        Vec3 worldUp = new Vec3(0.0, 0.0, 1.0);
        Vec3 right = normalize(cross(forward, worldUp));
        if (length(right) < 1e-6) {
            right = new Vec3(1.0, 0.0, 0.0);
        }
        Vec3 up = normalize(cross(right, forward));
        int width = Math.max(320, viewportWidth);
        int height = Math.max(240, viewportHeight);
        double fovRad = Math.toRadians(38.0);
        double focal = width * 0.5 / Math.tan(fovRad * 0.5);
        return new Camera(eye, right, up, forward, focal, width, height);
    }

    Projected project(Vec3 world) {
        Vec3 rel = new Vec3(world.x - eye.x, world.y - eye.y, world.z - eye.z);
        double xCam = dot(rel, right);
        double yCam = dot(rel, up);
        double zCam = dot(rel, forward);
        if (zCam <= 100.0) {
            return null;
        }
        double sx = width * 0.5 + xCam * focal / zCam;
        double sy = height * 0.5 - yCam * focal / zCam;
        return new Projected(sx, sy, zCam);
    }

    private static Vec3 cross(Vec3 a, Vec3 b) {
        return new Vec3(
                a.y * b.z - a.z * b.y,
                a.z * b.x - a.x * b.z,
                a.x * b.y - a.y * b.x);
    }

    private static double dot(Vec3 a, Vec3 b) {
        return a.x * b.x + a.y * b.y + a.z * b.z;
    }

    private static double length(Vec3 v) {
        return Math.sqrt(dot(v, v));
    }

    private static Vec3 normalize(Vec3 v) {
        double len = length(v);
        if (len < 1e-8) {
            return new Vec3(0.0, 0.0, 0.0);
        }
        return new Vec3(v.x / len, v.y / len, v.z / len);
    }
}
