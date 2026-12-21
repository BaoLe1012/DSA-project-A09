package algorithm;

import model.GridMap;
import model.SearchResult;

/** Dijkstra is the zero-heuristic version of the same optimal search core. */
public class DijkstraSearch implements PathfindingStrategy {
    @Override
    public String getName() { return "Dijkstra Search (Oracle)"; }

    @Override
    public SearchResult findPath(GridMap map) {
        return AStarSearch.search(map, false);
    }
}
