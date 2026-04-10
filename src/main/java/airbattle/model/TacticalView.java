/*
 * EN: ASCII tactical map renderer for terminal play mode.
 * 中文：终端模式的 ASCII 战术态势图渲染器。
 */
package airbattle.model;

import static airbattle.Math3D.clamp;

import java.util.ArrayList;
import java.util.List;

final class TacticalView {
    private TacticalView() {}

    static String render(SimulationState state, String playerSide, double rangeKm, int width, int height) {
        int w = Math.max(21, width);
        int h = Math.max(9, height);
        double halfRangeM = Math.max(10_000.0, rangeKm * 1000.0 * 0.5);
        double scaleX = (w - 1) / (2.0 * halfRangeM);
        double scaleY = (h - 1) / (2.0 * halfRangeM);

        airbattle.Math3D.Vec3 center = centerOfPlayerForce(state, playerSide);
        char[][] grid = new char[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                grid[y][x] = '.';
            }
        }

        int cx = w / 2;
        int cy = h / 2;
        for (int x = 0; x < w; x++) {
            grid[cy][x] = '-';
        }
        for (int y = 0; y < h; y++) {
            grid[y][cx] = '|';
        }
        grid[cy][cx] = '+';

        placeTracks(state, playerSide, center, grid, scaleX, scaleY, halfRangeM);
        placeEntities(state, playerSide, center, grid, scaleX, scaleY, halfRangeM);

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("tactical_map range=%.0fkm center=(%.0f, %.0f)%n", rangeKm, center.x(), center.y()));
        for (int y = 0; y < h; y++) {
            sb.append(grid[y]).append('\n');
        }
        sb.append("legend: F=friendly E=enemy x=destroyed T=FC track t=track + center axes");
        return sb.toString();
    }

    private static void placeEntities(
            SimulationState state,
            String playerSide,
            airbattle.Math3D.Vec3 center,
            char[][] grid,
            double scaleX,
            double scaleY,
            double halfRangeM) {
        for (Entity entity : state.entities.values()) {
            double dx = entity.transform.positionM.x() - center.x();
            double dy = entity.transform.positionM.y() - center.y();
            if (Math.abs(dx) > halfRangeM || Math.abs(dy) > halfRangeM) {
                continue;
            }
            int gx = (int) Math.round((dx + halfRangeM) * scaleX);
            int gy = (int) Math.round((halfRangeM - dy) * scaleY);
            if (!inBounds(grid, gx, gy)) {
                continue;
            }
            char marker;
            if (!entity.alive) {
                marker = 'x';
            } else if (entity.sideId.equals(playerSide)) {
                marker = 'F';
            } else {
                marker = 'E';
            }
            grid[gy][gx] = marker;
        }
    }

    private static void placeTracks(
            SimulationState state,
            String playerSide,
            airbattle.Math3D.Vec3 center,
            char[][] grid,
            double scaleX,
            double scaleY,
            double halfRangeM) {
        List<Track> playerTracks = new ArrayList<>();
        for (Entity entity : state.entities.values()) {
            if (!entity.alive || !entity.sideId.equals(playerSide)) {
                continue;
            }
            playerTracks.addAll(entity.trackManager.tracksByTarget.values());
        }
        for (Track track : playerTracks) {
            double dx = track.estimatedPositionM.x() - center.x();
            double dy = track.estimatedPositionM.y() - center.y();
            if (Math.abs(dx) > halfRangeM || Math.abs(dy) > halfRangeM) {
                continue;
            }
            int gx = (int) Math.round((dx + halfRangeM) * scaleX);
            int gy = (int) Math.round((halfRangeM - dy) * scaleY);
            if (!inBounds(grid, gx, gy)) {
                continue;
            }
            double confidence = clamp(track.fireControlQuality * 0.7 + track.trackQuality * 0.3);
            char marker = confidence >= 0.7 ? 'T' : 't';
            if (grid[gy][gx] == '.') {
                grid[gy][gx] = marker;
            }
        }
    }

    private static boolean inBounds(char[][] grid, int x, int y) {
        return y >= 0 && y < grid.length && x >= 0 && x < grid[0].length;
    }

    private static airbattle.Math3D.Vec3 centerOfPlayerForce(SimulationState state, String playerSide) {
        double sx = 0.0;
        double sy = 0.0;
        double sz = 0.0;
        int n = 0;
        for (Entity entity : state.entities.values()) {
            if (!entity.alive || !entity.sideId.equals(playerSide)) {
                continue;
            }
            sx += entity.transform.positionM.x();
            sy += entity.transform.positionM.y();
            sz += entity.transform.positionM.z();
            n += 1;
        }
        if (n == 0) {
            return new airbattle.Math3D.Vec3(0.0, 0.0, 0.0);
        }
        return new airbattle.Math3D.Vec3(sx / n, sy / n, sz / n);
    }
}
