package simulation;

import algorithm.PathfindingStrategy;
import model.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class SimulationEngine {
    public final GridMap map;
    public final List<Agent> agents = new ArrayList<>();
    public PathfindingStrategy strategy;
    public boolean isRunning = false;
    public boolean isSingleMode = true;
    public double lastFrameTimeMs = 0;
    private final Random rand = new Random();

    public SimulationEngine(GridMap map, PathfindingStrategy initialStrategy) {
        this.map = map;
        this.strategy = initialStrategy;
        resetSingleAgent();
    }

    // Init 1 NPC ( Start, draw read line to Goal)
    public void resetSingleAgent() {
        isSingleMode = true;
        isRunning = false;
        agents.clear();
        Agent hero = new Agent(1, map.startR, map.startC, map.goalR, map.goalC, new Color(42, 157, 143));
        agents.add(hero);
        replanAgent(hero);
    }

    // Init 20-100 NPC
    public void spawnCrowd(int count) {
        isSingleMode = false;
        agents.clear();
        Random rand = new Random();
        for (int i = 1; i <= count; i++) {
            Point s = randomWalkableCell();
            Point g = randomWalkableCell();
            Color c = Color.getHSBColor(rand.nextFloat(), 0.75f, 0.85f);
            Agent npc = new Agent(i, s.y, s.x, g.y, g.x, c);
            replanAgent(npc);
            agents.add(npc);
        }
    }

    // Put Stone at (r, c)
     public void onObstaclePlaced(int r, int c) {
        for (Agent a : agents) {
            if (a.pathPassesThrough(r, c)) {
                a.clearPath();
                a.needsReplan = true;
                if (!isRunning) {
                    replanAgent(a);
                }
            }
        }
    }


    // Update frame
    public void tick() {
        long t0 = System.nanoTime();
        double budgetMs = 16.0; // 16ms/ frame

        for (Agent a : agents) {
            // If need a line again of 16ms
            if (a.needsReplan) {
                double elapsedMs = (System.nanoTime() - t0) / 1_000_000.0;
                if (elapsedMs < budgetMs) {
                    replanAgent(a);
                } else {
                    continue; //Over 16ms then skip for next frame
                }
            }

            // Move NCP to next 1 cell
            if (isRunning && a.step()) {
                if (a.atGoal()) {
                    if (isSingleMode) {
                        isRunning = false;
                    } else {
                        Point newGoal = randomWalkableCell();
                        a.setGoal(newGoal.y, newGoal.x);
                        a.traveledPath.clear();
                        a.traveledPath.add(new Point(a.c, a.r));
                    }
                }
            }
        }
        lastFrameTimeMs = (System.nanoTime() - t0) / 1_000_000.0;
    }

    public void replanAgent(Agent a) {
        SearchResult res = strategy.findPath(map, a.r, a.c, a.goalR, a.goalC);
        a.lastSearchResult = res;
        a.setPath(res.path);
    }

    private Point randomWalkableCell() {
        for (int attempt = 0; attempt < 500; attempt++) {
            int r = rand.nextInt(map.rows);
            int c = rand.nextInt(map.cols);
            if (map.get(r, c) != Terrain.STONE) return new Point(c, r);
        }
        return new Point(0, 0);
    }

}