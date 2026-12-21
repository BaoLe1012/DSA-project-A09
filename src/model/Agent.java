package model;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;
import java.awt.Color;

public class Agent {
    public final int id;
    public int r, c;
    public int goalR, goalC;
    public Color color = new Color(42, 157, 143);

    public List<Point> path = new ArrayList<>();
    public List<Point> traveledPath = new ArrayList<>();
    public SearchResult lastSearchResult = new SearchResult();
    public int pathIndex = 0;
    public boolean needsReplan = true;

    public Agent(int id, int startR, int startC, int goalR, int goalC, Color color) {
        this.id = id;
        this.r = startR;
        this.c = startC;
        this.goalR = goalR;
        this.goalC = goalC;
    }

    public boolean atGoal() { return r == goalR && c == goalC; }

    public void setGoal(int newR, int newC) {
        goalR = newR;
        goalC = newC;
        clearPath();
        needsReplan = true;
    }

    public void setPath(List<Point> newPath) {
        path = new ArrayList<>(newPath);
        pathIndex = (!path.isEmpty() && path.get(0).y == r && path.get(0).x == c) ? 1 : 0;
        needsReplan = false;
    }

    public void clearPath() {
        path = new ArrayList<>();
        pathIndex = 0;
    }

    public Point peekNext() {
        return pathIndex < path.size() ? path.get(pathIndex) : null;
    }

    public boolean step() {
        if (needsReplan || pathIndex >= path.size()) return false;
        Point p = path.get(pathIndex++);
        r = p.y;
        c = p.x;
        traveledPath.add(p);
        return true;
    }

    public boolean pathPassesThrough(int row, int col) {
        for (int i = pathIndex; i < path.size(); i++) {
            Point p = path.get(i);
            if (p.y == row && p.x == col) return true;
        }
        return false;
    }
}