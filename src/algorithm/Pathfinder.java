package algorithm;

import model.GridMap;
import model.SearchResult;

/** Facade delegating to the BinaryMinHeap-backed AStarSearch / DijkstraSearch core. */
public class Pathfinder {
    public static SearchResult findPath(GridMap map, boolean useHeuristic) {
        return AStarSearch.search(map, map.startR, map.startC, map.goalR, map.goalC, useHeuristic, false, true);
    }

    public static SearchResult route(GridMap map, int startR, int startC, int goalR, int goalC, boolean useHeuristic) {
        return AStarSearch.search(map, startR, startC, goalR, goalC, useHeuristic, false, true);
    }
}