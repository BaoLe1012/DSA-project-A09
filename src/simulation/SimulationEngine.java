package simulation;

import algorithm.AStarSearch;
import algorithm.DijkstraSearch;
import algorithm.PathfindingStrategy;
import model.Agent;
import model.GridMap;
import model.SearchResult;
import model.Terrain;

import java.awt.Point;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Coordinates reactive NPC navigation in both Single-NPC Inspector mode
 * and Multi-NPC Swarm mode (20-100 agents with changing goals, moving obstacles,
 * controllable query batching, and strict per-frame compute budget tracking).
 */
public class SimulationEngine {

    public enum Mode {
        SINGLE_NPC,
        MULTI_SWARM
    }

    public static class MovingObstacle {
        public int row, col;
        public int dRow, dCol;

        public MovingObstacle(int row, int col, int dRow, int dCol) {
            this.row = row;
            this.col = col;
            this.dRow = dRow;
            this.dCol = dCol;
        }
    }

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final GridMap map;
    private final AStarSearch aStar = new AStarSearch();
    private final DijkstraSearch dijkstra = new DijkstraSearch();

    private Mode mode = Mode.SINGLE_NPC;
    private boolean useAStar = true;
    private boolean verifyWithOracle = true;
    private boolean autoChangingGoals = true;
    private boolean movingObstaclesEnabled = false;

    private int swarmSize = 35;
    private int maxQueriesPerFrame = 25;
    private double frameBudgetMs = 16.0;
    private boolean stopBatchOnBudgetExceed = false; // Process controllable batch and report budget overrun

    private final List<Agent> agents = new ArrayList<>();
    private final Deque<Agent> replanQueue = new ArrayDeque<>();
    private final Set<Integer> queuedAgentIds = new HashSet<>();
    private final List<MovingObstacle> movingObstacles = new ArrayList<>();
    private final Random rng = new Random(42);

    private Agent selectedAgent = null;
    private SearchResult lastPrimaryResult = new SearchResult();
    private SearchResult lastOracleResult = new SearchResult();
    private String pathStatusBadge = "OPTIMAL"; // OPTIMAL, REROUTED, NO PATH, REACHED, SWARM

    // Telemetry & Live Evidence
    private long tickCount = 0;
    private double lastFrameComputeMs = 0.0;
    private int queriesProcessedLastFrame = 0;
    private int cellsExpandedLastFrame = 0;
    private boolean budgetExceededLastFrame = false;
    private int budgetExceededTotalFrames = 0;
    private int totalReplansTriggered = 0;
    private double peakRamMb = 0.0;

    private final Deque<Double> recentQueryTimesMs = new ArrayDeque<>();
    private final Deque<Double> recentFrameTimesMs = new ArrayDeque<>();
    private final Deque<String> traceLog = new ArrayDeque<>();

    public SimulationEngine(GridMap map) {
        this.map = map;
        initSingleAgent(true);
    }

    public GridMap getMap() { return map; }
    public Mode getMode() { return mode; }
    public List<Agent> getAgents() { return agents; }
    public Agent getSelectedAgent() { return selectedAgent; }
    public void setSelectedAgent(Agent agent) { this.selectedAgent = agent; }

    public boolean isUseAStar() { return useAStar; }
    public void setUseAStar(boolean useAStar) {
        this.useAStar = useAStar;
        logEvent("Switched active solver to " + getActiveStrategy().getName());
        recomputeAllNow();
    }

    public boolean isAllowDiagonal() { return aStar.isAllowDiagonal(); }
    public void setAllowDiagonal(boolean allow) {
        aStar.setAllowDiagonal(allow);
        dijkstra.setAllowDiagonal(allow);
        logEvent("Motion model: " + (allow ? "8-Direction (Diagonal enabled)" : "4-Direction (Cardinal)"));
        recomputeAllNow();
    }

    public boolean isVerifyWithOracle() { return verifyWithOracle; }
    public void setVerifyWithOracle(boolean verify) {
        this.verifyWithOracle = verify;
        if (verify && mode == Mode.SINGLE_NPC) {
            recomputeSingleNpc(false);
        }
    }

    public boolean isAutoChangingGoals() { return autoChangingGoals; }
    public void setAutoChangingGoals(boolean autoChangingGoals) {
        this.autoChangingGoals = autoChangingGoals;
    }

    public boolean isMovingObstaclesEnabled() { return movingObstaclesEnabled; }
    public void setMovingObstaclesEnabled(boolean enabled) {
        this.movingObstaclesEnabled = enabled;
        if (enabled) {
            spawnMovingObstacles();
            logEvent("Dynamic moving obstacles ENABLED (" + movingObstacles.size() + " patrol stones)");
        } else {
            clearMovingObstacles();
            logEvent("Dynamic moving obstacles DISABLED");
        }
    }

    public int getSwarmSize() { return swarmSize; }
    public void setSwarmSize(int size) {
        this.swarmSize = Math.max(1, Math.min(200, size));
        if (mode == Mode.MULTI_SWARM) {
            initSwarmAgents(this.swarmSize);
        }
    }

    public int getMaxQueriesPerFrame() { return maxQueriesPerFrame; }
    public void setMaxQueriesPerFrame(int maxQueriesPerFrame) {
        this.maxQueriesPerFrame = Math.max(1, Math.min(200, maxQueriesPerFrame));
    }

    public double getFrameBudgetMs() { return frameBudgetMs; }
    public void setFrameBudgetMs(double frameBudgetMs) {
        this.frameBudgetMs = Math.max(0.5, frameBudgetMs);
    }

    public boolean isStopBatchOnBudgetExceed() { return stopBatchOnBudgetExceed; }
    public void setStopBatchOnBudgetExceed(boolean stop) {
        this.stopBatchOnBudgetExceed = stop;
    }

    public PathfindingStrategy getActiveStrategy() {
        return useAStar ? aStar : dijkstra;
    }

    public SearchResult getLastPrimaryResult() { return lastPrimaryResult; }
    public SearchResult getLastOracleResult() { return lastOracleResult; }
    public String getPathStatusBadge() { return pathStatusBadge; }

    public long getTickCount() { return tickCount; }
    public double getLastFrameComputeMs() { return lastFrameComputeMs; }
    public int getQueriesProcessedLastFrame() { return queriesProcessedLastFrame; }
    public int getQueriesPendingCount() { return replanQueue.size(); }
    public int getCellsExpandedLastFrame() { return cellsExpandedLastFrame; }
    public boolean isBudgetExceededLastFrame() { return budgetExceededLastFrame; }
    public int getBudgetExceededTotalFrames() { return budgetExceededTotalFrames; }
    public int getTotalReplansTriggered() { return totalReplansTriggered; }
    public List<MovingObstacle> getMovingObstacles() { return movingObstacles; }
    public List<Double> getRecentFrameTimes() { return new ArrayList<>(recentFrameTimesMs); }
    public List<String> getTraceLog() { return new ArrayList<>(traceLog); }

    public void setMode(Mode newMode) {
        if (this.mode == newMode && !agents.isEmpty()) return;
        this.mode = newMode;
        clearMovingObstacles();
        movingObstaclesEnabled = false;
        if (newMode == Mode.SINGLE_NPC) {
            initSingleAgent(true);
            logEvent("Mode: Single-NPC Reactive Inspector");
        } else {
            initSwarmAgents(swarmSize);
            logEvent("Mode: Multi-NPC Swarm (" + swarmSize + " agents, frame budget " + frameBudgetMs + " ms)");
        }
    }

    public void initSingleAgent(boolean resetToMapStart) {
        agents.clear();
        replanQueue.clear();
        queuedAgentIds.clear();
        tickCount = 0;

        Agent hero = new Agent(0, "Josuke", map.startR, map.startC, map.goalR, map.goalC);
        agents.add(hero);
        selectedAgent = hero;
        recomputeSingleNpc(false);
    }

    public void resetNpcToStart() {
        if (mode == Mode.SINGLE_NPC) {
            if (agents.isEmpty()) {
                initSingleAgent(true);
                return;
            }
            Agent hero = agents.get(0);
            hero.setPosition(map.startR, map.startC);
            hero.setGoal(map.goalR, map.goalC);
            hero.totalStepsTaken = 0;
            hero.totalCostSpent = 0;
            hero.replanCount = 0;
            recomputeSingleNpc(false);
            logEvent("Reset NPC to Start (" + map.startC + ", " + map.startR + ")");
        } else {
            initSwarmAgents(swarmSize);
            logEvent("Respawned " + swarmSize + " Swarm NPCs");
        }
    }

    public void initSwarmAgents(int count) {
        agents.clear();
        replanQueue.clear();
        queuedAgentIds.clear();
        tickCount = 0;
        budgetExceededTotalFrames = 0;
        totalReplansTriggered = 0;

        List<Point> walkable = collectWalkableCells();
        if (walkable.size() < 2) {
            pathStatusBadge = "NO PATH";
            return;
        }

        for (int i = 0; i < count; i++) {
            Point s = walkable.get(rng.nextInt(walkable.size()));
            Point g = walkable.get(rng.nextInt(walkable.size()));
            int guard = 0;
            while (g.equals(s) && guard++ < 10) {
                g = walkable.get(rng.nextInt(walkable.size()));
            }
            Agent npc = new Agent(i + 1, String.format("NPC-%02d", i + 1), s.y, s.x, g.y, g.x);
            agents.add(npc);
            enqueueReplan(npc);
        }
        selectedAgent = agents.isEmpty() ? null : agents.get(0);
        pathStatusBadge = "SWARM ACTIVE";
        processReplanBatch();
    }

    private List<Point> collectWalkableCells() {
        List<Point> list = new ArrayList<>();
        for (int r = 0; r < map.rows; r++) {
            for (int c = 0; c < map.cols; c++) {
                if (!map.isBlocked(r, c)) {
                    list.add(new Point(c, r));
                }
            }
        }
        return list;
    }

    public void enqueueReplan(Agent agent) {
        agent.needsReplan = true;
        if (queuedAgentIds.add(agent.id)) {
            replanQueue.addLast(agent);
        }
    }

    /**
     * Called when user edits the map (paints stone/water/grass or moves Start/Goal).
     * Notice that if an NPC is mid-journey, it routes from its CURRENT position,
     * never teleporting back to the initial Start!
     */
    public void onMapEdited(int editedR, int editedC, String editAction) {
        if (mode == Mode.SINGLE_NPC) {
            if (agents.isEmpty()) {
                initSingleAgent(true);
                return;
            }
            Agent hero = agents.get(0);
            hero.goalR = map.goalR;
            hero.goalC = map.goalC;

            // If NPC hasn't moved yet, keep synced with Start marker
            if (hero.totalStepsTaken == 0) {
                hero.setPosition(map.startR, map.startC);
            }
            // If user dropped a stone directly on the NPC's current tile, don't trap inside stone
            if (map.isBlocked(hero.row, hero.col)) {
                map.unblock(hero.row, hero.col);
            }

            boolean midJourney = hero.totalStepsTaken > 0 && !(hero.row == hero.goalR && hero.col == hero.goalC);
            int prevCost = hero.currentPathCost;
            recomputeSingleNpc(midJourney);

            if (editAction != null && !editAction.isEmpty()) {
                if (hero.unreachable) {
                    logEvent(editAction + " -> NO PATH! Goal (" + hero.goalC + "," + hero.goalR + ") is unreachable.");
                } else if (midJourney) {
                    logEvent(String.format("%s -> Rerouted from (%d,%d) | Remaining Cost: %d (was %d) | Expanded: %d",
                            editAction, hero.col, hero.row, hero.currentPathCost, prevCost, lastPrimaryResult.cellsExpanded));
                }
            }
        } else {
            // Multi-NPC Swarm: check which agents had their remaining paths invalidated!
            int affected = 0;
            for (Agent npc : agents) {
                if (editedR < 0 || npc.isRemainingPathBlocked(map)
                        || (editedR >= 0 && isPointOnRemainingPath(npc, editedC, editedR))) {
                    enqueueReplan(npc);
                    affected++;
                }
            }
            if (affected > 0) {
                totalReplansTriggered += affected;
                if (editAction != null && !editAction.isEmpty()) {
                    logEvent(editAction + " -> Queued " + affected + " NPC(s) for reactive replan");
                }
                processReplanBatch();
            }
        }
    }

    private boolean isPointOnRemainingPath(Agent npc, int x, int y) {
        if (npc.path == null) return false;
        for (int i = npc.pathIndex; i < npc.path.size(); i++) {
            Point p = npc.path.get(i);
            if (p.x == x && p.y == y) return true;
        }
        return false;
    }

    public void recomputeAllNow() {
        if (mode == Mode.SINGLE_NPC) {
            recomputeSingleNpc(false);
        } else {
            replanQueue.clear();
            queuedAgentIds.clear();
            for (Agent npc : agents) {
                enqueueReplan(npc);
            }
            processReplanBatch();
        }
    }

    public void recomputeSingleNpc(boolean midNavigationReroute) {
        if (agents.isEmpty()) return;
        Agent hero = agents.get(0);
        hero.goalR = map.goalR;
        hero.goalC = map.goalC;

        long t0 = System.nanoTime();
        SearchResult primary = getActiveStrategy().route(map, hero.row, hero.col, hero.goalR, hero.goalC, true);
        double frameMs = (System.nanoTime() - t0) / 1_000_000.0;

        if (verifyWithOracle || (map.rows * map.cols <= 10_000)) {
            lastOracleResult = dijkstra.route(map, hero.row, hero.col, hero.goalR, hero.goalC, false);
        } else {
            lastOracleResult = new SearchResult();
        }

        hero.applyRoute(primary, midNavigationReroute);
        lastPrimaryResult = primary;
        queriesProcessedLastFrame = 1;
        cellsExpandedLastFrame = primary.cellsExpanded;
        recordQueryTime(primary.timeMs);
        recordFrameTime(frameMs);
        updateRamStats();

        if (!primary.hasPath()) {
            pathStatusBadge = "NO PATH";
        } else if (hero.row == hero.goalR && hero.col == hero.goalC) {
            pathStatusBadge = "GOAL REACHED";
        } else if (midNavigationReroute) {
            pathStatusBadge = "REROUTED";
            totalReplansTriggered++;
        } else {
            pathStatusBadge = "OPTIMAL";
        }
    }

    /**
     * Advances one discrete simulation tick:
     * 1. Moves dynamic obstacles (if enabled) and flags obstructed NPCs.
     * 2. Processes queued pathfinding queries up to maxQueriesPerFrame while measuring frameBudgetMs.
     * 3. Moves each NPC one step along its valid route respecting terrain weights (Grass=1, Water=4).
     */
    public void stepSimulationTick() {
        tickCount++;

        if (movingObstaclesEnabled) {
            advanceMovingObstacles();
        }

        if (mode == Mode.SINGLE_NPC) {
            if (agents.isEmpty()) return;
            Agent hero = agents.get(0);

            if (hero.isRemainingPathBlocked(map)) {
                recomputeSingleNpc(true);
                logEvent(String.format("Obstacle blocked route! Rerouted from (%d,%d) -> Cost: %d",
                        hero.col, hero.row, hero.currentPathCost));
            } else {
                // Idle frame compute
                queriesProcessedLastFrame = 0;
                cellsExpandedLastFrame = 0;
                recordFrameTime(0.02);
            }

            advanceAgentOneTick(hero);
            if (hero.reachedGoal) {
                pathStatusBadge = "GOAL REACHED";
            }
        } else {
            // Multi-NPC Swarm tick
            for (Agent npc : agents) {
                if (npc.isRemainingPathBlocked(map)) {
                    enqueueReplan(npc);
                    totalReplansTriggered++;
                }
            }

            processReplanBatch();

            for (Agent npc : agents) {
                advanceAgentOneTick(npc);
                if (npc.reachedGoal && autoChangingGoals) {
                    assignNewRandomGoal(npc);
                }
            }

            if (selectedAgent != null && selectedAgent.lastSearchResult != null) {
                lastPrimaryResult = selectedAgent.lastSearchResult;
            }
            pathStatusBadge = budgetExceededLastFrame ? "BUDGET EXCEEDED" : "SWARM ACTIVE";
        }
        updateRamStats();
    }

    /**
     * Processes up to maxQueriesPerFrame path queries in a controllable batch
     * and reports whether frameBudgetMs (e.g. 16.0 ms) was exceeded.
     */
    public void processReplanBatch() {
        long batchStart = System.nanoTime();
        int processed = 0;
        int expandedSum = 0;
        boolean exceeded = false;
        boolean recordVisuals = (map.rows * map.cols <= 6400); // Keep swarm trace crisp on grids up to 80x80

        while (!replanQueue.isEmpty() && processed < maxQueriesPerFrame) {
            double elapsedSoFar = (System.nanoTime() - batchStart) / 1_000_000.0;
            if (stopBatchOnBudgetExceed && elapsedSoFar >= frameBudgetMs && processed > 0) {
                exceeded = true;
                break;
            }

            Agent npc = replanQueue.pollFirst();
            queuedAgentIds.remove(npc.id);

            boolean collectTrace = recordVisuals && (npc == selectedAgent || agents.size() <= 30);
            SearchResult res = getActiveStrategy().route(
                    map, npc.row, npc.col, npc.goalR, npc.goalC, collectTrace);

            boolean midRoute = npc.totalStepsTaken > 0;
            npc.applyRoute(res, midRoute);

            processed++;
            expandedSum += res.cellsExpanded;
            recordQueryTime(res.timeMs);

            if (npc == selectedAgent) {
                lastPrimaryResult = res;
            }
        }

        double totalBatchMs = (System.nanoTime() - batchStart) / 1_000_000.0;
        if (totalBatchMs > frameBudgetMs) {
            exceeded = true;
        }

        this.queriesProcessedLastFrame = processed;
        this.cellsExpandedLastFrame = expandedSum;
        this.budgetExceededLastFrame = exceeded;
        if (exceeded) {
            this.budgetExceededTotalFrames++;
            logEvent(String.format("⚠ Frame budget exceeded: %.2f ms > %.1f ms (%d queries, %d remaining in queue)",
                    totalBatchMs, frameBudgetMs, processed, replanQueue.size()));
        }
        recordFrameTime(totalBatchMs);
    }

    private void advanceAgentOneTick(Agent agent) {
        if (agent.unreachable || agent.needsReplan) return;
        if (agent.row == agent.goalR && agent.col == agent.goalC) {
            agent.reachedGoal = true;
            return;
        }
        if (agent.path == null || agent.path.isEmpty()) return;

        // Align pathIndex with current cell if needed
        if (agent.pathIndex < agent.path.size()) {
            Point curr = agent.path.get(agent.pathIndex);
            if (curr.x == agent.col && curr.y == agent.row) {
                agent.pathIndex++;
            }
        }
        if (agent.pathIndex >= agent.path.size()) {
            agent.reachedGoal = (agent.row == agent.goalR && agent.col == agent.goalC);
            return;
        }

        Point next = agent.path.get(agent.pathIndex);
        if (map.isBlocked(next.y, next.x)) {
            if (mode == Mode.SINGLE_NPC) {
                recomputeSingleNpc(true);
            } else {
                enqueueReplan(agent);
            }
            return;
        }

        // Respect terrain movement cost (Grass=1 moves every tick, Water=4 takes 4 ticks)
        int stepCost = Math.max(1, map.getCost(next.y, next.x));
        agent.moveCooldown += 1.0;
        if (agent.moveCooldown < stepCost) {
            return;
        }
        agent.moveCooldown = 0.0;

        agent.row = next.y;
        agent.col = next.x;
        agent.pathIndex++;
        agent.totalStepsTaken++;
        agent.totalCostSpent += stepCost;

        if (agent.row == agent.goalR && agent.col == agent.goalC) {
            agent.reachedGoal = true;
            agent.goalsCompleted++;
            if (mode == Mode.SINGLE_NPC) {
                logEvent(String.format("Goal (%d,%d) reached! Total steps: %d | Total terrain cost: %d",
                        agent.col, agent.row, agent.totalStepsTaken, agent.totalCostSpent));
            }
        }
    }

    private void assignNewRandomGoal(Agent npc) {
        for (int attempt = 0; attempt < 25; attempt++) {
            int gr = rng.nextInt(map.rows);
            int gc = rng.nextInt(map.cols);
            if (!map.isBlocked(gr, gc) && !(gr == npc.row && gc == npc.col)) {
                npc.setGoal(gr, gc);
                enqueueReplan(npc);
                return;
            }
        }
    }

    private void spawnMovingObstacles() {
        clearMovingObstacles();
        int count = Math.max(3, Math.min(25, (map.rows * map.cols) / 80));
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int attempts = 0;
        while (movingObstacles.size() < count && attempts++ < count * 20) {
            int r = rng.nextInt(map.rows);
            int c = rng.nextInt(map.cols);
            if (map.get(r, c) != Terrain.GRASS) continue;
            if ((r == map.startR && c == map.startC) || (r == map.goalR && c == map.goalC)) continue;
            if (isOccupiedByAgentOrGoal(r, c)) continue;

            int[] d = dirs[rng.nextInt(dirs.length)];
            map.block(r, c);
            movingObstacles.add(new MovingObstacle(r, c, d[0], d[1]));
        }
        onMapEdited(-1, -1, "Spawned dynamic patrol obstacles");
    }

    private void clearMovingObstacles() {
        for (MovingObstacle mo : movingObstacles) {
            map.unblock(mo.row, mo.col);
        }
        movingObstacles.clear();
    }

    private void advanceMovingObstacles() {
        if (tickCount % 2 != 0) return; // Shift every 2 ticks for readable reactive visual motion
        boolean anyMoved = false;
        for (MovingObstacle mo : movingObstacles) {
            int nr = mo.row + mo.dRow;
            int nc = mo.col + mo.dCol;
            if (!map.inBounds(nr, nc)
                    || map.get(nr, nc) != Terrain.GRASS
                    || (nr == map.startR && nc == map.startC)
                    || (nr == map.goalR && nc == map.goalC)
                    || isOccupiedByAgentOrGoal(nr, nc)) {
                mo.dRow = -mo.dRow;
                mo.dCol = -mo.dCol;
                continue;
            }
            map.unblock(mo.row, mo.col);
            mo.row = nr;
            mo.col = nc;
            map.block(mo.row, mo.col);
            anyMoved = true;
        }
        if (anyMoved && mode == Mode.SINGLE_NPC && !agents.isEmpty()) {
            Agent hero = agents.get(0);
            if (hero.isRemainingPathBlocked(map)) {
                recomputeSingleNpc(true);
                logEvent("Moving obstacle crossed route -> Josuke reactively rerouted!");
            }
        }
    }

    private boolean isOccupiedByAgentOrGoal(int r, int c) {
        for (Agent a : agents) {
            if ((a.row == r && a.col == c) || (a.goalR == r && a.goalC == c)) return true;
        }
        return false;
    }

    public void updateSmoothAnimations(double alpha) {
        for (Agent a : agents) {
            a.updateVisualInterpolation(alpha);
        }
    }

    private void recordQueryTime(double ms) {
        recentQueryTimesMs.addLast(ms);
        while (recentQueryTimesMs.size() > 200) {
            recentQueryTimesMs.pollFirst();
        }
    }

    private void recordFrameTime(double ms) {
        this.lastFrameComputeMs = ms;
        recentFrameTimesMs.addLast(ms);
        while (recentFrameTimesMs.size() > 64) {
            recentFrameTimesMs.pollFirst();
        }
    }

    public double getAvgQueryTimeMs() {
        if (recentQueryTimesMs.isEmpty()) return 0.0;
        double sum = 0.0;
        for (double v : recentQueryTimesMs) sum += v;
        return sum / recentQueryTimesMs.size();
    }

    public double getP95QueryTimeMs() {
        if (recentQueryTimesMs.isEmpty()) return 0.0;
        List<Double> sorted = new ArrayList<>(recentQueryTimesMs);
        Collections.sort(sorted);
        int idx = Math.min(sorted.size() - 1, (int) Math.ceil(sorted.size() * 0.95) - 1);
        return sorted.get(Math.max(0, idx));
    }

    public double getUsedRamMb() {
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0);
    }

    public double getPeakRamMb() {
        updateRamStats();
        return peakRamMb;
    }

    private void updateRamStats() {
        double used = getUsedRamMb();
        if (used > peakRamMb) {
            peakRamMb = used;
        }
    }

    public boolean doesPrimaryMatchOracle() {
        if (lastOracleResult == null || lastPrimaryResult == null) return true;
        if (lastOracleResult.cellsExpanded == 0 && lastPrimaryResult.cellsExpanded == 0) return true;
        return lastPrimaryResult.totalCost == lastOracleResult.totalCost;
    }

    public void logEvent(String message) {
        String stamped = "[" + LocalTime.now().format(TIME_FMT) + "] " + message;
        traceLog.addFirst(stamped);
        while (traceLog.size() > 120) {
            traceLog.pollLast();
        }
    }
}
