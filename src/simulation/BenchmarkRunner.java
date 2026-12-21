package simulation;

import algorithm.AStarSearch;
import algorithm.DijkstraSearch;
import model.GridMap;
import model.SearchResult;
import model.Terrain;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Executes Correctness & Scalability Benchmarks (50x50 up to 500x500 grids):
 * - Reproducible Detour Check (cost 4 -> block (2,0) -> cost 6)
 * - Identical Start/Goal, No-Path Maps, Weighted Swamp Detours
 * - 100 Consecutive Dynamic Obstacle Updates against Dijkstra Oracle
 * - Grid Scaling (50x50, 150x150, 300x300, 500x500): expansions, avg/p95 latency,
 *   queries per 16ms frame budget, peak RAM, and 100% Oracle cost agreement.
 */
public class BenchmarkRunner {

    public static class CorrectnessCheck {
        public final String testName;
        public final boolean passed;
        public final String detail;

        public CorrectnessCheck(String testName, boolean passed, String detail) {
            this.testName = testName;
            this.passed = passed;
            this.detail = detail;
        }
    }

    public static class GridScaleRow {
        public final int gridSize;
        public final int queriesRun;
        public final double aStarAvgExpanded;
        public final double dijkstraAvgExpanded;
        public final double expansionReductionPct;
        public final double aStarAvgMs;
        public final double aStarP95Ms;
        public final double dijkstraAvgMs;
        public final double queriesPer16MsFrame;
        public final double peakRamMb;
        public final boolean allMatchedOracle;

        public GridScaleRow(
                int gridSize,
                int queriesRun,
                double aStarAvgExpanded,
                double dijkstraAvgExpanded,
                double expansionReductionPct,
                double aStarAvgMs,
                double aStarP95Ms,
                double dijkstraAvgMs,
                double queriesPer16MsFrame,
                double peakRamMb,
                boolean allMatchedOracle) {
            this.gridSize = gridSize;
            this.queriesRun = queriesRun;
            this.aStarAvgExpanded = aStarAvgExpanded;
            this.dijkstraAvgExpanded = dijkstraAvgExpanded;
            this.expansionReductionPct = expansionReductionPct;
            this.aStarAvgMs = aStarAvgMs;
            this.aStarP95Ms = aStarP95Ms;
            this.dijkstraAvgMs = dijkstraAvgMs;
            this.queriesPer16MsFrame = queriesPer16MsFrame;
            this.peakRamMb = peakRamMb;
            this.allMatchedOracle = allMatchedOracle;
        }
    }

    public static class BenchmarkReport {
        public final List<CorrectnessCheck> correctnessChecks = new ArrayList<>();
        public final List<GridScaleRow> scaleRows = new ArrayList<>();
        public double totalDurationMs;
    }

    public static BenchmarkReport runFullSuite(Consumer<String> progressCallback) {
        long suiteStart = System.nanoTime();
        BenchmarkReport report = new BenchmarkReport();
        AStarSearch aStar = new AStarSearch(false);
        DijkstraSearch oracle = new DijkstraSearch(false);

        notify(progressCallback, "Running Test 1/5: Reproducible Detour Scenario...");
        report.correctnessChecks.add(testDetourDemoScenario(aStar, oracle));

        notify(progressCallback, "Running Test 2/5: Identical Start & Goal (0-cost invariant)...");
        report.correctnessChecks.add(testIdenticalStartGoal(aStar, oracle));

        notify(progressCallback, "Running Test 3/5: Unreachable / NO PATH Fortress...");
        report.correctnessChecks.add(testNoPathScenario(aStar, oracle));

        notify(progressCallback, "Running Test 4/5: Weighted Terrain Detour (Grass=1 vs Water=4)...");
        report.correctnessChecks.add(testWeightedDetour(aStar, oracle));

        notify(progressCallback, "Running Test 5/5: 100 Consecutive Dynamic Obstacle Mutations...");
        report.correctnessChecks.add(test100ConsecutiveChanges(aStar, oracle));

        int[][] configs = {
            {50, 40},
            {150, 25},
            {300, 15},
            {500, 10}
        };

        for (int[] cfg : configs) {
            int size = cfg[0];
            int trials = cfg[1];
            notify(progressCallback, String.format("Benchmarking %dx%d grid (%d route queries vs Oracle)...", size, size, trials));
            report.scaleRows.add(benchmarkGridSize(size, trials, aStar, oracle));
        }

        report.totalDurationMs = (System.nanoTime() - suiteStart) / 1_000_000.0;
        notify(progressCallback, String.format("Benchmark complete in %.0f ms.", report.totalDurationMs));
        return report;
    }

    private static void notify(Consumer<String> cb, String msg) {
        if (cb != null) cb.accept(msg);
    }

    private static CorrectnessCheck testDetourDemoScenario(AStarSearch aStar, DijkstraSearch oracle) {
        GridMap m = new GridMap(8, 12);
        m.loadDetourDemoScenario(false);
        SearchResult before = aStar.route(m, 0, 0, 0, 4, true);

        m.block(0, 2); // Block cell (x=2, y=0)
        SearchResult after = aStar.route(m, 0, 0, 0, 4, true);
        SearchResult ref = oracle.route(m, 0, 0, 0, 4, false);

        boolean excludesBlocked = after.path.stream().noneMatch(p -> p.x == 2 && p.y == 0);
        boolean ok = (before.totalCost == 4)
                && (after.totalCost == 6)
                && (after.totalCost == ref.totalCost)
                && excludesBlocked;

        String detail = String.format("Open cost=%d -> Block (2,0) detour cost=%d (Oracle=%d), excludes (2,0)=%s",
                before.totalCost, after.totalCost, ref.totalCost, excludesBlocked ? "YES" : "NO");
        return new CorrectnessCheck("Detour Check: (0,0)->(4,0) + Block (2,0)", ok, detail);
    }

    private static CorrectnessCheck testIdenticalStartGoal(AStarSearch aStar, DijkstraSearch oracle) {
        GridMap m = new GridMap(15, 15);
        SearchResult r1 = aStar.route(m, 7, 7, 7, 7, true);
        SearchResult r2 = oracle.route(m, 7, 7, 7, 7, false);
        boolean ok = r1.totalCost == 0 && r2.totalCost == 0 && r1.path.size() == 1;
        return new CorrectnessCheck("Identical Start & Goal (7,7)->(7,7)", ok,
                String.format("Cost=%d (Oracle=%d), Path length=%d cell", r1.totalCost, r2.totalCost, r1.path.size()));
    }

    private static CorrectnessCheck testNoPathScenario(AStarSearch aStar, DijkstraSearch oracle) {
        GridMap m = new GridMap(20, 32);
        m.loadNoPathPreset();
        SearchResult r1 = aStar.findPath(m);
        SearchResult r2 = oracle.findPath(m);
        boolean ok = r1.totalCost == -1 && r2.totalCost == -1 && r1.path.isEmpty();
        return new CorrectnessCheck("No-Path Sealed Target Detection", ok,
                String.format("A*=%s, Oracle=%s (Expanded %d reachable cells)",
                        r1.totalCost == -1 ? "NO PATH" : r1.totalCost,
                        r2.totalCost == -1 ? "NO PATH" : r2.totalCost,
                        r1.cellsExpanded));
    }

    private static CorrectnessCheck testWeightedDetour(AStarSearch aStar, DijkstraSearch oracle) {
        GridMap m = new GridMap(20, 32);
        m.loadWeightedDetourPreset();
        SearchResult r1 = aStar.findPath(m);
        SearchResult r2 = oracle.findPath(m);
        // Direct Manhattan distance is 23 tiles; wading through 14 water tiles would cost 14*4 + 9 = 65; detour around grass costs < 65
        boolean avoidedExpensiveSwamp = r1.totalCost > 23 && r1.totalCost < 65;
        boolean ok = r1.totalCost == r2.totalCost && avoidedExpensiveSwamp;
        return new CorrectnessCheck("Weighted Terrain Detour (Grass=1, Water=4)", ok,
                String.format("Optimal Detour Cost=%d (Oracle=%d) vs Straight-Swamp=65 | Saved %d expansions",
                        r1.totalCost, r2.totalCost, Math.max(0, r2.cellsExpanded - r1.cellsExpanded)));
    }

    private static CorrectnessCheck test100ConsecutiveChanges(AStarSearch aStar, DijkstraSearch oracle) {
        GridMap m = new GridMap(40, 40);
        m.generateRandomTerrain(0.18, 0.14, 109L);
        Random rng = new Random(2026L);
        int matches = 0;
        int reachableCount = 0;

        for (int step = 0; step < 100; step++) {
            // Mutate obstacle (block or unblock) preferentially near active path or random cell
            int r = rng.nextInt(m.rows);
            int c = rng.nextInt(m.cols);
            if (!((r == m.startR && c == m.startC) || (r == m.goalR && c == m.goalC))) {
                if (m.isBlocked(r, c)) {
                    m.unblock(r, c);
                } else {
                    m.block(r, c);
                }
            }
            SearchResult resA = aStar.route(m, m.startR, m.startC, m.goalR, m.goalC, false);
            SearchResult resD = oracle.route(m, m.startR, m.startC, m.goalR, m.goalC, false);
            if (resA.totalCost == resD.totalCost) {
                matches++;
            }
            if (resA.totalCost >= 0) {
                reachableCount++;
            }
        }
        boolean ok = (matches == 100);
        return new CorrectnessCheck("100 Consecutive Block/Unblock Updates", ok,
                String.format("Oracle Cost Agreement: %d/100 updates (%d reachable, %d blocked)",
                        matches, reachableCount, 100 - reachableCount));
    }

    private static GridScaleRow benchmarkGridSize(int size, int trials, AStarSearch aStar, DijkstraSearch oracle) {
        GridMap map = new GridMap(size, size);
        map.generateRandomTerrain(0.20, 0.15, 777L + size);
        Random rng = new Random(9000L + size);

        // Warmup JIT
        aStar.route(map, 0, 0, size - 1, size - 1, false);

        List<Double> aStarTimes = new ArrayList<>(trials);
        double dTimeSum = 0.0;
        long aExpandedSum = 0;
        long dExpandedSum = 0;
        boolean allMatch = true;
        double peakMb = currentUsedMb();

        for (int i = 0; i < trials; i++) {
            int sr = rng.nextInt(size), sc = rng.nextInt(size);
            int gr = rng.nextInt(size), gc = rng.nextInt(size);
            map.unblock(sr, sc);
            map.unblock(gr, gc);

            // Slight dynamic obstacle tweak each query
            int mr = rng.nextInt(size), mc = rng.nextInt(size);
            if (!((mr == sr && mc == sc) || (mr == gr && mc == gc))) {
                if (map.get(mr, mc) == Terrain.STONE) map.unblock(mr, mc);
                else map.block(mr, mc);
            }

            SearchResult ra = aStar.route(map, sr, sc, gr, gc, false);
            SearchResult rd = oracle.route(map, sr, sc, gr, gc, false);

            aStarTimes.add(ra.timeMs);
            dTimeSum += rd.timeMs;
            aExpandedSum += ra.cellsExpanded;
            dExpandedSum += rd.cellsExpanded;
            if (ra.totalCost != rd.totalCost) {
                allMatch = false;
            }
            peakMb = Math.max(peakMb, currentUsedMb());
        }

        Collections.sort(aStarTimes);
        double aAvgMs = aStarTimes.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        int p95Idx = Math.min(aStarTimes.size() - 1, Math.max(0, (int) Math.ceil(aStarTimes.size() * 0.95) - 1));
        double aP95Ms = aStarTimes.get(p95Idx);
        double dAvgMs = dTimeSum / trials;

        double aAvgExp = aExpandedSum / (double) trials;
        double dAvgExp = dExpandedSum / (double) trials;
        double savedPct = dAvgExp > 0 ? (1.0 - (aAvgExp / dAvgExp)) * 100.0 : 0.0;
        double qPerFrame = aAvgMs > 0.0001 ? (16.0 / aAvgMs) : 9999.0;

        return new GridScaleRow(
                size,
                trials,
                aAvgExp,
                dAvgExp,
                savedPct,
                aAvgMs,
                aP95Ms,
                dAvgMs,
                qPerFrame,
                peakMb,
                allMatch
        );
    }

    private static double currentUsedMb() {
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0);
    }
}
