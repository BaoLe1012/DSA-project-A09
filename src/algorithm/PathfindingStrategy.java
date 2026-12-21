package algorithm;

import model.GridMap;
import model.SearchResult;

/** Common interface so the UI can switch between pathfinding algorithms. */
public interface PathfindingStrategy {
    SearchResult findPath(GridMap map, int startR, int starC, int goalR, int goalC);

    default SearchResult findPath(GridMap map){
        return findPath(map, map.startR, map.startC, map.goalR, map.goalC);
    }
    
    String getName();
}
