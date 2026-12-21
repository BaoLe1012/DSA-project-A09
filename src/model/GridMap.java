package model;

import java.util.Arrays;

public class GridMap {
    public final int rows, cols;
    public final Terrain[] cells;
    public int startR = 2, startC = 2;
    public int goalR = 20, goalC = 32;

    public GridMap(int rows, int cols) {
        this.rows = rows;
        this.cols = cols;
        this.cells = new Terrain[rows * cols];
        reset();
    }

    // reset grass
    public void reset() {
        Arrays.fill(this.cells, Terrain.GRASS);
    }

    public int idx(int r, int c) { return r * cols + c; }

    public boolean inBounds(int r, int c) { return r >= 0 && r < rows && c >= 0 && c < cols; }

    public Terrain get(int r, int c) { return cells[idx(r, c)]; }

    public void set(int r, int c, Terrain t) {
        if (!inBounds(r, c)) return;
        if ((r == startR && c == startC) || (r == goalR && c == goalC)) return;
        cells[idx(r, c)] = t;
    }

    public void setStart(int r, int c) {
        if (inBounds(r, c) && get(r, c) != Terrain.STONE && !(r == goalR && c == goalC)) {
            startR = r; startC = c;
        }
    }

    public void setGoal(int r, int c) {
        if (inBounds(r, c) && get(r, c) != Terrain.STONE && !(r == startR && c == startC)) {
            goalR = r; goalC = c;
        }
    }
}
