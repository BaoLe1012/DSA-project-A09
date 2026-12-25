package model;

import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Represents a reactive NPC agent navigating the GridMap.
 * Supports smooth visual interpolation, individual goals, active path tracking,
 * and reactive replan flags when dynamic obstacles block its remaining route.
 */
public class Agent {
    public final int id;
    public final String name;
    public final Color color;

    public int row;
    public int col;
    public double renderX; // Smooth column position for animation
    public double renderY; // Smooth row position for animation

    public int goalR;
    public int goalC;

    public List<Point> path = new ArrayList<>();
    public int pathIndex = 0;
    public double moveCooldown = 0.0; // Accumulates terrain movement cost (Grass=1, Water=4)

    public boolean needsReplan = true;
    public boolean unreachable = false;
    public boolean reachedGoal = false;

    public int currentPathCost = 0;
    public int totalStepsTaken = 0;
    public int totalCostSpent = 0;
    public int replanCount = 0;
    public int goalsCompleted = 0;
    public long lastRerouteTimeMs = 0L;

    public SearchResult lastSearchResult = new SearchResult();

    private static final Color[] PALETTE = {
        new Color(56, 189, 248),  // Sky Cyan
        new Color(168, 85, 247),  // Neon Violet
        new Color(244, 63, 94),   // Rose Coral
        new Color(16, 185, 129),  // Emerald
        new Color(245, 158, 11),  // Amber Gold
        new Color(236, 72, 153),  // Pink
        new Color(99, 102, 241),  // Indigo
        new Color(20, 184, 166),  // Teal
        new Color(251, 146, 60),  // Orange
        new Color(132, 204, 22)   // Lime
    };

    public Agent(int id, String name, int startR, int startC, int goalR, int goalC) {
        this.id = id;
        this.name = name;
        this.color = PALETTE[Math.abs(id) % PALETTE.length];
        setPosition(startR, startC);
        this.goalR = goalR;
        this.goalC = goalC;
    }

    public void setPosition(int r, int c) {
        this.row = r;
        this.col = c;
        this.renderX = c;
        this.renderY = r;
        this.moveCooldown = 0.0;
    }

    public void setGoal(int r, int c) {
        this.goalR = r;
        this.goalC = c;
        this.reachedGoal = (this.row == r && this.col == c);
        this.needsReplan = true;
        this.unreachable = false;
    }

    public void applyRoute(SearchResult result, boolean wasMidNavigationReroute) {
        this.lastSearchResult = result;
        this.needsReplan = false;
        if (result == null || result.totalCost < 0 || result.path.isEmpty()) {
            this.path = Collections.emptyList();
            this.pathIndex = 0;
            this.currentPathCost = -1;
            this.unreachable = true;
            this.reachedGoal = false;
        } else {
            this.path = new ArrayList<>(result.path);
            this.pathIndex = 0;
            this.currentPathCost = result.totalCost;
            this.unreachable = false;
            this.reachedGoal = (this.row == this.goalR && this.col == this.goalC);
            if (wasMidNavigationReroute) {
                this.replanCount++;
                this.lastRerouteTimeMs = System.currentTimeMillis();
            }
        }
    }

    /**
     * Checks if any remaining cell on the agent's planned path is now blocked
     * or if a cell along the remaining route changed terrain weight.
     */
    public boolean isRemainingPathBlocked(GridMap map) {
        if (unreachable || needsReplan) return false;
        if (row == goalR && col == goalC) return false;
        if (path == null || path.isEmpty()) return true;
        for (int i = pathIndex; i < path.size(); i++) {
            Point p = path.get(i);
            if (map.isBlocked(p.y, p.x)) {
                return true;
            }
        }
        return false;
    }

    /** Smoothly interpolates visual render coordinates toward grid coordinates. */
    public void updateVisualInterpolation(double alpha) {
        renderX += (col - renderX) * alpha;
        renderY += (row - renderY) * alpha;
        if (Math.abs(col - renderX) < 0.005) renderX = col;
        if (Math.abs(row - renderY) < 0.005) renderY = row;
    }
}
