package algorithm;

import model.GridMap;
import model.SearchResult;

import java.awt.Point;
import java.util.*;

/** A* search using Manhattan/Chebyshev distance and the project's custom BinaryMinHeap. */
public class AStarSearch implements PathfindingStrategy {
    private static final int[][] DIRS_4 = {
        {-1, 0}, {1, 0}, {0, -1}, {0, 1}
    };
    private static final int[][] DIRS_8 = {
        {-1, 0}, {1, 0}, {0, -1}, {0, 1},
        {-1, -1}, {-1, 1}, {1, -1}, {1, 1}
    };

    private boolean allowDiagonal = false;

    public AStarSearch() {}

    public AStarSearch(boolean allowDiagonal) {
        this.allowDiagonal = allowDiagonal;
    }

    public void setAllowDiagonal(boolean allowDiagonal) {
        this.allowDiagonal = allowDiagonal;
    }

    public boolean isAllowDiagonal() {
        return allowDiagonal;
    }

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
    public String getName() {
        return allowDiagonal ? "A* Search (8-Dir)" : "A* Search (Manhattan)";
    }

    @Override
    public SearchResult findPath(GridMap map) {
        return search(map, map.startR, map.startC, map.goalR, map.goalC, true, allowDiagonal, true);
    }

    @Override
    public SearchResult route(GridMap map, int startR, int startC, int goalR, int goalC, boolean collectVisualTrace) {
        return search(map, startR, startC, goalR, goalC, true, allowDiagonal, collectVisualTrace);
    }

    static SearchResult search(GridMap map, boolean useHeuristic) {
        return search(map, map.startR, map.startC, map.goalR, map.goalC, useHeuristic, false, true);
    }

    public static SearchResult search(
            GridMap map,
            int startR,
            int startC,
            int goalR,
            int goalC,
            boolean useHeuristic,
            boolean allowDiagonal,
            boolean collectVisualTrace) {
        long startTime = System.nanoTime();
        SearchResult result = new SearchResult();

        if (map == null || !map.inBounds(startR, startC) || !map.inBounds(goalR, goalC)) {
            result.timeMs = (System.nanoTime() - startTime) / 1_000_000.0;
            return result;
        }

        if (map.isBlocked(startR, startC) || map.isBlocked(goalR, goalC)) {
            result.timeMs = (System.nanoTime() - startTime) / 1_000_000.0;
            return result;
        }

        int total = map.rows * map.cols;
        int[] gScore = new int[total];
        int[] parent = new int[total];
        boolean[] closed = new boolean[total];
        Arrays.fill(gScore, Integer.MAX_VALUE);
        Arrays.fill(parent, -1);

        int start = map.idx(startR, startC);
        int goal = map.idx(goalR, goalC);
        boolean recordCellScores = collectVisualTrace && total <= 3600; // Detailed g/h/f HUD up to 60x60

        Comparator<Node> ordering = Comparator
                .comparingInt((Node n) -> n.f)
                .thenComparingInt(n -> -n.g) // Prefer deeper g on ties for tighter A* beam
                .thenComparingLong(n -> n.order);

        BinaryMinHeap<Node> open = new BinaryMinHeap<>(ordering);
        long insertionOrder = 0;
        gScore[start] = 0;
        int startH = heuristic(startR, startC, goalR, goalC, useHeuristic, allowDiagonal);
        open.add(new Node(start, 0, startH, insertionOrder++));
        result.heapOps++;

        if (collectVisualTrace) {
            Point sp = new Point(startC, startR);
            result.considered.add(sp);
            if (recordCellScores) {
                result.cellScores.put(sp, new int[]{0, startH, startH});
            }
        }

        int[][] directions = allowDiagonal ? DIRS_8 : DIRS_4;

        while (!open.isEmpty()) {
            Node current = open.poll();
            result.heapOps++;
            int u = current.index;

            // Ignore old heap entries created before a better route was found.
            if (closed[u] || current.g != gScore[u]) continue;

            closed[u] = true;
            int row = u / map.cols;
            int col = u % map.cols;
            result.cellsExpanded++;

            if (collectVisualTrace) {
                Point pt = new Point(col, row);
                result.visited.add(pt);
                result.visitedOrder.add(pt);
            }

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

            for (int[] direction : directions) {
                int nr = row + direction[0];
                int nc = col + direction[1];
                if (!map.inBounds(nr, nc) || map.isBlocked(nr, nc)) continue;

                // Prevent diagonal corner-cutting through two adjacent stone walls
                if (allowDiagonal && direction[0] != 0 && direction[1] != 0) {
                    if (map.isBlocked(row + direction[0], col) && map.isBlocked(row, col + direction[1])) {
                        continue;
                    }
                }

                int v = map.idx(nr, nc);
                if (closed[v]) continue;

                int stepCost = map.getCost(nr, nc);
                int tentativeG = gScore[u] + stepCost;
                if (tentativeG < gScore[v]) {
                    gScore[v] = tentativeG;
                    parent[v] = u;
                    int h = heuristic(nr, nc, goalR, goalC, useHeuristic, allowDiagonal);
                    int f = tentativeG + h;
                    open.add(new Node(v, tentativeG, f, insertionOrder++));
                    result.heapOps++;

                    if (collectVisualTrace) {
                        Point np = new Point(nc, nr);
                        result.considered.add(np);
                        if (recordCellScores) {
                            result.cellScores.put(np, new int[]{tentativeG, h, f});
                        }
                    }
                }
            }
        }

        if (collectVisualTrace) {
            while (!open.isEmpty()) {
                Node rem = open.poll();
                if (!closed[rem.index] && rem.g == gScore[rem.index]) {
                    result.frontier.add(new Point(rem.index % map.cols, rem.index / map.cols));
                }
            }
        }

        result.timeMs = (System.nanoTime() - startTime) / 1_000_000.0;
        return result;
    }

    private static int heuristic(int r1, int c1, int r2, int c2, boolean enabled, boolean allowDiagonal) {
        if (!enabled) return 0;
        int dr = Math.abs(r1 - r2);
        int dc = Math.abs(c1 - c2);
        return allowDiagonal ? Math.max(dr, dc) : (dr + dc);
    }
}
