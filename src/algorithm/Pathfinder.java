package algorithm;

import java.awt.Point;
import java.util.*;

import model.*;

public class Pathfinder {
    private static final int[][] DIRS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    public static SearchResult findPath(GridMap map, boolean useHeuristic) {
        long t0 = System.nanoTime();
        SearchResult res = new SearchResult();

        int totalCells = map.rows * map.cols;
        int[] gScore = new int[totalCells];
        int[] parent = new int[totalCells];
        boolean[] closed = new boolean[totalCells];
        Arrays.fill(gScore, Integer.MAX_VALUE);
        Arrays.fill(parent, -1);

        int startIdx = map.idx(map.startR, map.startC);
        int goalIdx = map.idx(map.goalR, map.goalC);
        gScore[startIdx] = 0;

        PriorityQueue<int[]> openSet = new PriorityQueue<>(Comparator.comparingInt(a -> a[1]));
        openSet.add(new int[]{startIdx, heuristic(map.startR, map.startC, map.goalR, map.goalC, useHeuristic)});

        while (!openSet.isEmpty()) {
            int[] curr = openSet.poll();
            int u = curr[0];

            if (closed[u]) continue;
            closed[u] = true;
            res.cellsExpanded++;

            int ur = u / map.cols;
            int uc = u % map.cols;
            res.visited.add(new Point(uc, ur));

            if (u == goalIdx) {
                res.totalCost = gScore[goalIdx];
                int trace = goalIdx;
                while (trace != -1) {
                    res.path.add(new Point(trace % map.cols, trace / map.cols));
                    trace = parent[trace];
                }
                Collections.reverse(res.path);
                break;
            }

            for (int[] d : DIRS) {
                int nr = ur + d[0];
                int nc = uc + d[1];
                if (!map.inBounds(nr, nc)) continue;

                Terrain terrain = map.get(nr, nc);
                if (terrain == Terrain.STONE) continue;

                int v = map.idx(nr, nc);
                if (closed[v]) continue;

                int tentativeG = gScore[u] + terrain.cost;
                if (tentativeG < gScore[v]) {
                    gScore[v] = tentativeG;
                    parent[v] = u;
                    int f = tentativeG + heuristic(nr, nc, map.goalR, map.goalC, useHeuristic);
                    openSet.add(new int[]{v, f});
                }
            }
        }

        res.timeMs = (System.nanoTime() - t0) / 1_000_000.0;
        return res;
    }

    private static int heuristic(int r1, int c1, int r2, int c2, boolean useHeuristic) {
        if (!useHeuristic) return 0;
        return Math.abs(r1 - r2) + Math.abs(c1 - c2);
    }
}