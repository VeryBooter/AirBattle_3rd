/*
 * EN: Interactive terminal gameplay loop for issuing commands and stepping missions.
 * 中文：终端交互可玩循环，负责指令处理、回合推进和任务状态展示。
 */
package airbattle.model;

import static airbattle.Math3D.clamp;

import airbattle.Config;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

final class PlayableLoop {
    private final SimulationEngine engine;
    private final SimulationState state;
    private final String scenarioName;
    private final String playerSide;
    private final double missionDurationS;
    private final int ticksPerTurn;
    private final double secondsPerTurn;
    private final int recentEventsLimit;
    private final BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
    private int eventCursor;
    private final int initialFriendlyAlive;
    private final int initialEnemyAlive;

    private enum MissionOutcome {
        IN_PROGRESS,
        VICTORY,
        DEFEAT,
        DRAW
    }

    static void run(
            Config config,
            String scenario,
            long seed,
            String requestedPlayerSide,
            double missionDurationS,
            double turnSeconds,
            int recentEventsLimit)
            throws IOException {
        PlayableLoop loop = new PlayableLoop(
                config, scenario, seed, requestedPlayerSide, missionDurationS, turnSeconds, recentEventsLimit);
        loop.runLoop();
    }

    private PlayableLoop(
            Config config,
            String scenario,
            long seed,
            String requestedPlayerSide,
            double missionDurationS,
            double turnSeconds,
            int recentEventsLimit) {
        this.engine = new SimulationEngine(config, Scenarios.buildScenario(scenario), seed);
        this.state = engine.getState();
        this.scenarioName = scenario;
        this.playerSide = selectPlayerSide(requestedPlayerSide);
        this.missionDurationS = Math.max(10.0, missionDurationS);
        this.ticksPerTurn = Math.max(1, (int) Math.round(Math.max(0.2, turnSeconds) / config.dt()));
        this.secondsPerTurn = this.ticksPerTurn * config.dt();
        this.recentEventsLimit = Math.max(3, recentEventsLimit);
        this.eventCursor = state.eventLog.size();
        this.initialFriendlyAlive = aliveCountForSide(playerSide);
        this.initialEnemyAlive = aliveCountEnemy(playerSide);
    }

    private String selectPlayerSide(String requested) {
        String req = requested == null ? "" : requested.trim();
        List<String> sides = allSides();
        if (!req.isEmpty()) {
            for (String side : sides) {
                if (side.equalsIgnoreCase(req)) {
                    return side;
                }
            }
        }
        for (String side : sides) {
            if ("BLUE".equalsIgnoreCase(side)) {
                return side;
            }
        }
        return sides.isEmpty() ? "BLUE" : sides.get(0);
    }

    private List<String> allSides() {
        Map<String, Boolean> seen = new TreeMap<>();
        for (Entity entity : state.entities.values()) {
            seen.put(entity.sideId, Boolean.TRUE);
        }
        return new ArrayList<>(seen.keySet());
    }

    private void runLoop() throws IOException {
        MissionScoring.MissionScore score = currentMissionScore();
        System.out.printf(
                "PLAY MODE | scenario=%s | side=%s | mission=%.0fs | command_tick=%.1fs | preset=%s%n",
                scenarioName,
                playerSide,
                missionDurationS,
                secondsPerTurn,
                score.presetName());
        printHelp();
        printScenarioBriefing();
        printStatus();

        while (true) {
            MissionOutcome outcome = evaluateOutcome();
            if (outcome != MissionOutcome.IN_PROGRESS) {
                printMissionOutcome(outcome);
                return;
            }

            System.out.print("play> ");
            String line = reader.readLine();
            if (line == null) {
                System.out.println();
                return;
            }
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (handleCommand(line)) {
                return;
            }
        }
    }

    private boolean handleCommand(String line) {
        String[] parts = line.trim().split("\\s+");
        if (parts.length == 0) {
            return false;
        }
        String cmd = parts[0].toLowerCase(Locale.ROOT);

        switch (cmd) {
            case "help":
                printHelp();
                return false;
            case "status":
                printStatus();
                return false;
            case "hud":
                printStatus();
                System.out.println(TacticalView.render(state, playerSide, 240.0, 61, 21));
                return false;
            case "map":
                return handleMap(parts);
            case "brief":
                printScenarioBriefing();
                return false;
            case "objective":
            case "score":
                printObjectivesDetailed();
                return false;
            case "events":
                int count = parseInt(parts, 1, recentEventsLimit);
                printRecentEvents(count);
                return false;
            case "ewdiag":
                return handleEwDiag(parts);
            case "timeline": {
                int lines = parseInt(parts, 1, Math.max(12, recentEventsLimit * 2));
                String category = parts.length >= 3 ? parts[2] : "all";
                printEventTimeline(lines, category);
                return false;
            }
            case "step":
            case "run": {
                int turns = parseInt(parts, 1, 1);
                advanceTurns(turns);
                return false;
            }
            case "auto": {
                int turns = parseInt(parts, 1, 50);
                autoAdvance(turns);
                return false;
            }
            case "radar":
                return handleRadar(parts);
            case "radarmode":
                return handleRadarMode(parts);
            case "datalink":
                return handleDatalink(parts);
            case "flight":
                return handleFlight(parts);
            case "throttle":
                return handleThrottle(parts);
            case "turn":
                return handleTurn(parts);
            case "climb":
                return handleClimb(parts);
            case "flightpreset":
                return handleFlightPreset(parts);
            case "jammer":
                return handleJammer(parts);
            case "jammode":
                return handleJamMode(parts);
            case "emcon":
                return handleEmcon(parts);
            case "commit":
                return handleCommitAbort(parts, true);
            case "abort":
                return handleCommitAbort(parts, false);
            case "ewprofile":
                return handleEwProfile(parts);
            case "ewroe":
                return handleEwRoe(parts);
            case "eccm":
                return handleEccm(parts);
            case "ewrole":
                return handleEwRole(parts);
            case "list":
                printControllableEntities();
                return false;
            case "quit":
            case "exit":
                System.out.println("Mission aborted by player.");
                return true;
            default:
                System.out.println("Unknown command. Type `help`.");
                return false;
        }
    }

    private boolean handleRadar(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: radar <all|entity_id> <on|off>");
            return false;
        }
        Boolean on = parseOnOff(parts[2]);
        if (on == null) {
            System.out.println("radar state must be on/off.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            if (entity.radarSensor == null) {
                continue;
            }
            entity.emission.radarEmitting = on;
            if (!on) {
                entity.radarSensor.mode = RadarMode.SEARCH;
            }
        }
        System.out.printf("Applied radar=%s to %d entity(s).%n", on ? "on" : "off", selected.size());
        return false;
    }

    private boolean handleMap(String[] parts) {
        double rangeKm = parseDouble(parts, 1, 240.0);
        rangeKm = clamp(rangeKm, 50.0, 600.0);
        System.out.println(TacticalView.render(state, playerSide, rangeKm, 61, 21));
        return false;
    }

    private boolean handleRadarMode(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: radarmode <all|entity_id> <search|track|tws>");
            return false;
        }
        RadarMode mode;
        try {
            mode = RadarMode.valueOf(parts[2].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            System.out.println("invalid radarmode value.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            if (entity.radarSensor == null) {
                continue;
            }
            entity.radarSensor.mode = mode;
            entity.emission.radarEmitting = true;
        }
        System.out.printf("Applied radarmode=%s to %d entity(s).%n", mode, selected.size());
        return false;
    }

    private boolean handleDatalink(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: datalink <all|entity_id> <on|off>");
            return false;
        }
        Boolean on = parseOnOff(parts[2]);
        if (on == null) {
            System.out.println("datalink state must be on/off.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.emission.datalinkTransmitting = on;
        }
        System.out.printf("Applied datalink=%s to %d entity(s).%n", on ? "on" : "off", selected.size());
        return false;
    }

    private boolean handleFlight(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: flight <all|entity_id> <on|off>");
            return false;
        }
        Boolean on = parseOnOff(parts[2]);
        if (on == null) {
            System.out.println("flight state must be on/off.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.flightModelEnabled = on;
            if (!on) {
                entity.turnRateCommandDegPerS = 0.0;
                entity.throttleCommand = 0.5;
                entity.climbRateCommandMps = 0.0;
                entity.lastThrottleActual = 0.5;
                entity.lastNormalLoadG = 1.0;
                entity.lastMachGAuthority = 1.0;
                entity.lastRollRateDegPerS = 0.0;
                entity.lastPitchRateDegPerS = 0.0;
                entity.lastYawRateDegPerS = 0.0;
                entity.lastAileronCommand = 0.0;
                entity.lastElevatorCommand = 0.0;
                entity.lastRudderCommand = 0.0;
                entity.lastAngleOfAttackDeg = 0.0;
                entity.lastSideslipDeg = 0.0;
                entity.attitudeInitialized = false;
            }
        }
        System.out.printf("Applied flight_model=%s to %d entity(s).%n", on ? "on" : "off", selected.size());
        return false;
    }

    private boolean handleThrottle(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: throttle <all|entity_id> <0.0-1.0>");
            return false;
        }
        double throttle = parseDouble(parts, 2, -1.0);
        if (throttle < 0.0 || throttle > 1.0) {
            System.out.println("throttle must be in [0,1].");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.flightModelEnabled = true;
            entity.throttleCommand = throttle;
        }
        System.out.printf("Applied throttle=%.2f to %d entity(s).%n", throttle, selected.size());
        return false;
    }

    private boolean handleTurn(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: turn <all|entity_id> <-60..60 deg/s>");
            return false;
        }
        double turnRate = parseDouble(parts, 2, Double.NaN);
        if (Double.isNaN(turnRate) || turnRate < -60.0 || turnRate > 60.0) {
            System.out.println("turn rate must be in [-60,60] deg/s.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.flightModelEnabled = true;
            entity.turnRateCommandDegPerS = turnRate;
        }
        System.out.printf("Applied turn_rate=%.1f deg/s to %d entity(s).%n", turnRate, selected.size());
        return false;
    }

    private boolean handleClimb(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: climb <all|entity_id> <-100..100 m/s>");
            return false;
        }
        double climbRate = parseDouble(parts, 2, Double.NaN);
        if (Double.isNaN(climbRate) || climbRate < -100.0 || climbRate > 100.0) {
            System.out.println("climb rate must be in [-100,100] m/s.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.flightModelEnabled = true;
            entity.climbRateCommandMps = climbRate;
        }
        System.out.printf("Applied climb_rate=%.1f m/s to %d entity(s).%n", climbRate, selected.size());
        return false;
    }

    private boolean handleFlightPreset(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: flightpreset <all|entity_id> <cruise|intercept|energy|defensive>");
            return false;
        }
        String preset = parts[2].trim().toLowerCase(Locale.ROOT);
        if (!"cruise".equals(preset)
                && !"intercept".equals(preset)
                && !"energy".equals(preset)
                && !"defensive".equals(preset)) {
            System.out.println("invalid flightpreset value.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.flightModelEnabled = true;
            switch (preset) {
                case "cruise":
                    entity.throttleCommand = 0.62;
                    entity.turnRateCommandDegPerS = 0.0;
                    entity.climbRateCommandMps = 0.0;
                    break;
                case "intercept":
                    entity.throttleCommand = 0.88;
                    entity.turnRateCommandDegPerS = 5.0;
                    entity.climbRateCommandMps = 8.0;
                    break;
                case "energy":
                    entity.throttleCommand = 1.0;
                    entity.turnRateCommandDegPerS = 0.0;
                    entity.climbRateCommandMps = 15.0;
                    break;
                case "defensive":
                    entity.throttleCommand = 0.84;
                    entity.turnRateCommandDegPerS = 18.0;
                    entity.climbRateCommandMps = 6.0;
                    break;
                default:
                    break;
            }
        }
        System.out.printf("Applied flightpreset=%s to %d entity(s).%n", preset, selected.size());
        return false;
    }

    private boolean handleJammer(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: jammer <all|entity_id> <on|off>");
            return false;
        }
        Boolean on = parseOnOff(parts[2]);
        if (on == null) {
            System.out.println("jammer state must be on/off.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.emission.jammerTransmitting = on;
            if (!on) {
                entity.ew.jamMode = JamMode.NONE;
            } else if (entity.ew.jamMode == JamMode.NONE) {
                entity.ew.jamMode = JamMode.ESCORT;
            }
        }
        System.out.printf("Applied jammer=%s to %d entity(s).%n", on ? "on" : "off", selected.size());
        return false;
    }

    private boolean handleJamMode(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: jammode <all|entity_id> <none|spot|barrage|sweep|escort|standoff|follower>");
            return false;
        }
        JamMode mode;
        try {
            mode = JamMode.valueOf(parts[2].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            System.out.println("invalid jammode value.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.ew.jamMode = mode;
            entity.emission.jammerTransmitting = mode != JamMode.NONE;
        }
        System.out.printf("Applied jammode=%s to %d entity(s).%n", mode, selected.size());
        return false;
    }

    private boolean handleEmcon(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: emcon <all|entity_id> <off|reduced|silent>");
            return false;
        }
        String raw = parts[2].toLowerCase(Locale.ROOT);
        EmconState emcon;
        switch (raw) {
            case "off":
                emcon = EmconState.EMCON_OFF;
                break;
            case "reduced":
                emcon = EmconState.EMCON_REDUCED;
                break;
            case "silent":
                emcon = EmconState.EMCON_SILENT;
                break;
            default:
                System.out.println("invalid emcon value.");
                return false;
        }

        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.ew.emconState = emcon;
            if (emcon == EmconState.EMCON_SILENT) {
                entity.emission.radarEmitting = false;
            }
        }
        System.out.printf("Applied emcon=%s to %d entity(s).%n", emcon, selected.size());
        return false;
    }

    private boolean handleCommitAbort(String[] parts, boolean commit) {
        if (parts.length < 3) {
            System.out.println(commit
                    ? "Usage: commit <all|entity_id> <0.0-1.0>"
                    : "Usage: abort <all|entity_id> <0.0-1.0>");
            return false;
        }
        double value;
        try {
            value = Double.parseDouble(parts[2]);
        } catch (NumberFormatException ex) {
            System.out.println("threshold must be numeric.");
            return false;
        }
        if (value < 0.0 || value > 1.0) {
            System.out.println("threshold must be in [0,1].");
            return false;
        }

        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            if (commit) {
                entity.doctrine.commitThreshold = value;
            } else {
                entity.doctrine.abortThreshold = value;
            }
        }
        System.out.printf(
                "Applied %s threshold=%.2f to %d entity(s).%n",
                commit ? "commit" : "abort", value, selected.size());
        return false;
    }

    private boolean handleEwProfile(String[] parts) {
        if (parts.length < 3) {
            System.out.println(
                    "Usage: ewprofile <all|entity_id> <auto|balanced|aggressive_spectrum|stealth_emcon|deceptive_net_attack|hardened_recovery>");
            return false;
        }
        String profile = parts[2].trim().toUpperCase(Locale.ROOT).replace('-', '_');
        if (!"AUTO".equals(profile)
                && !"BALANCED".equals(profile)
                && !"AGGRESSIVE_SPECTRUM".equals(profile)
                && !"STEALTH_EMCON".equals(profile)
                && !"DECEPTIVE_NET_ATTACK".equals(profile)
                && !"HARDENED_RECOVERY".equals(profile)) {
            System.out.println("invalid ewprofile value.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.doctrine.ewProfileManual = profile.toLowerCase(Locale.ROOT);
        }
        System.out.printf("Applied ewprofile=%s to %d entity(s).%n", profile.toLowerCase(Locale.ROOT), selected.size());
        return false;
    }

    private boolean handleEwRoe(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: ewroe <all|entity_id> <auto|defensive|balanced|offensive>");
            return false;
        }
        String roe = parts[2].trim().toUpperCase(Locale.ROOT).replace('-', '_');
        if (!"AUTO".equals(roe)
                && !"DEFENSIVE".equals(roe)
                && !"BALANCED".equals(roe)
                && !"OFFENSIVE".equals(roe)) {
            System.out.println("invalid ewroe value.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.doctrine.ewRoeManual = roe.toLowerCase(Locale.ROOT);
        }
        System.out.printf("Applied ewroe=%s to %d entity(s).%n", roe.toLowerCase(Locale.ROOT), selected.size());
        return false;
    }

    private boolean handleEccm(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: eccm <all|entity_id> <auto|off|agile_filter|burn_through|network_harden>");
            return false;
        }
        String mode = parts[2].trim().toUpperCase(Locale.ROOT).replace('-', '_');
        if (!"AUTO".equals(mode)
                && !"OFF".equals(mode)
                && !"AGILE_FILTER".equals(mode)
                && !"BURN_THROUGH".equals(mode)
                && !"NETWORK_HARDEN".equals(mode)) {
            System.out.println("invalid eccm value.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.ew.eccmManual = mode.toLowerCase(Locale.ROOT);
        }
        System.out.printf("Applied eccm=%s to %d entity(s).%n", mode.toLowerCase(Locale.ROOT), selected.size());
        return false;
    }

    private boolean handleEwRole(String[] parts) {
        if (parts.length < 3) {
            System.out.println("Usage: ewrole <all|entity_id> <auto|support|esm_scout|jammer_escort|deception_node|net_attack|shooter>");
            return false;
        }
        String role = parts[2].trim().toUpperCase(Locale.ROOT).replace('-', '_');
        if (!"AUTO".equals(role)
                && !"SUPPORT".equals(role)
                && !"ESM_SCOUT".equals(role)
                && !"JAMMER_ESCORT".equals(role)
                && !"DECEPTION_NODE".equals(role)
                && !"NET_ATTACK".equals(role)
                && !"SHOOTER".equals(role)) {
            System.out.println("invalid ewrole value.");
            return false;
        }
        List<Entity> selected = selectControlledEntities(parts[1]);
        if (selected.isEmpty()) {
            return false;
        }
        for (Entity entity : selected) {
            entity.ew.coopRoleManual = role.toLowerCase(Locale.ROOT);
        }
        System.out.printf("Applied ewrole=%s to %d entity(s).%n", role.toLowerCase(Locale.ROOT), selected.size());
        return false;
    }

    private boolean handleEwDiag(String[] parts) {
        String side = playerSide;
        int events = Math.max(6, recentEventsLimit);
        if (parts.length >= 2) {
            Integer maybeEvents = tryParseInt(parts[1]);
            if (maybeEvents != null) {
                events = Math.max(1, maybeEvents);
            } else {
                side = parts[1];
            }
        }
        if (parts.length >= 3) {
            events = Math.max(1, parseInt(parts, 2, events));
        }

        if ("all".equalsIgnoreCase(side)) {
            List<String> sides = allSides();
            for (int i = 0; i < sides.size(); i++) {
                if (i > 0) {
                    System.out.println();
                }
                System.out.print(EwDiagnosticsView.render(state, sides.get(i), events));
            }
            return false;
        }
        System.out.print(EwDiagnosticsView.render(state, side, events));
        return false;
    }

    private List<Entity> selectControlledEntities(String selector) {
        List<Entity> controlled = controlledEntities(true);
        if ("all".equalsIgnoreCase(selector)) {
            List<Entity> alive = new ArrayList<>();
            for (Entity entity : controlled) {
                if (entity.alive) {
                    alive.add(entity);
                }
            }
            if (alive.isEmpty()) {
                System.out.println("No alive controllable entities.");
            }
            return alive;
        }
        for (Entity entity : controlled) {
            if (entity.entityId.equalsIgnoreCase(selector)) {
                if (!entity.alive) {
                    System.out.printf("Entity %s is destroyed.%n", entity.entityId);
                    return List.of();
                }
                return List.of(entity);
            }
        }
        System.out.printf("Entity `%s` is not controllable by side %s.%n", selector, playerSide);
        return List.of();
    }

    private List<Entity> controlledEntities(boolean includeDead) {
        List<Entity> entities = new ArrayList<>();
        for (Entity entity : state.entities.values()) {
            if (!entity.sideId.equals(playerSide)) {
                continue;
            }
            if (!includeDead && !entity.alive) {
                continue;
            }
            entities.add(entity);
        }
        entities.sort(Comparator.comparing(e -> e.entityId));
        return entities;
    }

    private void advanceTurns(int turns) {
        int safeTurns = Math.max(1, turns);
        for (int t = 0; t < safeTurns; t++) {
            if (evaluateOutcome() != MissionOutcome.IN_PROGRESS) {
                break;
            }
            for (int i = 0; i < ticksPerTurn; i++) {
                if (evaluateOutcome() != MissionOutcome.IN_PROGRESS) {
                    break;
                }
                engine.step();
            }
        }
        printNewEvents(recentEventsLimit);
        printStatus();
    }

    private void autoAdvance(int maxTurns) {
        int turns = Math.max(1, maxTurns);
        for (int i = 0; i < turns; i++) {
            if (evaluateOutcome() != MissionOutcome.IN_PROGRESS) {
                break;
            }
            for (int t = 0; t < ticksPerTurn; t++) {
                if (evaluateOutcome() != MissionOutcome.IN_PROGRESS) {
                    break;
                }
                engine.step();
            }
        }
        printNewEvents(recentEventsLimit);
        printStatus();
    }

    private MissionOutcome evaluateOutcome() {
        MissionScoring.MissionScore score = currentMissionScore();
        int friendlyAlive = score.friendlyAlive();
        int enemyAlive = score.enemyAlive();
        if (enemyAlive <= 0) {
            return MissionOutcome.VICTORY;
        }
        if (friendlyAlive <= 0) {
            return MissionOutcome.DEFEAT;
        }
        if (state.simulationTimeS < missionDurationS) {
            return MissionOutcome.IN_PROGRESS;
        }
        if (score.totalScore() >= score.victoryThreshold()) {
            return MissionOutcome.VICTORY;
        }
        if (score.totalScore() <= score.defeatThreshold()) {
            return MissionOutcome.DEFEAT;
        }
        return MissionOutcome.DRAW;
    }

    private MissionScoring.MissionScore currentMissionScore() {
        return MissionScoring.evaluate(
                state,
                playerSide,
                initialFriendlyAlive,
                initialEnemyAlive,
                missionDurationS,
                scenarioName);
    }

    private int aliveCountForSide(String side) {
        int count = 0;
        for (Entity entity : state.entities.values()) {
            if (entity.alive && entity.sideId.equals(side)) {
                count++;
            }
        }
        return count;
    }

    private int aliveCountEnemy(String side) {
        int count = 0;
        for (Entity entity : state.entities.values()) {
            if (entity.alive && !entity.sideId.equals(side)) {
                count++;
            }
        }
        return count;
    }

    private int countTracksForSide(String side, boolean fireControlOnly) {
        int count = 0;
        for (Entity entity : state.entities.values()) {
            if (!entity.alive || !entity.sideId.equals(side)) {
                continue;
            }
            for (Track track : entity.trackManager.tracksByTarget.values()) {
                if (fireControlOnly && track.state != TrackState.FIRE_CONTROL_TRACK) {
                    continue;
                }
                count++;
            }
        }
        return count;
    }

    private LocalSuperioritySnapshot latestSuperiority(String side) {
        for (int i = state.superiority.size() - 1; i >= 0; i--) {
            LocalSuperioritySnapshot snapshot = state.superiority.get(i);
            if (snapshot.sideId.equals(side)) {
                return snapshot;
            }
        }
        return null;
    }

    private double averageNetworkTrust(String side) {
        double sum = 0.0;
        int count = 0;
        for (Entity entity : state.entities.values()) {
            if (!entity.alive || !entity.sideId.equals(side) || entity.network == null) {
                continue;
            }
            sum += entity.network.trustIntegrity;
            count += 1;
        }
        return count == 0 ? 1.0 : sum / count;
    }

    private double averageNetworkProbeSuspicion(String side) {
        double sum = 0.0;
        int count = 0;
        for (Entity entity : state.entities.values()) {
            if (!entity.alive || !entity.sideId.equals(side) || entity.network == null) {
                continue;
            }
            sum += entity.network.probeSuspicion;
            count += 1;
        }
        return count == 0 ? 0.0 : sum / count;
    }

    private void printStatus() {
        MissionScoring.MissionScore score = currentMissionScore();
        int friendlyAlive = score.friendlyAlive();
        int enemyAlive = score.enemyAlive();
        int totalTracks = countTracksForSide(playerSide, false);
        int fcTracks = countTracksForSide(playerSide, true);
        LocalSuperioritySnapshot sup = latestSuperiority(playerSide);
        double avgTrust = averageNetworkTrust(playerSide);
        double avgProbe = averageNetworkProbeSuspicion(playerSide);

        System.out.println("------------------------------------------------------------");
        System.out.printf(
                "time: %.1fs / %.1fs | friendly alive: %d | enemy alive: %d%n",
                state.simulationTimeS, missionDurationS, friendlyAlive, enemyAlive);
        System.out.printf(
                "mission_score: %.3f | victory>=%.2f defeat<=%.2f | preset=%s%n",
                score.totalScore(), score.victoryThreshold(), score.defeatThreshold(), score.presetName());
        if (sup != null) {
            System.out.printf(
                    "picture: tracks=%d fc_tracks=%d | readiness=%.3f info=%.3f spectrum=%.3f%n",
                    totalTracks,
                    fcTracks,
                    sup.engagementReadiness,
                    sup.localInfoAdvantage,
                    sup.localSpectrumAdvantage);
        } else {
            System.out.printf("picture: tracks=%d fc_tracks=%d%n", totalTracks, fcTracks);
        }
        System.out.printf("network: trust=%.3f probe=%.3f%n", avgTrust, avgProbe);
        printObjectiveBrief(score);
        printTrackPictureDetail();

        System.out.printf(
                "%-14s %-8s %-18s %-10s %-6s %-6s %-11s %-8s %-8s %-6s %-6s %-6s %-6s %-7s %-7s %-7s %-8s %-8s %-6s %-7s %-6s %-6s %-6s %-7s %-6s %-6s %-6s %-6s %-6s %-6s %-6s%n",
                "entity",
                "alive",
                "radar",
                "emcon",
                "trust",
                "probe",
                "stage",
                "jammer",
                "msl",
                "flight",
                "yaw",
                "pit",
                "rol",
                "thr",
                "thrA",
                "turnC",
                "turnA",
                "climb",
                "env",
                "bank",
                "mach",
                "stall",
                "nz",
                "sep",
                "rho",
                "mgf",
                "aoa",
                "beta",
                "ail",
                "ele",
                "rud");
        for (Entity entity : controlledEntities(true)) {
            String radar = entity.radarSensor == null
                    ? "N/A"
                    : (entity.emission.radarEmitting ? ("ON/" + entity.radarSensor.mode) : "OFF");
            String jammer = entity.emission.jammerTransmitting ? ("ON/" + entity.ew.jamMode) : "OFF";
            String trust = entity.network == null ? "N/A" : String.format("%.2f", entity.network.trustIntegrity);
            String probe = entity.network == null ? "N/A" : String.format("%.2f", entity.network.probeSuspicion);
            String stage = entity.network == null ? "N/A" : entity.network.intrusionStage;
            String profile = entity.doctrine == null ? "NA" : entity.doctrine.ewProfileCurrent;
            if (profile.length() > 3) {
                profile = profile.substring(0, 3);
            }
            String roe = entity.doctrine == null ? "NA" : entity.doctrine.ewRoeCurrent;
            if (roe.length() > 3) {
                roe = roe.substring(0, 3);
            }
            String eccm = entity.ew == null ? "NA" : entity.ew.eccmCurrent.name();
            if (eccm.length() > 3) {
                eccm = eccm.substring(0, 3);
            }
            String role = entity.ew == null ? "NA" : entity.ew.coopRoleCurrent.name();
            if (role.length() > 3) {
                role = role.substring(0, 3);
            }
            stage = stage + "/" + profile + "/" + roe + "/" + eccm + "/" + role;
            int missiles = entity.weapon == null ? 0 : entity.weapon.missilesAvailable;
            System.out.printf(
                    "%-14s %-8s %-18s %-10s %-6s %-6s %-11s %-8s %-8d %-6s %-6.0f %-6.0f %-6.0f %-7.2f %-7.2f %-7.1f %-8.1f %-8.1f %-6.2f %-7.1f %-6.2f %-6.2f %-6.2f %-7.2f %-6.2f %-6.2f %-6.1f %-6.1f %-6.2f %-6.2f %-6.2f%n",
                    entity.entityId,
                    entity.alive ? "YES" : "NO",
                    radar,
                    entity.ew.emconState,
                    trust,
                    probe,
                    stage,
                    jammer,
                    missiles,
                    entity.flightModelEnabled ? "ON" : "OFF",
                    entity.transform.yawDeg,
                    entity.transform.pitchDeg,
                    entity.transform.rollDeg,
                    entity.throttleCommand,
                    entity.lastThrottleActual,
                    entity.turnRateCommandDegPerS,
                    entity.lastActualTurnRateDegPerS,
                    entity.climbRateCommandMps,
                    entity.lastTurnEnvelope,
                    entity.lastBankAngleDeg,
                    entity.lastMach,
                    entity.lastStallFactor,
                    entity.lastNormalLoadG,
                    entity.lastSpecificExcessAccelMps2,
                    entity.lastAirDensityRatio,
                    entity.lastMachGAuthority,
                    entity.lastAngleOfAttackDeg,
                    entity.lastSideslipDeg,
                    entity.lastAileronCommand,
                    entity.lastElevatorCommand,
                    entity.lastRudderCommand);
        }
    }

    private void printObjectiveBrief(MissionScoring.MissionScore score) {
        StringBuilder sb = new StringBuilder("objectives: ");
        for (int i = 0; i < score.objectives().size(); i++) {
            MissionScoring.ObjectiveProgress objective = score.objectives().get(i);
            if (i > 0) {
                sb.append(" | ");
            }
            sb.append(objective.key())
                    .append("=")
                    .append(String.format("%.2f", objective.value()))
                    .append("/")
                    .append(String.format("%.2f", objective.target()))
                    .append(objective.met() ? "(ok)" : "(low)");
        }
        System.out.println(sb);
    }

    private void printTrackPictureDetail() {
        List<Track> tracks = new ArrayList<>();
        for (Entity entity : state.entities.values()) {
            if (!entity.alive || !entity.sideId.equals(playerSide)) {
                continue;
            }
            tracks.addAll(entity.trackManager.tracksByTarget.values());
        }
        tracks.sort((a, b) -> {
            int fc = Double.compare(b.fireControlQuality, a.fireControlQuality);
            if (fc != 0) {
                return fc;
            }
            return Double.compare(a.staleness, b.staleness);
        });
        if (tracks.isEmpty()) {
            return;
        }
        int shown = Math.min(3, tracks.size());
        StringBuilder sb = new StringBuilder("top_tracks: ");
        for (int i = 0; i < shown; i++) {
            Track t = tracks.get(i);
            if (i > 0) {
                sb.append(" | ");
            }
            sb.append(t.targetEntityId)
                    .append(" q=")
                    .append(String.format("%.2f", t.trackQuality))
                    .append(" fc=")
                    .append(String.format("%.2f", t.fireControlQuality))
                    .append(" stale=")
                    .append(String.format("%.2f", t.staleness))
                    .append(" sigma=")
                    .append(String.format("%.0f", t.positionSigmaM))
                    .append(" src=")
                    .append(TrackDebugView.sourceSummary(t.sourceTypes));
        }
        System.out.println(sb);
    }

    private void printObjectivesDetailed() {
        MissionScoring.MissionScore score = currentMissionScore();
        System.out.printf(
                "mission objectives | preset=%s | total=%.3f | victory>=%.2f defeat<=%.2f%n",
                score.presetName(), score.totalScore(), score.victoryThreshold(), score.defeatThreshold());
        System.out.printf("%-18s %-8s %-8s %-8s %-8s %-8s%n", "objective", "value", "target", "norm", "weight", "score");
        for (MissionScoring.ObjectiveProgress objective : score.objectives()) {
            System.out.printf(
                    "%-18s %-8.3f %-8.3f %-8.3f %-8.2f %-8.3f%n",
                    objective.label(),
                    objective.value(),
                    objective.target(),
                    objective.normalized(),
                    objective.weight(),
                    objective.contribution());
        }
    }

    private void printRecentEvents(int count) {
        int n = Math.max(1, count);
        int start = Math.max(0, state.eventLog.size() - n);
        if (start >= state.eventLog.size()) {
            System.out.println("No events.");
            return;
        }
        System.out.println("events:");
        for (int i = start; i < state.eventLog.size(); i++) {
            System.out.println(formatEvent(state.eventLog.get(i)));
        }
    }

    private void printEventTimeline(int count, String category) {
        int n = Math.max(1, count);
        System.out.print(EventTimelineView.render(state.eventLog, n, category));
    }

    private void printNewEvents(int maxLines) {
        int size = state.eventLog.size();
        if (size <= eventCursor) {
            return;
        }
        int start = eventCursor;
        int limit = Math.max(1, maxLines);
        int totalNew = size - start;
        if (totalNew > limit) {
            start = size - limit;
            System.out.printf("new events: showing latest %d/%d%n", limit, totalNew);
        } else {
            System.out.println("new events:");
        }
        for (int i = start; i < size; i++) {
            System.out.println(formatEvent(state.eventLog.get(i)));
        }
        eventCursor = size;
    }

    private String formatEvent(EventLogRecord e) {
        return String.format(
                "%6.2fs %-20s actor=%s track=%s details=%s",
                e.timestampS, e.eventType, e.actorEntityId, e.relatedTrackId, e.details);
    }

    private void printMissionOutcome(MissionOutcome outcome) {
        MissionScoring.MissionScore score = currentMissionScore();
        long hits = state.missiles.stream().filter(m -> "hit".equals(m.result)).count();
        long misses = state.missiles.stream().filter(m -> "miss".equals(m.result)).count();

        System.out.println("============================================================");
        System.out.printf("MISSION %s at t=%.1fs%n", outcome, state.simulationTimeS);
        System.out.printf(
                "scoreboard: enemy_killed=%d friendly_lost=%d | missile_hit=%d miss=%d | mission_score=%.3f%n",
                score.enemyKilled(), score.friendlyLost(), hits, misses, score.totalScore());
        printObjectivesDetailed();
        System.out.println(SimulationEngine.summarizeState(state));
    }

    private void printControllableEntities() {
        List<Entity> entities = controlledEntities(true);
        System.out.printf("controllable side=%s entities=%d%n", playerSide, entities.size());
        for (Entity entity : entities) {
            System.out.printf("- %s (%s)%n", entity.entityId, entity.alive ? "alive" : "destroyed");
        }
    }

    private static int parseInt(String[] parts, int index, int fallback) {
        if (index >= parts.length) {
            return fallback;
        }
        try {
            return Integer.parseInt(parts[index]);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static Integer tryParseInt(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static double parseDouble(String[] parts, int index, double fallback) {
        if (index >= parts.length) {
            return fallback;
        }
        try {
            return Double.parseDouble(parts[index]);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static Boolean parseOnOff(String raw) {
        if ("on".equalsIgnoreCase(raw)) {
            return Boolean.TRUE;
        }
        if ("off".equalsIgnoreCase(raw)) {
            return Boolean.FALSE;
        }
        return null;
    }

    private void printHelp() {
        System.out.println("Commands:");
        System.out.println("- help");
        System.out.println("- status");
        System.out.println("- hud");
        System.out.println("- brief");
        System.out.println("- map [range_km]");
        System.out.println("- objective");
        System.out.println("- score");
        System.out.println("- list");
        System.out.println("- step [turns]");
        System.out.println("- auto [max_turns]");
        System.out.println("- events [n]");
        System.out.println("- ewdiag [all|side] [events_n]");
        System.out.println("- timeline [n] [all|ew|network|track|weapon]");
        System.out.println("- radar <all|entity_id> <on|off>");
        System.out.println("- radarmode <all|entity_id> <search|track|tws>");
        System.out.println("- datalink <all|entity_id> <on|off>");
        System.out.println("- flight <all|entity_id> <on|off>");
        System.out.println("- throttle <all|entity_id> <0.0-1.0>");
        System.out.println("- turn <all|entity_id> <-60..60 deg/s>");
        System.out.println("- climb <all|entity_id> <-100..100 m/s>");
        System.out.println("- flightpreset <all|entity_id> <cruise|intercept|energy|defensive>");
        System.out.println("- jammer <all|entity_id> <on|off>");
        System.out.println("- jammode <all|entity_id> <none|spot|barrage|sweep|escort|standoff|follower>");
        System.out.println("- emcon <all|entity_id> <off|reduced|silent>");
        System.out.println("- commit <all|entity_id> <0.0-1.0>");
        System.out.println("- abort <all|entity_id> <0.0-1.0>");
        System.out.println("- ewprofile <all|entity_id> <auto|balanced|aggressive_spectrum|stealth_emcon|deceptive_net_attack|hardened_recovery>");
        System.out.println("- ewroe <all|entity_id> <auto|defensive|balanced|offensive>");
        System.out.println("- eccm <all|entity_id> <auto|off|agile_filter|burn_through|network_harden>");
        System.out.println("- ewrole <all|entity_id> <auto|support|esm_scout|jammer_escort|deception_node|net_attack|shooter>");
        System.out.println("- quit");
    }

    private void printScenarioBriefing() {
        Scenarios.ScenarioMeta meta = Scenarios.metadata(scenarioName);
        if (meta == null) {
            System.out.printf("brief: scenario=%s (no catalog metadata)%n", scenarioName);
            return;
        }
        System.out.printf(
                "brief | %s / %s | side=%s | diff=%d/5 | default=%.0fs | tags=%s%n",
                meta.titleEn,
                meta.titleZh,
                meta.recommendedSide,
                meta.difficulty,
                meta.defaultDurationS,
                String.join(",", meta.tags));
        System.out.println("brief_en: " + meta.briefEn);
        System.out.println("brief_zh: " + meta.briefZh);
    }
}
