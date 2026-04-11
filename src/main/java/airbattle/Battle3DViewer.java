/*
 * EN: Thin launch entry for the 3D tactical viewer frontend.
 * 中文：3D 战术视图前端的薄入口启动器。
 */
package airbattle;

import airbattle.viewer.ViewerFrame;
import airbattle.model.SimulationRunner;
import javax.swing.SwingUtilities;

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
}
