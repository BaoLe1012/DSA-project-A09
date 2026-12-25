package model;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.Random;

/**
 * Dynamic 2D GridMap supporting live resizing (up to 500x500+),
 * block/unblock operations, positive integer terrain weights,
 * preset reproducible game maps, landmark overlays, and ASCII/CSV import-export.
 */
public class GridMap {
    public int rows, cols;
    public Terrain[] cells;
    private int[] customCosts; // 0 means use Terrain default cost; >0 overrides walkable weight
    public int startR = 2, startC = 2;
    public int goalR = 20, goalC = 32;
    private final List<Landmark> landmarks = new ArrayList<>();

    public GridMap(int rows, int cols) {
        resize(rows, cols);
    }

    public List<Landmark> getLandmarks() {
        return Collections.unmodifiableList(landmarks);
    }

    public void clearLandmarks() {
        landmarks.clear();
    }

    public void setLandmarks(List<Landmark> items) {
        landmarks.clear();
        if (items != null) {
            landmarks.addAll(items);
        }
    }

    public void resize(int newRows, int newCols) {
        if (newRows < 2 || newCols < 2) {
            throw new IllegalArgumentException("Grid dimensions must be at least 2x2.");
        }
        this.rows = newRows;
        this.cols = newCols;
        this.cells = new Terrain[newRows * newCols];
        this.customCosts = new int[newRows * newCols];
        this.landmarks.clear();
        Arrays.fill(this.cells, Terrain.GRASS);

        this.startR = Math.min(2, newRows - 1);
        this.startC = Math.min(2, newCols - 1);
        if (newRows <= 4 && newCols <= 4) {
            this.startR = 0;
            this.startC = 0;
        }
        this.goalR = Math.max(0, newRows - 1 - Math.min(3, newRows / 5));
        this.goalC = Math.max(0, newCols - 1 - Math.min(5, newCols / 6));
        if (this.startR == this.goalR && this.startC == this.goalC) {
            this.goalR = newRows - 1;
            this.goalC = newCols - 1;
        }
    }

    // reset grass
    public void reset() {
        Arrays.fill(this.cells, Terrain.GRASS);
        Arrays.fill(this.customCosts, 0);
        this.landmarks.clear();
    }

    public int idx(int r, int c) { return r * cols + c; }

    public boolean inBounds(int r, int c) { return r >= 0 && r < rows && c >= 0 && c < cols; }

    public Terrain get(int r, int c) { return cells[idx(r, c)]; }

    public boolean isBlocked(int r, int c) {
        return !inBounds(r, c) || cells[idx(r, c)] == Terrain.STONE;
    }

    public int getCost(int r, int c) {
        int i = idx(r, c);
        Terrain t = cells[i];
        if (t == Terrain.STONE) return -1;
        return customCosts[i] > 0 ? customCosts[i] : t.cost;
    }

    public void set(int r, int c, Terrain t) {
        set(r, c, t, false);
    }

    public void set(int r, int c, Terrain t, boolean allowEndpoints) {
        if (!inBounds(r, c)) return;
        if (!allowEndpoints && ((r == startR && c == startC) || (r == goalR && c == goalC))) return;
        int i = idx(r, c);
        cells[i] = t;
        customCosts[i] = 0;
    }

    public void setCustomWeight(int r, int c, int weight) {
        if (!inBounds(r, c)) return;
        int i = idx(r, c);
        if (weight <= 0) {
            cells[i] = Terrain.STONE;
            customCosts[i] = 0;
        } else if (weight == 1) {
            cells[i] = Terrain.GRASS;
            customCosts[i] = 0;
        } else if (weight == 4) {
            cells[i] = Terrain.WATER;
            customCosts[i] = 0;
        } else {
            cells[i] = weight >= 3 ? Terrain.WATER : Terrain.GRASS;
            customCosts[i] = weight;
        }
    }

    /** Blocks the cell at (r, c). */
    public boolean block(int r, int c) {
        if (!inBounds(r, c)) return false;
        if ((r == startR && c == startC) || (r == goalR && c == goalC)) return false;
        int i = idx(r, c);
        boolean changed = cells[i] != Terrain.STONE;
        cells[i] = Terrain.STONE;
        customCosts[i] = 0;
        return changed;
    }

    /** Unblocks the cell at (r, c). */
    public boolean unblock(int r, int c) {
        if (!inBounds(r, c)) return false;
        int i = idx(r, c);
        boolean changed = cells[i] == Terrain.STONE;
        if (changed) {
            cells[i] = Terrain.GRASS;
            customCosts[i] = 0;
        }
        return changed;
    }

    public void setStart(int r, int c) {
        setStart(r, c, false);
    }

    public void setStart(int r, int c, boolean allowSameAsGoal) {
        if (inBounds(r, c) && get(r, c) != Terrain.STONE && (allowSameAsGoal || !(r == goalR && c == goalC))) {
            startR = r;
            startC = c;
        }
    }

    public void setGoal(int r, int c) {
        setGoal(r, c, false);
    }

    public void setGoal(int r, int c, boolean allowSameAsStart) {
        if (inBounds(r, c) && get(r, c) != Terrain.STONE && (allowSameAsStart || !(r == startR && c == startC))) {
            goalR = r;
            goalC = c;
        }
    }

    /**
     * Reproducible Detour Demo Scenario:
     * Open unit-cost grid; start (col=0, row=0) and goal (col=4, row=0).
     * Optionally blocks cell (col=2, row=0) producing detour cost 6 instead of 4.
     */
    public void loadDetourDemoScenario(boolean blockMiddle) {
        resize(8, 12);
        reset();
        startR = 0;
        startC = 0;
        goalR = 0;
        goalC = 4;
        if (blockMiddle) {
            block(0, 2);
        }
    }

    /** Rich game map with roads, Angelo rock walls, and Aqua Necklace water zones. */
    public void loadMoriohTownPreset() {
        resize(25, 40);
        reset();
        startR = 12;
        startC = 3;
        goalR = 12;
        goalC = 36;

        // River running vertically with two shallow bridges
        for (int r = 0; r < rows; r++) {
            for (int c = 18; c <= 21; c++) {
                cells[idx(r, c)] = Terrain.WATER;
            }
        }
        // Grass bridges across the river
        for (int c = 18; c <= 21; c++) {
            cells[idx(5, c)] = Terrain.GRASS;
            cells[idx(19, c)] = Terrain.GRASS;
        }

        // Stone districts / buildings with corridors
        int[][] blocks = {
            {3, 8, 8, 10},
            {14, 8, 21, 10},
            {8, 13, 16, 15},
            {2, 25, 9, 27},
            {15, 25, 22, 27},
            {7, 30, 17, 32}
        };
        for (int[] b : blocks) {
            for (int r = b[0]; r <= b[2] && r < rows; r++) {
                for (int c = b[1]; c <= b[3] && c < cols; c++) {
                    if (!((r == startR && c == startC) || (r == goalR && c == goalC))) {
                        cells[idx(r, c)] = Terrain.STONE;
                    }
                }
            }
        }
        // Opening in final wall so direct route exists and can be blocked live!
        cells[idx(12, 30)] = Terrain.GRASS;
        cells[idx(12, 31)] = Terrain.GRASS;
        cells[idx(12, 32)] = Terrain.GRASS;
    }

    /** Demonstrates weighted detour: short water path (cost 4/tile) vs longer grass road (cost 1/tile). */
    public void loadWeightedDetourPreset() {
        resize(20, 32);
        reset();
        startR = 10;
        startC = 4;
        goalR = 10;
        goalC = 27;

        // Large swamp directly between Start and Goal
        for (int r = 4; r <= 16; r++) {
            for (int c = 9; c <= 22; c++) {
                cells[idx(r, c)] = Terrain.WATER;
            }
        }
        // Stone cliffs forcing choice between wading through swamp or taking outer grass highway
        for (int c = 9; c <= 22; c++) {
            cells[idx(3, c)] = Terrain.STONE;
        }
    }

    /** Demonstrates unreachable / NO PATH detection. */
    public void loadNoPathPreset() {
        resize(20, 32);
        reset();
        startR = 10;
        startC = 5;
        goalR = 10;
        goalC = 26;

        // Sealed stone ring around goal
        for (int r = 6; r <= 14; r++) {
            for (int c = 22; c <= 30; c++) {
                if (r == 6 || r == 14 || c == 22 || c == 30) {
                    cells[idx(r, c)] = Terrain.STONE;
                }
            }
        }
    }

    /** Random procedural terrain for sandbox and multi-agent testing. */
    public void generateRandomTerrain(double stoneRatio, double waterRatio, long seed) {
        reset();
        Random rng = new Random(seed);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if ((Math.abs(r - startR) <= 1 && Math.abs(c - startC) <= 1)
                        || (Math.abs(r - goalR) <= 1 && Math.abs(c - goalC) <= 1)) {
                    continue;
                }
                double p = rng.nextDouble();
                if (p < stoneRatio) {
                    cells[idx(r, c)] = Terrain.STONE;
                } else if (p < stoneRatio + waterRatio) {
                    cells[idx(r, c)] = Terrain.WATER;
                }
            }
        }
    }

    /** Loads the 500x500 VNU-HCM Urban Area (Khu do thi DHQG) map with university campus landmarks. */
    public void loadDhQgScenario() {
        loadCampusCsvScenario("assets/maps/khu_do_thi_dhqg_500x500.csv", "HCMUS", "UIT");
    }

    private void loadCampusCsvScenario(String csvPath, String defaultFromId, String defaultToId) {
        loadFromCsvFile(csvPath);
        List<Landmark> loaded = Landmark.loadFromCsv(this, "assets/maps/universities.csv");
        setLandmarks(loaded);

        Landmark from = findLandmarkById(defaultFromId);
        Landmark to = findLandmarkById(defaultToId);
        if (from == null && !landmarks.isEmpty()) from = landmarks.get(0);
        if (to == null && landmarks.size() >= 2) to = landmarks.get(1);

        if (from != null) {
            startR = from.roadRow;
            startC = from.roadCol;
        }
        if (to != null) {
            goalR = to.roadRow;
            goalC = to.roadCol;
        }
    }

    public Landmark findLandmarkById(String id) {
        if (id == null) return null;
        for (Landmark lm : landmarks) {
            if (lm.id.equalsIgnoreCase(id)) {
                return lm;
            }
        }
        return null;
    }

    /**
     * Fast streaming CSV grid loader for large maps (such as 500x500 terrain rasters)
     * without forcing corner cells to walkable when S/G tokens are absent.
     */
    public void loadFromCsvFile(String relativePath) {
        List<String> lines = new ArrayList<>(512);
        try (BufferedReader br = Landmark.openUtf8Reader(relativePath)) {
            if (br == null) {
                throw new IllegalArgumentException("Map CSV file not found: " + relativePath);
            }
            String line;
            while ((line = br.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("//")) {
                    lines.add(trimmed);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load CSV map " + relativePath + ": " + e.getMessage(), e);
        }

        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Map CSV file is empty: " + relativePath);
        }

        int newRows = lines.size();
        int newCols = countCsvColumns(lines.get(0));
        resize(newRows, newCols);

        boolean foundS = false;
        boolean foundG = false;
        for (int r = 0; r < newRows; r++) {
            String rowStr = lines.get(r);
            int len = rowStr.length();
            int c = 0;
            int pos = 0;
            while (pos < len && c < newCols) {
                int comma = rowStr.indexOf(',', pos);
                if (comma < 0) comma = len;
                int s = pos;
                int e = comma;
                while (s < e && rowStr.charAt(s) <= ' ') s++;
                while (e > s && rowStr.charAt(e - 1) <= ' ') e--;

                if (s < e) {
                    char first = rowStr.charAt(s);
                    if (e - s == 1 && (first == 'S' || first == 's')) {
                        cells[idx(r, c)] = Terrain.GRASS;
                        startR = r;
                        startC = c;
                        foundS = true;
                    } else if (e - s == 1 && (first == 'G' || first == 'g')) {
                        cells[idx(r, c)] = Terrain.GRASS;
                        goalR = r;
                        goalC = c;
                        foundG = true;
                    } else {
                        int val = parseFastInt(rowStr, s, e);
                        setCustomWeight(r, c, val);
                    }
                }
                c++;
                pos = comma + 1;
            }
        }

        if (!foundS) {
            int[] s = findNearestWalkable(newRows / 3, newCols / 3, true);
            startR = s[0];
            startC = s[1];
        }
        if (!foundG) {
            int[] g = findNearestWalkable((newRows * 2) / 3, (newCols * 2) / 3, true);
            goalR = g[0];
            goalC = g[1];
        }
    }

    private static int countCsvColumns(String line) {
        int cols = 1;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == ',') cols++;
        }
        return cols;
    }

    private static int parseFastInt(String s, int start, int end) {
        int sign = 1;
        int i = start;
        if (s.charAt(i) == '-') {
            sign = -1;
            i++;
        } else if (s.charAt(i) == '+') {
            i++;
        }
        int acc = 0;
        for (; i < end; i++) {
            char ch = s.charAt(i);
            if (ch < '0' || ch > '9') return -1;
            acc = acc * 10 + (ch - '0');
        }
        return sign * acc;
    }

    /**
     * Breadth-first search snapping (targetR, targetC) to the nearest walkable cell.
     * When {@code preferUnitCostRoad} is true, searches for a unit-cost road cell (cost == 1) first.
     */
    public int[] findNearestWalkable(int targetR, int targetC, boolean preferUnitCostRoad) {
        int sr = Math.max(0, Math.min(rows - 1, targetR));
        int sc = Math.max(0, Math.min(cols - 1, targetC));
        if (preferUnitCostRoad && getCost(sr, sc) == 1) {
            return new int[]{sr, sc};
        }
        if (!preferUnitCostRoad && !isBlocked(sr, sc)) {
            return new int[]{sr, sc};
        }

        boolean[] seen = new boolean[rows * cols];
        Queue<int[]> q = new ArrayDeque<>();
        q.add(new int[]{sr, sc});
        seen[idx(sr, sc)] = true;
        int[] fallbackWalkable = null;
        int[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

        while (!q.isEmpty()) {
            int[] cur = q.poll();
            int r = cur[0], c = cur[1];
            int cost = getCost(r, c);
            if (cost > 0) {
                if (!preferUnitCostRoad || cost == 1) {
                    return cur;
                }
                if (fallbackWalkable == null) {
                    fallbackWalkable = cur;
                }
            }
            for (int[] d : dirs) {
                int nr = r + d[0], nc = c + d[1];
                if (inBounds(nr, nc)) {
                    int ni = idx(nr, nc);
                    if (!seen[ni]) {
                        seen[ni] = true;
                        q.add(new int[]{nr, nc});
                    }
                }
            }
        }
        return fallbackWalkable != null ? fallbackWalkable : new int[]{sr, sc};
    }

    /** Exports current grid to CSV format (weights: 1=Grass, 4=Water, -1=Blocked, S=Start, G=Goal). */
    public String toCsv() {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (c > 0) sb.append(',');
                if (r == startR && c == startC) {
                    sb.append('S');
                } else if (r == goalR && c == goalC) {
                    sb.append('G');
                } else {
                    int cost = getCost(r, c);
                    sb.append(cost);
                }
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /** Exports current grid to ASCII format (. = Grass, ~ = Water, # = Stone, S = Start, G = Goal). */
    public String toAscii() {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (r == startR && c == startC) {
                    sb.append('S');
                } else if (r == goalR && c == goalC) {
                    sb.append('G');
                } else {
                    Terrain t = get(r, c);
                    if (t == Terrain.STONE) sb.append('#');
                    else if (t == Terrain.WATER) sb.append('~');
                    else {
                        int cost = getCost(r, c);
                        sb.append(cost > 1 && cost <= 9 ? (char) ('0' + cost) : '.');
                    }
                }
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /**
     * Parses either CSV or ASCII grid format:
     * CSV tokens: S, G, #/-1/0 (blocked), or positive integers (1, 4, etc.)
     * ASCII chars: S, G, #/X (blocked), ~/W (water=4), ./1 (grass=1), 2..9 (custom weight)
     */
    public void loadFromText(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Grid text is empty.");
        }
        String[] rawLines = text.strip().split("\\R+");
        java.util.List<String[]> parsedRows = new java.util.ArrayList<>();
        boolean csvMode = text.contains(",") || text.contains(";");

        for (String line : rawLines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("//")) continue;
            if (csvMode || trimmed.contains(" ")) {
                String[] tokens = trimmed.split("[,;\\s]+");
                parsedRows.add(tokens);
            } else {
                String[] tokens = new String[trimmed.length()];
                for (int i = 0; i < trimmed.length(); i++) {
                    tokens[i] = String.valueOf(trimmed.charAt(i));
                }
                parsedRows.add(tokens);
            }
        }

        if (parsedRows.isEmpty()) {
            throw new IllegalArgumentException("No valid grid rows found.");
        }
        int newRows = parsedRows.size();
        int newCols = parsedRows.stream().mapToInt(a -> a.length).max().orElse(0);
        if (newRows < 1 || newCols < 2) {
            throw new IllegalArgumentException("Grid must have at least 2 columns.");
        }
        if (newRows == 1) {
            // Pad to 2 rows so detours remain possible if needed, or preserve exact 1-row?
            // Let's allow 1+ rows safely if needed, or resize directly:
            this.rows = 1;
            this.cols = newCols;
            this.cells = new Terrain[newCols];
            this.customCosts = new int[newCols];
            Arrays.fill(this.cells, Terrain.GRASS);
        } else {
            resize(newRows, newCols);
        }

        boolean foundS = false, foundG = false;
        for (int r = 0; r < newRows; r++) {
            String[] rowTokens = parsedRows.get(r);
            for (int c = 0; c < rowTokens.length; c++) {
                String tok = rowTokens[c].trim().toUpperCase();
                if (tok.equals("S")) {
                    cells[idx(r, c)] = Terrain.GRASS;
                    startR = r;
                    startC = c;
                    foundS = true;
                } else if (tok.equals("G")) {
                    cells[idx(r, c)] = Terrain.GRASS;
                    goalR = r;
                    goalC = c;
                    foundG = true;
                } else if (tok.equals("#") || tok.equals("X") || tok.equals("B") || tok.equals("-1") || tok.equals("0")) {
                    cells[idx(r, c)] = Terrain.STONE;
                } else if (tok.equals("~") || tok.equals("W")) {
                    cells[idx(r, c)] = Terrain.WATER;
                } else if (tok.equals(".")) {
                    cells[idx(r, c)] = Terrain.GRASS;
                } else {
                    try {
                        int weight = Integer.parseInt(tok);
                        setCustomWeight(r, c, weight);
                    } catch (NumberFormatException ex) {
                        cells[idx(r, c)] = Terrain.GRASS;
                    }
                }
            }
        }
        if (!foundS) {
            startR = 0;
            startC = 0;
            cells[idx(startR, startC)] = Terrain.GRASS;
        }
        if (!foundG) {
            goalR = rows - 1;
            goalC = cols - 1;
            cells[idx(goalR, goalC)] = Terrain.GRASS;
        }
    }
}
