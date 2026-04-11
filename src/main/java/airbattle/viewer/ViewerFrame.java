/*
 * EN: Top-level viewer window/controller extracted from Battle3DViewer to reduce God-class coupling.
 * 中文：从 Battle3DViewer 抽离出的顶层窗口/控制器，降低单类耦合。
 */
package airbattle.viewer;

import static airbattle.Math3D.clamp;

import airbattle.Config;
import airbattle.model.SimulationRunner;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.JFrame;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public final class ViewerFrame extends JFrame {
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
    private boolean showTrackDebug = false;
    private boolean showMissiles = true;
    private boolean showEvents = false;
    private boolean showTrails = false;
    private boolean showMfd = false;
    private boolean showHmd = false;
    private boolean showRings = false;
    private boolean showLegend = false;
    private boolean showHelp = false;
    private boolean showTelemetry = false;

    public ViewerFrame(
            SimulationRunner.LiveSession session,
            String playerSide,
            double missionDurationS,
            double dt,
            int recentEventsLimit) {
        super("空战 3D 战术视图");
        this.session = session;
        this.playerSide = playerSide;
        this.missionDurationS = missionDurationS;
        this.dt = dt;
        this.recentEventsLimit = recentEventsLimit;
        this.baseTicksPerFrame = Math.max(1, (int) Math.round(0.12 / dt));
        this.panel = new RenderPanel(playerSide);

        setTitle("空战 3D 战术视图");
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
                showRings,
                showLegend,
                showHelp,
                showTelemetry);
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
        MouseAdapter mouseAdapter = new MouseAdapter() {
            private int dragLastX;
            private int dragLastY;
            private boolean rotating;

            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    String picked = panel.pickControllableEntityAt(e.getX(), e.getY(), playerSide);
                    if (picked != null) {
                        selectedEntityId = picked;
                        focusSelected = true;
                    }
                } else if (SwingUtilities.isRightMouseButton(e)) {
                    rotating = true;
                    dragLastX = e.getX();
                    dragLastY = e.getY();
                }
                panel.requestFocusInWindow();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    rotating = false;
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (!rotating) {
                    return;
                }
                int dx = e.getX() - dragLastX;
                int dy = e.getY() - dragLastY;
                dragLastX = e.getX();
                dragLastY = e.getY();
                panel.adjustYaw(dx * 0.0065);
                panel.adjustPitch(-dy * 0.0045);
            }

            @Override
            public void mouseWheelMoved(java.awt.event.MouseWheelEvent e) {
                panel.adjustDistance(4500.0 * e.getPreciseWheelRotation());
            }
        };
        panel.addMouseListener(mouseAdapter);
        panel.addMouseMotionListener(mouseAdapter);
        panel.addMouseWheelListener(mouseAdapter);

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
        boolean shift = e.isShiftDown();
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
        if (code == KeyEvent.VK_F3) {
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
        if (code == KeyEvent.VK_F4) {
            showLegend = !showLegend;
            return;
        }
        if (code == KeyEvent.VK_X) {
            panel.resetCamera();
            return;
        }
        if (code == KeyEvent.VK_F1) {
            showHelp = !showHelp;
            if (showHelp) {
                showTelemetry = false;
            }
            return;
        }
        if (code == KeyEvent.VK_F2) {
            showTelemetry = !showTelemetry;
            if (showTelemetry) {
                showHelp = false;
            }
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
            if (shift) {
                adjustClimbRate(5.0);
            } else {
                adjustThrottle(0.05);
            }
        } else if (code == KeyEvent.VK_S) {
            if (shift) {
                adjustClimbRate(-5.0);
            } else {
                adjustThrottle(-0.05);
            }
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
            if (shift) {
                toggleJammer();
            } else {
                toggleRadar();
            }
        } else if (code == KeyEvent.VK_E) {
            toggleJammer();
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

    enum Outcome {
        ONGOING,
        VICTORY,
        DEFEAT,
        DRAW
    }

    enum CameraMode {
        ORBIT,
        TOPDOWN,
        CHASE;

        CameraMode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    enum SideFilter {
        ALL,
        FRIENDLY,
        HOSTILE;

        SideFilter next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }
}
