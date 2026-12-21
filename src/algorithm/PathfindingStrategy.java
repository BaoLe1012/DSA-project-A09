package algorithm;

import model.GridMap;
import model.SearchResult;

/** Common interface so the UI can switch between pathfinding algorithms. */
public interface PathfindingStrategy {
    SearchResult findPath(GridMap map);

    default SearchResult route(GridMap map, int startR, int startC, int goalR, int goalC) {
        return route(map, startR, startC, goalR, goalC, true);
    }

    default SearchResult route(GridMap map, int startR, int startC, int goalR, int goalC, boolean collectVisualTrace) {
        int oldSR = map.startR, oldSC = map.startC, oldGR = map.goalR, oldGC = map.goalC;
        map.startR = startR;
        map.startC = startC;
        map.goalR = goalR;
        map.goalC = goalC;
        try {
            return findPath(map);
        } finally {
            map.startR = oldSR;
            map.startC = oldSC;
            map.goalR = oldGR;
            map.goalC = oldGC;
        }
    }

    String getName();
}
