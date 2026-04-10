/*
 * EN: Swing-based 3D tactical viewer with camera controls, HUD, MFD/HMD overlays, and live input.
 * 中文：基于 Swing 的 3D 战术观察器，包含相机控制、HUD、MFD/HMD 叠层和实时操作输入。
 */
package airbattle;

import static airbattle.Math3D.clamp;

import airbattle.model.SimulationRunner;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.AbstractAction;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public final class Battle3DViewer {
    private Battle3DViewer() {}

    public static void run(
            Config config,
            String scenario,
            long seed,
            String playerSide,
            double missionDurationS,
            int recentEventsLimit) {
        Runnable launch = () -> {
            SimulationRunner.LiveSession session = SimulationRunner.createLiveSession(config, scenario, seed);
            ViewerFrame frame =
                    new ViewerFrame(session, playerSide, missionDurationS, config.dt(), recentEventsLimit);
            frame.setVisible(true);
        };
        if (SwingUtilities.isEventDispatchThread()) {
            launch.run();
        } else {
            SwingUtilities.invokeLater(launch);
        }
    }

    private static final class ViewerFrame extends JFrame {
        private final SimulationRunner.LiveSession session;
        private final String playerSide;
        private final double missionDurationS;
        private final double dt;
        private final int recentEventsLimit;
        private final RenderPanel panel;
        private final Timer timer;
        private boolean paused = false;
        private double simSpeed = 1.0;
        private int baseTicksPerFrame;
        private String selectedEntityId;
        private CameraMode cameraMode = CameraMode.ORBIT;
        private SideFilter sideFilter = SideFilter.ALL;
        private boolean focusSelected = false;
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

        ViewerFrame(
                SimulationRunner.LiveSession session,
                String playerSide,
                double missionDurationS,
                double dt,
                int recentEventsLimit) {
            super("AirBattle 3D Tactical View");
            this.session = session;
            this.playerSide = playerSide;
            this.missionDurationS = missionDurationS;
            this.dt = dt;
            this.recentEventsLimit = recentEventsLimit;
            this.baseTicksPerFrame = Math.max(1, (int) Math.round(0.12 / dt));
            this.panel = new RenderPanel(playerSide);

            setTitle("AirBattle 3D Tactical View");
            setContentPane(panel);
            pack();
            setMinimumSize(getSize());
            setLocationRelativeTo(null);
            setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            addWindowListener(new WindowAdapter() {
                @Override
                public void windowOpened(WindowEvent e) {
                    panel.requestFocusInWindow();
                }

                @Override
                public void windowClosed(WindowEvent e) {
                    timer.stop();
                }
            });

            List<String> sideEntities = selectableEntities();
            this.selectedEntityId = sideEntities.isEmpty() ? null : sideEntities.get(0);
            installKeyBindings();

            this.timer = new Timer(33, this::onFrame);
            this.timer.start();
        }

        private void onFrame(ActionEvent ignored) {
            SimulationRunner.FrameSnapshot snapshot = session.snapshot(playerSide, missionDurationS, recentEventsLimit);
            Outcome outcome = evaluateOutcome(snapshot);
            if (!paused && outcome == Outcome.ONGOING) {
                int ticks = Math.max(1, (int) Math.round(baseTicksPerFrame * simSpeed));
                session.stepTicks(ticks);
                snapshot = session.snapshot(playerSide, missionDurationS, recentEventsLimit);
                outcome = evaluateOutcome(snapshot);
            }
            ensureSelectedEntityAlive();
            panel.setSnapshot(
                    snapshot,
                    selectedEntityId,
                    paused,
                    simSpeed,
                    missionDurationS,
                    outcome,
                    cameraMode,
                    sideFilter,
                    focusSelected,
                    showTerrain,
                    showGrid,
                    showTracks,
                    showTrackDebug,
                    showMissiles,
                    showEvents,
                    showTrails,
                    showMfd,
                    showHmd,
                    showRings);
            panel.repaint();
        }

        private Outcome evaluateOutcome(SimulationRunner.FrameSnapshot s) {
            if (s.enemyAlive() <= 0 && s.friendlyAlive() > 0) {
                return Outcome.VICTORY;
            }
            if (s.friendlyAlive() <= 0 && s.enemyAlive() > 0) {
                return Outcome.DEFEAT;
            }
            if (s.enemyAlive() <= 0 && s.friendlyAlive() <= 0) {
                return Outcome.DRAW;
            }
            if (s.timeS() < missionDurationS) {
                return Outcome.ONGOING;
            }
            if (s.missionScore() >= s.victoryThreshold()) {
                return Outcome.VICTORY;
            }
            if (s.missionScore() <= s.defeatThreshold()) {
                return Outcome.DEFEAT;
            }
            return Outcome.DRAW;
        }

        private void installKeyBindings() {
            panel.setFocusable(true);
            panel.addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) {
                    handleKeyPressed(e);
                }
            });

            panel.getInputMap().put(KeyStroke.getKeyStroke("SPACE"), "togglePause");
            panel.getActionMap().put("togglePause", new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    paused = !paused;
                }
            });
        }

        private void handleKeyPressed(KeyEvent e) {
            int code = e.getKeyCode();
            if (code == KeyEvent.VK_TAB) {
                cycleSelectedEntity();
                return;
            }
            if (code == KeyEvent.VK_OPEN_BRACKET || code == KeyEvent.VK_MINUS) {
                simSpeed = Math.max(0.2, simSpeed - 0.1);
                return;
            }
            if (code == KeyEvent.VK_CLOSE_BRACKET || code == KeyEvent.VK_EQUALS) {
                simSpeed = Math.min(4.0, simSpeed + 0.1);
                return;
            }
            if (code == KeyEvent.VK_M) {
                cameraMode = cameraMode.next();
                return;
            }
            if (code == KeyEvent.VK_V) {
                sideFilter = sideFilter.next();
                return;
            }
            if (code == KeyEvent.VK_P) {
                focusSelected = !focusSelected;
                return;
            }
            if (code == KeyEvent.VK_T) {
                showTerrain = !showTerrain;
                return;
            }
            if (code == KeyEvent.VK_G) {
                showGrid = !showGrid;
                return;
            }
            if (code == KeyEvent.VK_K) {
                showTracks = !showTracks;
                return;
            }
            if (code == KeyEvent.VK_Y) {
                showTrackDebug = !showTrackDebug;
                return;
            }
            if (code == KeyEvent.VK_I) {
                showMissiles = !showMissiles;
                return;
            }
            if (code == KeyEvent.VK_E) {
                showEvents = !showEvents;
                return;
            }
            if (code == KeyEvent.VK_L) {
                showTrails = !showTrails;
                return;
            }
            if (code == KeyEvent.VK_Z) {
                showMfd = !showMfd;
                return;
            }
            if (code == KeyEvent.VK_H) {
                showHmd = !showHmd;
                return;
            }
            if (code == KeyEvent.VK_O) {
                showRings = !showRings;
                return;
            }
            if (code == KeyEvent.VK_X) {
                panel.resetCamera();
                return;
            }
            if (code == KeyEvent.VK_Q || code == KeyEvent.VK_ESCAPE) {
                dispose();
                return;
            }
            if (code == KeyEvent.VK_LEFT) {
                panel.adjustYaw(-0.06);
                return;
            }
            if (code == KeyEvent.VK_RIGHT) {
                panel.adjustYaw(0.06);
                return;
            }
            if (code == KeyEvent.VK_UP) {
                panel.adjustPitch(0.04);
                return;
            }
            if (code == KeyEvent.VK_DOWN) {
                panel.adjustPitch(-0.04);
                return;
            }
            if (code == KeyEvent.VK_PAGE_UP) {
                panel.adjustDistance(-8000.0);
                return;
            }
            if (code == KeyEvent.VK_PAGE_DOWN) {
                panel.adjustDistance(8000.0);
                return;
            }
            if (selectedEntityId == null) {
                return;
            }

            if (code == KeyEvent.VK_W) {
                adjustThrottle(0.05);
            } else if (code == KeyEvent.VK_S) {
                adjustThrottle(-0.05);
            } else if (code == KeyEvent.VK_A) {
                adjustTurnRate(-5.0);
            } else if (code == KeyEvent.VK_D) {
                adjustTurnRate(5.0);
            } else if (code == KeyEvent.VK_C) {
                session.setTurnRate(selectedEntityId, 0.0);
            } else if (code == KeyEvent.VK_U) {
                adjustClimbRate(5.0);
            } else if (code == KeyEvent.VK_N) {
                adjustClimbRate(-5.0);
            } else if (code == KeyEvent.VK_B) {
                session.setClimbRate(selectedEntityId, 0.0);
            } else if (code == KeyEvent.VK_1) {
                session.setFlightPreset(selectedEntityId, "cruise");
            } else if (code == KeyEvent.VK_2) {
                session.setFlightPreset(selectedEntityId, "intercept");
            } else if (code == KeyEvent.VK_3) {
                session.setFlightPreset(selectedEntityId, "energy");
            } else if (code == KeyEvent.VK_4) {
                session.setFlightPreset(selectedEntityId, "defensive");
            } else if (code == KeyEvent.VK_F) {
                toggleFlightModel();
            } else if (code == KeyEvent.VK_R) {
                toggleRadar();
            } else if (code == KeyEvent.VK_J) {
                toggleJammer();
            }
        }

        private void cycleSelectedEntity() {
            List<String> ids = selectableEntities();
            if (ids.isEmpty()) {
                selectedEntityId = null;
                return;
            }
            if (selectedEntityId == null) {
                selectedEntityId = ids.get(0);
                return;
            }
            int idx = ids.indexOf(selectedEntityId);
            if (idx < 0) {
                selectedEntityId = ids.get(0);
                return;
            }
            selectedEntityId = ids.get((idx + 1) % ids.size());
        }

        private List<String> selectableEntities() {
            List<String> all = session.listEntitiesForSide(playerSide);
            List<String> alive = new ArrayList<>();
            for (String id : all) {
                if (session.isAlive(id)) {
                    alive.add(id);
                }
            }
            return alive.isEmpty() ? all : alive;
        }

        private void ensureSelectedEntityAlive() {
            if (selectedEntityId != null && session.isAlive(selectedEntityId)) {
                return;
            }
            List<String> ids = selectableEntities();
            selectedEntityId = ids.isEmpty() ? null : ids.get(0);
        }

        private void adjustThrottle(double delta) {
            SimulationRunner.FrameSnapshot snapshot = session.snapshot(playerSide, missionDurationS, 0);
            SimulationRunner.EntitySnapshot entity = findEntity(snapshot.entities(), selectedEntityId);
            if (entity == null) {
                return;
            }
            session.setThrottle(selectedEntityId, clamp(entity.throttle() + delta));
        }

        private void adjustTurnRate(double delta) {
            SimulationRunner.FrameSnapshot snapshot = session.snapshot(playerSide, missionDurationS, 0);
            SimulationRunner.EntitySnapshot entity = findEntity(snapshot.entities(), selectedEntityId);
            if (entity == null) {
                return;
            }
            session.setTurnRate(selectedEntityId, entity.turnRateDegPerS() + delta);
        }

        private void adjustClimbRate(double delta) {
            SimulationRunner.FrameSnapshot snapshot = session.snapshot(playerSide, missionDurationS, 0);
            SimulationRunner.EntitySnapshot entity = findEntity(snapshot.entities(), selectedEntityId);
            if (entity == null) {
                return;
            }
            session.setClimbRate(selectedEntityId, entity.climbRateMps() + delta);
        }

        private void toggleFlightModel() {
            SimulationRunner.FrameSnapshot snapshot = session.snapshot(playerSide, missionDurationS, 0);
            SimulationRunner.EntitySnapshot entity = findEntity(snapshot.entities(), selectedEntityId);
            if (entity == null) {
                return;
            }
            session.setFlightModel(selectedEntityId, !entity.flightModelEnabled());
        }

        private void toggleRadar() {
            SimulationRunner.FrameSnapshot snapshot = session.snapshot(playerSide, missionDurationS, 0);
            SimulationRunner.EntitySnapshot entity = findEntity(snapshot.entities(), selectedEntityId);
            if (entity == null) {
                return;
            }
            session.setRadar(selectedEntityId, !entity.radarOn());
        }

        private void toggleJammer() {
            SimulationRunner.FrameSnapshot snapshot = session.snapshot(playerSide, missionDurationS, 0);
            SimulationRunner.EntitySnapshot entity = findEntity(snapshot.entities(), selectedEntityId);
            if (entity == null) {
                return;
            }
            session.setJammer(selectedEntityId, !entity.jammerOn());
        }

        private static SimulationRunner.EntitySnapshot findEntity(
                List<SimulationRunner.EntitySnapshot> entities, String entityId) {
            if (entityId == null) {
                return null;
            }
            for (SimulationRunner.EntitySnapshot entity : entities) {
                if (entity.entityId().equals(entityId)) {
                    return entity;
                }
            }
            return null;
        }

        private enum Outcome {
            ONGOING,
            VICTORY,
            DEFEAT,
            DRAW
        }

        private enum CameraMode {
            ORBIT,
            TOPDOWN,
            CHASE;

            CameraMode next() {
                return values()[(ordinal() + 1) % values().length];
            }
        }

        private enum SideFilter {
            ALL,
            FRIENDLY,
            HOSTILE;

            SideFilter next() {
                return values()[(ordinal() + 1) % values().length];
            }
        }
    }

    private static final class RenderPanel extends JPanel {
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
        private final Map<String, List<Vec3>> entityTrails = new HashMap<>();
        private final Map<String, List<Vec3>> missileTrails = new HashMap<>();
        private double yawRad = Math.toRadians(35.0);
        private double pitchRad = Math.toRadians(22.0);
        private double cameraDistanceM = 140_000.0;

        RenderPanel(String playerSide) {
            this.playerSide = playerSide;
            this.assetManager = AssetManager.loadDefaultOrFallback();
            setPreferredSize(new java.awt.Dimension(1360, 840));
            setFont(new Font("Monospaced", Font.PLAIN, 13));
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
                boolean showRings) {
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
            updateTrails(snapshot);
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
                drawMfdPanels(g2, selected, snapshot.tracks(), snapshot.missiles(), snapshot.entities());
            }
            drawLegend(g2);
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
                g2.setColor(new Color(210, 220, 230));
                g2.drawString("HMD: no hostile in scope", cx - 90, 24);
                return;
            }
            SimulationRunner.EntitySnapshot hostile = threat.hostile();
            double dx = hostile.x() - selected.x();
            double dy = hostile.y() - selected.y();
            double dz = hostile.z() - selected.z();
            double bearing = Math.toDegrees(Math.atan2(dy, dx));
            double elev = Math.toDegrees(Math.atan2(dz, Math.hypot(dx, dy)));
            g2.setColor(new Color(245, 170, 130));
            g2.drawString(
                    String.format(
                            "HMD THREAT: %s  range=%.1fkm  bearing=%+.0fdeg  elev=%+.0fdeg",
                            hostile.entityId(),
                            threat.rangeM() / 1000.0,
                            bearing,
                            elev),
                    cx - 210,
                    24);

            Projected pt = camera.project(new Vec3(hostile.x(), hostile.y(), hostile.z()));
            if (pt != null) {
                int x = (int) pt.sx;
                int y = (int) pt.sy;
                g2.drawRect(x - 12, y - 12, 24, 24);
                g2.drawLine(cx, cy, x, y);
            }
        }

        private void drawMfdPanels(
                Graphics2D g2,
                SimulationRunner.EntitySnapshot selected,
                List<SimulationRunner.TrackSnapshot> tracks,
                List<SimulationRunner.MissileSnapshot> missiles,
                List<SimulationRunner.EntitySnapshot> entities) {
            int margin = 14;
            int leftW = 390;
            int leftH = 214;
            int leftX = margin;
            int leftY = getHeight() - leftH - margin;
            drawPanel(g2, leftX, leftY, leftW, leftH, "MFD-L OWN SHIP");

            int ly = leftY + 34;
            if (selected == null) {
                g2.setColor(new Color(220, 230, 245));
                g2.drawString("No selected entity", leftX + 12, ly);
            } else {
                double speed = Math.sqrt(
                        selected.vx() * selected.vx()
                                + selected.vy() * selected.vy()
                                + selected.vz() * selected.vz());
                g2.setColor(new Color(220, 230, 245));
                g2.drawString(
                        String.format(
                                "%s  ALT %.0fm  SPD %.1fm/s",
                                selected.entityId(), selected.z(), speed),
                        leftX + 12,
                        ly);
                ly += 20;
                drawBar(g2, leftX + 12, ly, 170, 10, selected.throttle(), new Color(95, 205, 255), "THR CMD");
                drawBar(g2, leftX + 204, ly, 170, 10, selected.throttleActual(), new Color(130, 235, 255), "THR ACT");
                ly += 24;
                drawBar(g2, leftX + 12, ly, 170, 10, clamp(Math.abs(selected.turnRateDegPerS()) / 60.0), new Color(190, 160, 255), "TURN CMD");
                drawBar(g2, leftX + 204, ly, 170, 10, clamp(Math.abs(selected.actualTurnRateDegPerS()) / 60.0), new Color(140, 230, 170), "TURN ACT");
                ly += 24;
                drawBar(g2, leftX + 12, ly, 170, 10, clamp(selected.turnEnvelope()), new Color(255, 220, 120), "ENERGY ENV");
                drawBar(g2, leftX + 204, ly, 170, 10, clamp(selected.exposure()), new Color(255, 120, 120), "EXPOSURE");
                ly += 24;
                g2.setColor(new Color(210, 220, 235));
                g2.drawString(
                        String.format(
                                "radar=%s  jammer=%s  missiles=%d  nTrust=%.2f nProbe=%.2f nStage=%s ewP=%s",
                                selected.radarOn() ? "on/" + selected.radarMode() : "off",
                                selected.jammerOn() ? "on" : "off",
                                selected.missiles(),
                                selected.networkTrust(),
                                selected.networkProbeSuspicion(),
                                selected.networkIntrusionStage(),
                                selected.ewProfileCurrent()),
                        leftX + 12,
                        ly);
                ly += 18;
                g2.drawString(
                        String.format(
                                "yaw=%+.0f  pit=%+.0f  rol=%+.0f  bank=%+.1f  mach=%.2f  gfac=%.2f  stall=%.2f  nz=%.2fg",
                                selected.yawDeg(),
                                selected.pitchDeg(),
                                selected.rollDeg(),
                                selected.bankAngleDeg(),
                                selected.mach(),
                                selected.machGAuthority(),
                                selected.stallFactor(),
                                selected.normalLoadG()),
                        leftX + 12,
                        ly);
                ly += 18;
                g2.drawString(
                        String.format(
                                "aoa=%+.1f  beta=%+.1f  rr=%+.1f  pr=%+.1f  yr=%+.1f  ail=%.2f ele=%.2f rud=%.2f",
                                selected.angleOfAttackDeg(),
                                selected.sideslipDeg(),
                                selected.rollRateDegPerS(),
                                selected.pitchRateDegPerS(),
                                selected.yawRateDegPerS(),
                                selected.aileronCommand(),
                                selected.elevatorCommand(),
                                selected.rudderCommand()),
                        leftX + 12,
                        ly);
                ly += 18;
                g2.drawString(
                        String.format(
                                "sep=%.2f  rho=%.2f",
                                selected.specificExcessAccelMps2(),
                                selected.airDensityRatio()),
                        leftX + 12,
                        ly);
            }

            int rightW = 390;
            int rightH = 296;
            int rightX = getWidth() - rightW - margin;
            int rightY = getHeight() - rightH - margin;
            drawPanel(g2, rightX, rightY, rightW, rightH, "MFD-R TRACK / WEAPON");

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
            g2.drawString("Top tracks:", rightX + 12, ty);
            ty += 16;
            for (int i = 0; i < Math.min(5, ownTracks.size()); i++) {
                SimulationRunner.TrackSnapshot t = ownTracks.get(i);
                g2.drawString(
                        String.format(
                                "%s q=%.2f fc=%.2f s=%.2f sig=%.0f src=%s",
                                t.targetEntityId(),
                                t.trackQuality(),
                                t.fireControlQuality(),
                                t.staleness(),
                                t.positionSigmaM(),
                                t.sourceSummary()),
                        rightX + 12,
                        ty);
                ty += 14;
            }
            if (ownTracks.isEmpty()) {
                g2.setColor(new Color(170, 185, 210));
                g2.drawString("no validated tracks", rightX + 12, ty);
                ty += 14;
            }

            ty += 10;
            g2.setColor(new Color(205, 222, 245));
            g2.drawString("Missiles:", rightX + 12, ty);
            ty += 16;
            List<SimulationRunner.MissileSnapshot> orderedMissiles = new ArrayList<>(missiles);
            orderedMissiles.sort((a, b) -> {
                int activeCmp = Boolean.compare(b.active(), a.active());
                if (activeCmp != 0) {
                    return activeCmp;
                }
                return Double.compare(b.supportQuality(), a.supportQuality());
            });
            for (int i = 0; i < Math.min(6, orderedMissiles.size()); i++) {
                SimulationRunner.MissileSnapshot m = orderedMissiles.get(i);
                SimulationRunner.EntitySnapshot target = selectedEntity(entities, m.targetEntityId());
                String targetSide = target == null ? "?" : target.sideId();
                g2.setColor(new Color(210, 220, 235));
                g2.drawString(
                        String.format(
                                "%s->%s(%s) %s sup=%.2f lock=%.2f",
                                m.shooterEntityId(),
                                m.targetEntityId(),
                                targetSide,
                                m.phase(),
                                m.supportQuality(),
                                m.lockConfidence()),
                        rightX + 12,
                        ty);
                ty += 14;
            }
            if (orderedMissiles.isEmpty()) {
                g2.setColor(new Color(170, 185, 210));
                g2.drawString("no missile objects", rightX + 12, ty);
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
            for (SimulationRunner.EntitySnapshot e : entities) {
                if (!isVisibleSide(e.sideId(), playerSide, sideFilter)) {
                    continue;
                }
                Projected p = camera.project(new Vec3(e.x(), e.y(), e.z()));
                if (p == null) {
                    continue;
                }
                draws.add(new EntityDraw(e, p));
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
            int y = 22;
            g2.setColor(new Color(220, 230, 245));
            g2.drawString(
                    String.format(
                            "t=%.1fs/%.1fs  score=%.3f  V>=%.2f D<=%.2f  friendly=%d enemy=%d  speed=%.1fx %s",
                            snapshot.timeS(),
                            missionDurationS,
                            snapshot.missionScore(),
                            snapshot.victoryThreshold(),
                            snapshot.defeatThreshold(),
                            snapshot.friendlyAlive(),
                            snapshot.enemyAlive(),
                            simSpeed,
                            paused ? "[PAUSED]" : ""),
                    x,
                    y);
            y += 18;
            g2.drawString(
                    String.format("selected=%s  yaw=%.0f pitch=%.0f dist=%.0fkm",
                            selectedEntityId == null ? "-" : selectedEntityId,
                            Math.toDegrees(yawRad),
                            Math.toDegrees(pitchRad),
                            cameraDistanceM / 1000.0),
                    x,
                    y);
            y += 18;
            g2.drawString(
                    String.format(
                            "assets=%s source=%s",
                            assetManager.usingFallbackManifest() ? "fallback" : "manifest",
                            assetManager.sourcePath()),
                    x,
                    y);
            y += 18;
            g2.drawString(
                    String.format(
                            "camera=%s filter=%s focus=%s | controls: SPACE pause, [/] speed, M camera, V filter, P focus, X reset cam, arrows view, PgUp/PgDn zoom, TAB select, W/S throttle, A/D turn, C reset turn, U/N climb, B reset climb, 1 cruise, 2 intercept, 3 energy, 4 defensive, F flight, R radar, J jammer, L trails, O rings, Y trackdbg, H hmd, Z mfd, Q quit",
                            cameraMode.name(),
                            sideFilter.name(),
                            focusSelected ? "selected" : "friendly_center"),
                    x,
                    y);
            y += 18;
            g2.drawString(
                    String.format(
                            "layers terrain=%s grid=%s tracks=%s trackdbg=%s missiles=%s trails=%s rings=%s hmd=%s mfd=%s events=%s | toggles: T/G/K/Y/I/L/O/H/Z/E",
                            onOff(showTerrain),
                            onOff(showGrid),
                            onOff(showTracks),
                            onOff(showTrackDebug),
                            onOff(showMissiles),
                            onOff(showTrails),
                            onOff(showRings),
                            onOff(showHmd),
                            onOff(showMfd),
                            onOff(showEvents)),
                    x,
                    y);
            y += 18;

            SimulationRunner.EntitySnapshot selected = selectedEntity(snapshot.entities(), selectedEntityId);
            if (selected != null) {
                double speed = Math.sqrt(
                        selected.vx() * selected.vx()
                                + selected.vy() * selected.vy()
                                + selected.vz() * selected.vz());
                g2.drawString(
                        String.format(
                                "unit=%s side=%s alt=%.0fm speed=%.1fm/s yaw/pit/rol=%+.0f/%+.0f/%+.0f thrCmd=%.2f thrAct=%.2f turnCmd=%.1f turnAct=%.1f env=%.2f bank=%+.1f mach=%.2f gfac=%.2f stall=%.2f aoa=%+.1f beta=%+.1f ail=%.2f ele=%.2f rud=%.2f nz=%.2f sep=%.2f rho=%.2f climbCmd=%.1f radar=%s jammer=%s missiles=%d nTrust=%.2f nProbe=%.2f nStage=%s ewP=%s ewRole=%s ewSync=%.2f",
                                selected.entityId(),
                                selected.sideId(),
                                selected.z(),
                                speed,
                                selected.yawDeg(),
                                selected.pitchDeg(),
                                selected.rollDeg(),
                                selected.throttle(),
                                selected.throttleActual(),
                                selected.turnRateDegPerS(),
                                selected.actualTurnRateDegPerS(),
                                selected.turnEnvelope(),
                                selected.bankAngleDeg(),
                                selected.mach(),
                                selected.machGAuthority(),
                                selected.stallFactor(),
                                selected.angleOfAttackDeg(),
                                selected.sideslipDeg(),
                                selected.aileronCommand(),
                                selected.elevatorCommand(),
                                selected.rudderCommand(),
                                selected.normalLoadG(),
                                selected.specificExcessAccelMps2(),
                                selected.airDensityRatio(),
                                selected.climbRateMps(),
                                selected.radarOn() ? "on/" + selected.radarMode() : "off",
                                selected.jammerOn() ? "on" : "off",
                                selected.missiles(),
                                selected.networkTrust(),
                                selected.networkProbeSuspicion(),
                                selected.networkIntrusionStage(),
                                selected.ewProfileCurrent(),
                                selected.ewCoopRole(),
                                selected.ewCoopSyncScore()),
                        x,
                        y);
            }

            int oy = y + 18;
            for (SimulationRunner.ObjectiveSnapshot objective : snapshot.objectives()) {
                g2.setColor(objective.met() ? new Color(120, 245, 160) : new Color(245, 210, 120));
                g2.drawString(
                        String.format(
                                "%s %.2f/%.2f score=%.3f",
                                objective.key(), objective.value(), objective.target(), objective.contribution()),
                        x,
                        oy);
                oy += 16;
            }
            long activeMissiles = snapshot.missiles().stream().filter(SimulationRunner.MissileSnapshot::active).count();
            long hitMissiles = snapshot.missiles().stream().filter(m -> "hit".equals(m.result())).count();
            long missMissiles = snapshot.missiles().stream().filter(m -> "miss".equals(m.result())).count();
            g2.setColor(new Color(220, 230, 245));
            g2.drawString(
                    String.format(
                            "missiles active=%d hit=%d miss=%d total=%d",
                            activeMissiles,
                            hitMissiles,
                            missMissiles,
                            snapshot.missiles().size()),
                    x,
                    oy + 2);
        }

        private void drawEvents(Graphics2D g2, List<String> events) {
            if (events.isEmpty()) {
                return;
            }
            int x = 14;
            int y = getHeight() - 16 * Math.min(8, events.size()) - 12;
            g2.setColor(new Color(170, 190, 220));
            g2.drawString("Recent events:", x, y);
            y += 14;
            int start = Math.max(0, events.size() - 7);
            for (int i = start; i < events.size(); i++) {
                g2.drawString(events.get(i), x, y);
                y += 14;
            }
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
            g2.drawString("Legend", tx, ty);
            ty += 16;

            drawLegendSwatch(g2, tx, ty, new Color(80, 230, 120), "Friendly entity");
            ty += 15;
            drawLegendSwatch(g2, tx, ty, new Color(240, 90, 90), "Hostile entity");
            ty += 15;
            drawLegendSwatch(g2, tx, ty, new Color(0, 220, 255), "High FC track");
            ty += 15;
            drawLegendSwatch(g2, tx, ty, new Color(120, 180, 230), "Track staleness halo");
            ty += 15;
            drawLegendSwatch(g2, tx, ty, new Color(175, 205, 250), "Track uncertainty sigma");
            ty += 15;
            drawLegendSwatch(g2, tx, ty, new Color(188, 212, 242), "Track provenance badge");
            ty += 15;
            drawLegendSwatch(g2, tx, ty, new Color(245, 220, 110), "Missile launch");
            ty += 15;
            drawLegendSwatch(g2, tx, ty, new Color(90, 220, 245), "Missile midcourse");
            ty += 15;
            drawLegendSwatch(g2, tx, ty, new Color(250, 150, 95), "Missile terminal");
            ty += 15;
            drawLegendSwatch(g2, tx, ty, new Color(245, 110, 110), "Missile endgame");
        }

        private void drawOutcomeBanner(Graphics2D g2) {
            if (outcome == ViewerFrame.Outcome.ONGOING) {
                return;
            }
            String text;
            Color color;
            if (outcome == ViewerFrame.Outcome.VICTORY) {
                text = "MISSION RESULT: VICTORY";
                color = new Color(100, 230, 140, 220);
            } else if (outcome == ViewerFrame.Outcome.DEFEAT) {
                text = "MISSION RESULT: DEFEAT";
                color = new Color(240, 110, 110, 220);
            } else {
                text = "MISSION RESULT: DRAW";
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
            g2.drawString("Press Q to close or keep observing.", x + 16, y + 47);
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

        private static String onOff(boolean v) {
            return v ? "on" : "off";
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

    private record Vec3(double x, double y, double z) {}

    private record Projected(double sx, double sy, double depth) {}

    private static final class Camera {
        private final Vec3 eye;
        private final Vec3 right;
        private final Vec3 up;
        private final Vec3 forward;
        private final double focal;
        private final int width;
        private final int height;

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
}
