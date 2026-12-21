package algorithm;

import model.GridMap;
import model.SearchResult;

/** Common interface so the UI can switch between pathfinding algorithms. */
public interface PathfindingStrategy {
    SearchResult findPath(GridMap map);
    String getName();
}
