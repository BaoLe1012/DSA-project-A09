package algorithm;

import java.awt.Point;
import java.util.*;

import model.GridMap;
import model.SearchResult;
import model.Terrain;

/** A* search using Manhattan distance and the project's custom BinaryMinHeap. */
public class AStarSearch implements PathfindingStrategy {
    private static final int[][] DIRECTIONS = {
        {-1, 0}, {1, 0}, {0, -1}, {0, 1}
    };

    private static class Node {
        final int index;
        final int g;
        final int f;
        final long order;

        Node(int index, int g, int f, long order) {
            this.index = index;
            this.g = g;
            this.f = f;
            this.order = order;
        }
    }

    @Override
    public String getName() { return "A* Search"; }

    @Override
    public SearchResult findPath(GridMap map, int startR, int startC, int goalR, int goalC) {
        return search(map, startR, startC, goalR, goalC, true);
    }

    static SearchResult search(GridMap map, int startR, int startC, int goalR, int goalC, boolean useHeuristic) {
        long startTime = System.nanoTime();
        SearchResult result = new SearchResult();

        if (map == null || !map.inBounds(map.startR, map.startC)
                || !map.inBounds(map.goalR, map.goalC)) {
            result.timeMs = (System.nanoTime() - startTime) / 1_000_000.0;
            return result;
        }

        int total = map.rows * map.cols;
        int[] gScore = new int[total];
        int[] parent = new int[total];
        boolean[] closed = new boolean[total];
        Arrays.fill(gScore, Integer.MAX_VALUE);
        Arrays.fill(parent, -1);

        int start = map.idx(map.startR, map.startC);
        int goal = map.idx(map.goalR, map.goalC);

        if (map.get(map.startR, map.startC) == Terrain.STONE
                || map.get(map.goalR, map.goalC) == Terrain.STONE) {
            result.timeMs = (System.nanoTime() - startTime) / 1_000_000.0;
            return result;
        }

        Comparator<Node> ordering = Comparator
                .comparingInt((Node n) -> n.f)
                .thenComparingInt(n -> n.g)
                .thenComparingLong(n -> n.order);

        BinaryMinHeap<Node> open = new BinaryMinHeap<>(ordering);
        long insertionOrder = 0;
        gScore[start] = 0;
        open.add(new Node(start, 0,
                heuristic(map.startR, map.startC, map.goalR, map.goalC, useHeuristic),
                insertionOrder++));

        while (!open.isEmpty()) {
            Node current = open.poll();
            int u = current.index;

            // Ignore old heap entries created before a better route was found.
            if (closed[u] || current.g != gScore[u]) continue;

            closed[u] = true;
            int row = u / map.cols;
            int col = u % map.cols;
            result.cellsExpanded++;
            result.visited.add(new Point(col, row));

            if (u == goal) {
                result.totalCost = gScore[goal];
                int trace = goal;
                while (trace != -1) {
                    result.path.add(new Point(trace % map.cols, trace / map.cols));
                    trace = parent[trace];
                }
                Collections.reverse(result.path);
                break;
            }

            for (int[] direction : DIRECTIONS) {
                int nr = row + direction[0];
                int nc = col + direction[1];
                if (!map.inBounds(nr, nc)) continue;

                Terrain terrain = map.get(nr, nc);
                if (terrain == Terrain.STONE) continue;

                int v = map.idx(nr, nc);
                if (closed[v]) continue;

                int tentativeG = gScore[u] + terrain.cost;
                if (tentativeG < gScore[v]) {
                    gScore[v] = tentativeG;
                    parent[v] = u;
                    int h = heuristic(nr, nc, map.goalR, map.goalC, useHeuristic);
                    open.add(new Node(v, tentativeG, tentativeG + h, insertionOrder++));
                }
            }
        }

        result.timeMs = (System.nanoTime() - startTime) / 1_000_000.0;
        return result;
    }

    private static int heuristic(int r1, int c1, int r2, int c2, boolean enabled) {
        return enabled ? Math.abs(r1 - r2) + Math.abs(c1 - c2) : 0;
    }
}
