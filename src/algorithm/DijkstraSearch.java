package algorithm;

import model.GridMap;
import model.SearchResult;

/** Dijkstra is the zero-heuristic version of the same optimal search core. */
public class DijkstraSearch implements PathfindingStrategy {
    private boolean allowDiagonal = false;

    public DijkstraSearch() {}

    public DijkstraSearch(boolean allowDiagonal) {
        this.allowDiagonal = allowDiagonal;
    }

    public void setAllowDiagonal(boolean allowDiagonal) {
        this.allowDiagonal = allowDiagonal;
    }

    @Override
    public String getName() {
        return allowDiagonal ? "Dijkstra (Oracle 8-Dir)" : "Dijkstra Search (Oracle)";
    }

    @Override
    public SearchResult findPath(GridMap map) {
        return AStarSearch.search(map, map.startR, map.startC, map.goalR, map.goalC, false, allowDiagonal, true);
    }

    @Override
    public SearchResult route(GridMap map, int startR, int startC, int goalR, int goalC, boolean collectVisualTrace) {
        return AStarSearch.search(map, startR, startC, goalR, goalC, false, allowDiagonal, collectVisualTrace);
    }
}
