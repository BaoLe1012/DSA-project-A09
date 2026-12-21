package simulation;

import java.util.Arrays;
import java.util.Random;

import algorithm.AStarSearch;
import algorithm.DijkstraSearch;
import model.GridMap;
import model.SearchResult;
import model.Terrain;

public class BenchmarkRunner {

    public static class BenchmarkReport {
        public int rows, cols, iterations;
        public double aStarAvgMs, aStarP95Ms, aStarAvgExpanded;
        public double dijkstraAvgMs, dijkstraP95Ms, dijkstraAvgExpanded;
        public int oracleMatches;
        public double usedMemoryMb;
    
    @Override
        public String toString() {
            return String.format("BENCHMARK %dx%d (%d obstacle updates)\n" +
                "A* Search   | Avg: %.3f ms | p95: %.3f ms | Avg Visited: %.0f\n" +
                "Dijkstra    | Avg: %.3f ms | p95: %.3f ms | Avg Visited: %.0f\n" +
                "Oracle Match: %d / %d (%.1f%%)\n" +
                "Approx RAM  : %.2f MB",
                rows, cols, iterations,
                aStarAvgMs, aStarP95Ms, aStarAvgExpanded,
                dijkstraAvgMs, dijkstraP95Ms, dijkstraAvgExpanded,
                oracleMatches, iterations, (oracleMatches * 100.0 / iterations),
                usedMemoryMb
            );
        }    
    }
    public static BenchmarkReport run(int rows, int cols, int iterations) {
        GridMap map = new GridMap(rows, cols);
        Random rand = new Random(42);

        for (int i = 0; i < map.cells.length; i++) {
            double p = rand.nextDouble();
            if (p < 0.20) map.cells[i] = Terrain.STONE;
            else if (p < 0.35) map.cells[i] = Terrain.WATER;
            else map.cells[i] = Terrain.GRASS;
        }
        int startR = 0, startC = 0;
        int goalR = rows - 1, goalC = cols - 1;
        map.set(startR, startC, Terrain.GRASS);
        map.set(goalR, goalC, Terrain.GRASS);

        AStarSearch aStar = new AStarSearch();
        DijkstraSearch dijkstra = new DijkstraSearch();

        double[] aStarTimes = new double[iterations];
        double[] dijkstraTimes = new double[iterations];
        long aStarExpandedSum = 0;
        long dijkstraExpandedSum = 0;
        int matches = 0;

        for (int i = 0; i < iterations; i++) {
            int r = 1 + rand.nextInt(Math.max(1, rows - 2));
            int c = 1 + rand.nextInt(Math.max(1, cols - 2));
            Terrain current = map.get(r, c);
            map.set(r, c, current == Terrain.STONE ? Terrain.GRASS : Terrain.STONE);

            SearchResult rA = aStar.findPath(map, startR, startC, goalR, goalC);
            SearchResult rD = dijkstra.findPath(map, startR, startC, goalR, goalC);

            aStarTimes[i] = rA.timeMs;
            dijkstraTimes[i] = rD.timeMs;
            aStarExpandedSum += rA.cellsExpanded;
            dijkstraExpandedSum += rD.cellsExpanded;

            if (rA.totalCost == rD.totalCost) {
                matches++;
            }
        }
        Arrays.sort(aStarTimes);
        Arrays.sort(dijkstraTimes);

        BenchmarkReport report = new BenchmarkReport();
        report.rows = rows;
        report.cols = cols;
        report.iterations = iterations;
        report.aStarAvgMs = Arrays.stream(aStarTimes).average().orElse(0);
        report.dijkstraAvgMs = Arrays.stream(dijkstraTimes).average().orElse(0);
        int p95Idx = Math.min(iterations - 1, (int) Math.ceil(iterations * 0.95) - 1);
        report.aStarP95Ms = aStarTimes[p95Idx];
        report.dijkstraP95Ms = dijkstraTimes[p95Idx];
        report.aStarAvgExpanded = aStarExpandedSum / (double) iterations;
        report.dijkstraAvgExpanded = dijkstraExpandedSum / (double) iterations;
        report.oracleMatches = matches;

        Runtime rt = Runtime.getRuntime();
        report.usedMemoryMb = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0);
        return report;
    }
}       
