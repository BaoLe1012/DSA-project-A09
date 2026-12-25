package ui;

import model.Agent;
import model.GridMap;
import model.Landmark;
import model.SearchResult;
import model.Terrain;
import simulation.SimulationEngine;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Interactive, auto-scaling & zoomable 2D Game Map Canvas.
 * Supports:
 * - Pre-scaled high-FPS sprite caching (JoJo Morioh sprites) + Clean Tactical Tile view
 * - Direct drag-and-drop of Start (S) & Goal (G), left-drag painting, right-drag quick erase
 * - Mouse-wheel zoom, middle/Shift-drag pan, and auto-fit scaling up to 500x500 grids
 * - Landmark logo pins for large campus maps with road-snapped endpoint selection
 * - Step-by-step search expansion animation (Explored gradient + Frontier cyan outline + g/h/f HUD)
 * - Smoothly interpolated NPC movement, animated directional route overlay, and reactive reroute rings
 */
public class MapPanel extends JPanel {

    public enum Tool { START, GOAL, GRASS, WATER, STONE }

    private final GridMap map;
    private SimulationEngine engine;
    private SearchResult activeResult = new SearchResult();
    private Tool currentTool = Tool.STONE;
    private int brushRadius = 0; // 0 => 1x1, 1 => 3x3
    private final Runnable onMapChanged;

    // View transform (auto-fit or manual zoom/pan)
    private boolean autoFit = true;
    private double zoomCellSize = 26.0;
    private double panX = 24.0;
    private double panY = 24.0;
    private Point lastPanMouse = null;

    // Direct endpoint dragging state
    private Tool draggingEndpoint = null;
    private int hoverRow = -1;
    private int hoverCol = -1;
    private Landmark hoveredLandmark = null;
    private final Map<Landmark, Rectangle> landmarkHitBoxes = new HashMap<>();

    // Visual layer toggles
    private boolean useGameSprites = true;
    private boolean showSearchOverlay = true;
    private boolean showCellScores = false;
    private boolean showGridLines = true;

    // Step-by-step search wave animation (-1 means show full search result)
    private int searchStepLimit = -1;
    private float dashPhase = 0f;

    // Raw & pre-scaled sprite caches for fast 60 FPS rendering
    private final Image rawStartImg;
    private final Image rawGoalImg;
    private int cachedSpriteSize = -1;
    private final Map<Terrain, BufferedImage> scaledTerrainCache = new EnumMap<>(Terrain.class);
    private BufferedImage scaledStartImg;
    private BufferedImage scaledGoalImg;

    // Fast 1px-per-cell raster cache for large 500x500 tactical maps
    private BufferedImage cachedTacticalRaster;
    private int cachedRasterRows = -1;
    private int cachedRasterCols = -1;
    private long cachedRasterHash = Long.MIN_VALUE;
    private final Color[] heatGradientCache = buildHeatGradientCache();

    public MapPanel(GridMap map, Runnable onMapChanged) {
        this.map = map;
        this.onMapChanged = onMapChanged;
        setBackground(UiTheme.BG_ROOT);
        setPreferredSize(new Dimension(920, 640));

        this.rawStartImg = loadImage("assets/start.png");
        this.rawGoalImg = loadImage("assets/goal.png");

        MouseAdapter mouseHandler = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                if (SwingUtilities.isMiddleMouseButton(e) || (e.isShiftDown() && SwingUtilities.isLeftMouseButton(e))) {
                    autoFit = false;
                    lastPanMouse = e.getPoint();
                    setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                    return;
                }

                // Landmark pin interaction (Start/Goal tool click, Alt+Click -> Start, Double-Click -> Goal)
                if (SwingUtilities.isLeftMouseButton(e)
                        && (engine == null || engine.getMode() == SimulationEngine.Mode.SINGLE_NPC)) {
                    Landmark hitLm = findLandmarkAtScreen(e.getX(), e.getY());
                    if (hitLm != null) {
                        if (currentTool == Tool.START || e.isAltDown()) {
                            map.setStart(hitLm.roadRow, hitLm.roadCol);
                            notifyEdited(hitLm.roadRow, hitLm.roadCol,
                                    "Set Start to " + hitLm.name + " road (" + hitLm.roadCol + "," + hitLm.roadRow + ")");
                            return;
                        } else if (currentTool == Tool.GOAL || e.getClickCount() >= 2) {
                            map.setGoal(hitLm.roadRow, hitLm.roadCol);
                            notifyEdited(hitLm.roadRow, hitLm.roadCol,
                                    "Set Goal to " + hitLm.name + " road (" + hitLm.roadCol + "," + hitLm.roadRow + ")");
                            return;
                        }
                    }
                }

                Point cell = screenToCell(e.getX(), e.getY());
                if (cell == null || !map.inBounds(cell.y, cell.x)) return;

                // In Swarm mode, clicking on an NPC selects it for path/trace inspection
                if (engine != null && engine.getMode() == SimulationEngine.Mode.MULTI_SWARM
                        && SwingUtilities.isLeftMouseButton(e) && e.isControlDown()) {
                    selectAgentAt(cell.y, cell.x);
                    return;
                }

                // Direct drag-and-drop convenience on Start or Goal in Single-NPC mode
                if (SwingUtilities.isLeftMouseButton(e)
                        && (engine == null || engine.getMode() == SimulationEngine.Mode.SINGLE_NPC)) {
                    if (isNearEndpointScreen(e.getX(), e.getY(), map.startC, map.startR)) {
                        draggingEndpoint = Tool.START;
                        return;
                    } else if (isNearEndpointScreen(e.getX(), e.getY(), map.goalC, map.goalR)) {
                        draggingEndpoint = Tool.GOAL;
                        return;
                    }
                }

                applyMouseEdit(e, cell.y, cell.x);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                updateHover(e.getX(), e.getY());
                if (lastPanMouse != null) {
                    panX += e.getX() - lastPanMouse.x;
                    panY += e.getY() - lastPanMouse.y;
                    lastPanMouse = e.getPoint();
                    repaint();
                    return;
                }
                Point cell = screenToCell(e.getX(), e.getY());
                if (cell == null || !map.inBounds(cell.y, cell.x)) return;

                if (draggingEndpoint != null) {
                    if (draggingEndpoint == Tool.START && !(cell.y == map.startR && cell.x == map.startC)) {
                        map.setStart(cell.y, cell.x);
                        notifyEdited(cell.y, cell.x, "Moved Start to (" + cell.x + "," + cell.y + ")");
                    } else if (draggingEndpoint == Tool.GOAL && !(cell.y == map.goalR && cell.x == map.goalC)) {
                        map.setGoal(cell.y, cell.x);
                        notifyEdited(cell.y, cell.x, "Moved Goal to (" + cell.x + "," + cell.y + ")");
                    }
                    return;
                }

                applyMouseEdit(e, cell.y, cell.x);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                lastPanMouse = null;
                draggingEndpoint = null;
                setCursor(Cursor.getDefaultCursor());
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                updateHover(e.getX(), e.getY());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hoverRow = -1;
                hoverCol = -1;
                hoveredLandmark = null;
                repaint();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                int cellPxBefore = computeCellSize();
                double oldSize = autoFit ? cellPxBefore : zoomCellSize;
                if (autoFit) {
                    Point origin = computeMapOrigin(cellPxBefore);
                    panX = origin.x;
                    panY = origin.y;
                    autoFit = false;
                }
                boolean zoomIn = e.getPreciseWheelRotation() < 0;
                double newSize;
                if (zoomIn) {
                    newSize = Math.min(72.0, Math.max(oldSize + 1.0, oldSize * 1.18));
                } else {
                    newSize = Math.max(1.0, oldSize / 1.18);
                }

                // Zoom centered on mouse cursor
                double relX = (e.getX() - panX) / oldSize;
                double relY = (e.getY() - panY) / oldSize;
                zoomCellSize = newSize;
                panX = e.getX() - relX * newSize;
                panY = e.getY() - relY * newSize;
                repaint();
            }
        };

        addMouseListener(mouseHandler);
        addMouseMotionListener(mouseHandler);
        addMouseWheelListener(mouseHandler);
    }

    public void setSimulationEngine(SimulationEngine engine) {
        this.engine = engine;
    }

    private Image loadImage(String path) {
        String[] candidates = {path, "../" + path, "map-scan/" + path};
        for (String c : candidates) {
            try {
                File f = new File(c);
                if (f.exists()) return ImageIO.read(f);
            } catch (IOException ignored) {}
        }
        return null;
    }

    public void setCurrentTool(Tool tool) { this.currentTool = tool; }
    public Tool getCurrentTool() { return currentTool; }

    public void setBrushRadius(int radius) { this.brushRadius = Math.max(0, Math.min(3, radius)); }
    public int getBrushRadius() { return brushRadius; }

    public void setUseGameSprites(boolean useGameSprites) {
        this.useGameSprites = useGameSprites;
        repaint();
    }
    public boolean isUseGameSprites() { return useGameSprites; }

    public void setShowSearchOverlay(boolean show) {
        this.showSearchOverlay = show;
        repaint();
    }
    public boolean isShowSearchOverlay() { return showSearchOverlay; }

    public void setShowCellScores(boolean show) {
        this.showCellScores = show;
        repaint();
    }
    public boolean isShowCellScores() { return showCellScores; }

    public void setShowGridLines(boolean show) {
        this.showGridLines = show;
        repaint();
    }

    public void setSearchStepLimit(int limit) {
        this.searchStepLimit = limit;
        repaint();
    }
    public int getSearchStepLimit() { return searchStepLimit; }

    public void fitToViewport() {
        this.autoFit = true;
        repaint();
    }

    public void advanceDashAnimation() {
        dashPhase = (dashPhase + 0.9f) % 24.0f;
    }

    public void setSearchResult(SearchResult res) {
        this.activeResult = (res != null) ? res : new SearchResult();
        this.searchStepLimit = -1;
        repaint();
    }

    private void selectAgentAt(int r, int c) {
        if (engine == null) return;
        for (Agent a : engine.getAgents()) {
            if (a.row == r && a.col == c) {
                engine.setSelectedAgent(a);
                if (a.lastSearchResult != null) {
                    this.activeResult = a.lastSearchResult;
                }
                engine.logEvent("Inspecting " + a.name + " at (" + c + "," + r + ") -> Goal (" + a.goalC + "," + a.goalR + ")");
                repaint();
                return;
            }
        }
    }

    private static Color[] buildHeatGradientCache() {
        Color[] arr = new Color[24];
        for (int i = 0; i < arr.length; i++) {
            float ratio = i / (float) (arr.length - 1);
            int rCol = (int) (56 + ratio * (255 - 56));
            int gCol = (int) (189 + ratio * (209 - 189));
            int bCol = (int) (248 - ratio * 150);
            arr[i] = new Color(rCol, gCol, bCol, 118);
        }
        return arr;
    }

    private Landmark findLandmarkAtScreen(int sx, int sy) {
        if (map.getLandmarks().isEmpty()) return null;
        for (Landmark lm : map.getLandmarks()) {
            Rectangle box = landmarkHitBoxes.get(lm);
            if (box != null && box.contains(sx, sy)) {
                return lm;
            }
        }
        return null;
    }

    private boolean isNearEndpointScreen(int sx, int sy, int col, int row) {
        int cellPx = computeCellSize();
        Point origin = computeMapOrigin(cellPx);
        int cx = origin.x + col * cellPx + cellPx / 2;
        int cy = origin.y + row * cellPx + cellPx / 2;
        int hitRadius = Math.max(cellPx / 2 + 1, 8);
        return Math.abs(sx - cx) <= hitRadius && Math.abs(sy - cy) <= hitRadius;
    }

    private void updateHover(int mx, int my) {
        Landmark hitLm = findLandmarkAtScreen(mx, my);
        Point cell = screenToCell(mx, my);
        int nr = (cell != null && map.inBounds(cell.y, cell.x)) ? cell.y : -1;
        int nc = (cell != null && map.inBounds(cell.y, cell.x)) ? cell.x : -1;
        if (nr != hoverRow || nc != hoverCol || hitLm != hoveredLandmark) {
            hoverRow = nr;
            hoverCol = nc;
            hoveredLandmark = hitLm;
            repaint();
        }
    }

    private void applyMouseEdit(MouseEvent e, int r, int c) {
        // Right mouse button quick-erases obstacles to Grass (unblock)
        if (SwingUtilities.isRightMouseButton(e)) {
            boolean changed = false;
            for (int dr = -brushRadius; dr <= brushRadius; dr++) {
                for (int dc = -brushRadius; dc <= brushRadius; dc++) {
                    int tr = r + dr, tc = c + dc;
                    if (map.inBounds(tr, tc) && map.get(tr, tc) != Terrain.GRASS) {
                        map.set(tr, tc, Terrain.GRASS);
                        changed = true;
                    }
                }
            }
            if (changed) {
                notifyEdited(r, c, "Unblocked (" + c + "," + r + ")");
            }
            return;
        }

        // Left click in Swarm mode on an NPC without stone brush or with click selects NPC if not changing tile
        if (currentTool == Tool.START) {
            if (!(r == map.startR && c == map.startC) && !map.isBlocked(r, c)) {
                map.setStart(r, c);
                notifyEdited(r, c, "Set Start (" + c + "," + r + ")");
            }
            return;
        }
        if (currentTool == Tool.GOAL) {
            if (!(r == map.goalR && c == map.goalC) && !map.isBlocked(r, c)) {
                map.setGoal(r, c);
                notifyEdited(r, c, "Set Goal (" + c + "," + r + ")");
            }
            return;
        }

        Terrain target = switch (currentTool) {
            case GRASS -> Terrain.GRASS;
            case WATER -> Terrain.WATER;
            case STONE -> Terrain.STONE;
            default -> Terrain.STONE;
        };

        boolean changed = false;
        for (int dr = -brushRadius; dr <= brushRadius; dr++) {
            for (int dc = -brushRadius; dc <= brushRadius; dc++) {
                int tr = r + dr, tc = c + dc;
                if (!map.inBounds(tr, tc)) continue;
                if ((tr == map.startR && tc == map.startC) || (tr == map.goalR && tc == map.goalC)) continue;
                if (map.get(tr, tc) != target) {
                    if (target == Terrain.STONE) {
                        changed |= map.block(tr, tc);
                    } else {
                        map.set(tr, tc, target);
                        changed = true;
                    }
                }
            }
        }

        if (changed) {
            String action = (target == Terrain.STONE ? "Blocked " : "Set " + target.name() + " at ")
                    + "(" + c + "," + r + ")";
            notifyEdited(r, c, action);
        }
    }

    private void notifyEdited(int r, int c, String description) {
        this.searchStepLimit = -1;
        if (engine != null) {
            engine.onMapEdited(r, c, description);
            this.activeResult = engine.getLastPrimaryResult();
        }
        if (onMapChanged != null) {
            onMapChanged.run();
        }
        repaint();
    }

    private int computeCellSize() {
        if (!autoFit) {
            return Math.max(1, (int) Math.round(zoomCellSize));
        }
        int pad = (map.cols >= 300 || map.rows >= 300) ? 16 : 38;
        int availW = Math.max(120, getWidth() - pad * 2);
        int availH = Math.max(120, getHeight() - pad * 2);
        int fit = Math.min(availW / Math.max(1, map.cols), availH / Math.max(1, map.rows));
        return Math.max(1, Math.min(58, fit));
    }

    private Point computeMapOrigin(int cellPx) {
        if (!autoFit) {
            return new Point((int) Math.round(panX), (int) Math.round(panY));
        }
        int totalW = map.cols * cellPx;
        int totalH = map.rows * cellPx;
        int ox = Math.max(14, (getWidth() - totalW) / 2);
        int oy = Math.max(18, (getHeight() - totalH) / 2);
        return new Point(ox, oy);
    }

    private Point screenToCell(int sx, int sy) {
        int cellPx = computeCellSize();
        Point origin = computeMapOrigin(cellPx);
        int gx = sx - origin.x;
        int gy = sy - origin.y;
        if (gx < 0 || gy < 0) return null;
        int col = gx / cellPx;
        int row = gy / cellPx;
        return new Point(col, row);
    }

    private BufferedImage ensureTacticalRaster() {
        long hash = map.rows * 100003L + map.cols;
        Terrain[] cells = map.cells;
        for (int i = 0; i < cells.length; i++) {
            hash = hash * 31L + cells[i].ordinal();
        }
        if (cachedTacticalRaster != null
                && cachedRasterRows == map.rows
                && cachedRasterCols == map.cols
                && cachedRasterHash == hash) {
            return cachedTacticalRaster;
        }
        BufferedImage img = new BufferedImage(map.cols, map.rows, BufferedImage.TYPE_INT_RGB);
        int[] rgb = new int[cells.length];
        for (int i = 0; i < cells.length; i++) {
            rgb[i] = switch (cells[i]) {
                case GRASS -> 0x2E7D52;
                case WATER -> 0x0E8AB2;
                case STONE -> 0x182232;
            };
        }
        img.setRGB(0, 0, map.cols, map.rows, rgb, 0, map.cols);
        cachedTacticalRaster = img;
        cachedRasterRows = map.rows;
        cachedRasterCols = map.cols;
        cachedRasterHash = hash;
        return img;
    }

    private void ensureScaledSprites(int cellPx) {
        if (cellPx < 10 || cachedSpriteSize == cellPx) return;
        cachedSpriteSize = cellPx;
        scaledTerrainCache.clear();

        // Pre-composite each terrain tile so transparent PNGs (Aqua Necklace / Angelo Rock) look crisp!
        BufferedImage grassBase = createScaledTile(Terrain.GRASS.image, new Color(34, 87, 52), cellPx, false);
        scaledTerrainCache.put(Terrain.GRASS, grassBase);

        BufferedImage waterTile = new BufferedImage(cellPx, cellPx, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gw = waterTile.createGraphics();
        gw.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        gw.setColor(new Color(14, 116, 144));
        gw.fillRect(0, 0, cellPx, cellPx);
        gw.setColor(new Color(56, 189, 248, 80));
        gw.fillRect(0, cellPx / 3, cellPx, Math.max(2, cellPx / 5));
        if (Terrain.WATER.image != null) {
            gw.drawImage(Terrain.WATER.image, 1, 1, cellPx - 2, cellPx - 2, null);
        }
        gw.dispose();
        scaledTerrainCache.put(Terrain.WATER, waterTile);

        BufferedImage stoneTile = new BufferedImage(cellPx, cellPx, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gs = stoneTile.createGraphics();
        gs.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        if (grassBase != null) {
            gs.drawImage(grassBase, 0, 0, null);
        }
        gs.setColor(new Color(30, 41, 59, 210));
        gs.fillRect(0, 0, cellPx, cellPx);
        if (Terrain.STONE.image != null) {
            gs.drawImage(Terrain.STONE.image, 1, 1, cellPx - 2, cellPx - 2, null);
        }
        gs.dispose();
        scaledTerrainCache.put(Terrain.STONE, stoneTile);

        scaledStartImg = rawStartImg != null ? createScaledTile(rawStartImg, null, cellPx, true) : null;
        scaledGoalImg = rawGoalImg != null ? createScaledTile(rawGoalImg, null, cellPx, true) : null;
    }

    private BufferedImage createScaledTile(Image src, Color fallbackBg, int size, boolean transparent) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = out.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (!transparent && fallbackBg != null) {
            g2.setColor(fallbackBg);
            g2.fillRect(0, 0, size, size);
        }
        if (src != null) {
            g2.drawImage(src, 0, 0, size, size, null);
        }
        g2.dispose();
        return out;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int cellPx = computeCellSize();
        Point origin = computeMapOrigin(cellPx);
        int ox = origin.x;
        int oy = origin.y;
        int mapW = map.cols * cellPx;
        int mapH = map.rows * cellPx;

        // Subtle outer board glow / shadow frame
        g2.setColor(new Color(0, 0, 0, 120));
        g2.fillRoundRect(ox - 4, oy - 4, mapW + 12, mapH + 12, 10, 10);
        g2.setColor(UiTheme.BORDER);
        g2.drawRoundRect(ox - 2, oy - 2, mapW + 3, mapH + 3, 6, 6);

        // Coordinate rulers along top and left edges when cells are readable
        if (cellPx >= 18) {
            drawCoordinateRulers(g2, ox, oy, cellPx);
        }

        // Clip visible cell bounds so even 500x500 zoomed-in maps render instantaneously!
        int cMin = Math.max(0, (0 - ox) / cellPx);
        int cMax = Math.min(map.cols - 1, (getWidth() - ox) / cellPx + 1);
        int rMin = Math.max(0, (0 - oy) / cellPx);
        int rMax = Math.min(map.rows - 1, (getHeight() - oy) / cellPx + 1);

        boolean renderSprites = useGameSprites && cellPx >= 12;
        if (renderSprites) {
            ensureScaledSprites(cellPx);
        }

        // 1. Base Terrain Grid (fast raster blit for dense 500x500 views, per-tile detail when zoomed in)
        if (!renderSprites && cellPx <= 6) {
            BufferedImage raster = ensureTacticalRaster();
            Object prevInterp = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.drawImage(raster, ox, oy, mapW, mapH, null);
            if (prevInterp != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, prevInterp);
            }
        } else {
            for (int r = rMin; r <= rMax; r++) {
                int py = oy + r * cellPx;
                for (int c = cMin; c <= cMax; c++) {
                    int px = ox + c * cellPx;
                    Terrain t = map.get(r, c);
                    if (renderSprites) {
                        BufferedImage tile = scaledTerrainCache.get(t);
                        if (tile != null) {
                            g2.drawImage(tile, px, py, null);
                        } else {
                            paintTacticalTile(g2, t, px, py, cellPx);
                        }
                    } else {
                        paintTacticalTile(g2, t, px, py, cellPx);
                    }

                    // Custom positive weight badge if imported from CSV (>1 and !=4)
                    if (cellPx >= 20 && t != Terrain.STONE) {
                        int w = map.getCost(r, c);
                        if (w != 1 && w != 4) {
                            g2.setColor(new Color(15, 23, 42, 180));
                            g2.fillRoundRect(px + 2, py + 2, 14, 13, 4, 4);
                            g2.setColor(UiTheme.ACCENT_AMBER);
                            g2.setFont(UiTheme.FONT_SMALL);
                            g2.drawString(String.valueOf(w), px + 5, py + 12);
                        }
                    }
                }
            }
        }

        // 2. Search Inspection Overlay (Explored Closed Set + Considered Open Set + g/h/f scores)
        if (showSearchOverlay && activeResult != null) {
            paintSearchOverlay(g2, ox, oy, cellPx, rMin, rMax, cMin, cMax);
        }

        // 3. Subtle Grid Lines
        if (showGridLines && cellPx >= 7) {
            g2.setColor(new Color(255, 255, 255, cellPx >= 18 ? 35 : 18));
            g2.setStroke(new BasicStroke(1f));
            for (int r = rMin; r <= rMax + 1 && r <= map.rows; r++) {
                int y = oy + r * cellPx;
                g2.drawLine(ox + cMin * cellPx, y, ox + Math.min(map.cols, cMax + 1) * cellPx, y);
            }
            for (int c = cMin; c <= cMax + 1 && c <= map.cols; c++) {
                int x = ox + c * cellPx;
                g2.drawLine(x, oy + rMin * cellPx, x, oy + Math.min(map.rows, rMax + 1) * cellPx);
            }
        }

        // 4. Highlight Dynamic Moving Obstacles
        if (engine != null && engine.isMovingObstaclesEnabled()) {
            g2.setColor(UiTheme.ACCENT_AMBER);
            g2.setStroke(new BasicStroke(Math.max(1.5f, cellPx * 0.08f)));
            for (SimulationEngine.MovingObstacle mo : engine.getMovingObstacles()) {
                int px = ox + mo.col * cellPx;
                int py = oy + mo.row * cellPx;
                int sz = Math.max(4, cellPx - 2);
                g2.drawRoundRect(px + 1, py + 1, sz, sz, 5, 5);
            }
        }

        // 5. Routes, Landmarks & Agents (Single-NPC vs Multi-NPC Swarm)
        if (engine != null && engine.getMode() == SimulationEngine.Mode.MULTI_SWARM) {
            paintSwarmRoutesAndAgents(g2, ox, oy, cellPx);
            paintLandmarks(g2, ox, oy, cellPx);
        } else {
            paintSingleModeRouteAndEntities(g2, ox, oy, cellPx, renderSprites);
        }

        // 6. Brush Hover Reticle
        if (hoverRow >= 0 && hoverCol >= 0 && hoveredLandmark == null) {
            paintHoverBrush(g2, ox, oy, cellPx);
        }

        // 7. Floating HUD Banners & Cell Inspector Pill
        paintFloatingHud(g2, cellPx);

        g2.dispose();
    }

    private void drawCoordinateRulers(Graphics2D g2, int ox, int oy, int cellPx) {
        g2.setFont(new Font("Monospaced", Font.PLAIN, 10));
        g2.setColor(UiTheme.TEXT_DIM);
        int step = cellPx >= 28 ? 2 : 5;
        for (int c = 0; c < map.cols; c += step) {
            String s = String.valueOf(c);
            g2.drawString(s, ox + c * cellPx + 3, oy - 6);
        }
        for (int r = 0; r < map.rows; r += step) {
            String s = String.valueOf(r);
            g2.drawString(s, Math.max(2, ox - 20), oy + r * cellPx + cellPx / 2 + 4);
        }
    }

    private void paintTacticalTile(Graphics2D g2, Terrain t, int px, int py, int cellPx) {
        switch (t) {
            case GRASS -> {
                g2.setColor(new Color(46, 125, 82));
                g2.fillRect(px, py, cellPx, cellPx);
            }
            case WATER -> {
                g2.setColor(new Color(14, 138, 178));
                g2.fillRect(px, py, cellPx, cellPx);
                if (cellPx >= 10) {
                    g2.setColor(new Color(56, 189, 248, 75));
                    g2.drawLine(px + 2, py + cellPx / 2, px + cellPx - 3, py + cellPx / 2);
                }
            }
            case STONE -> {
                g2.setColor(new Color(24, 34, 50));
                g2.fillRect(px, py, cellPx, cellPx);
                if (cellPx >= 8) {
                    g2.setColor(new Color(45, 58, 78));
                    g2.fillRect(px + 1, py + 1, cellPx - 2, Math.max(1, cellPx / 4));
                }
            }
        }
    }

    private void paintSearchOverlay(
            Graphics2D g2, int ox, int oy, int cellPx, int rMin, int rMax, int cMin, int cMax) {
        List<Point> order = activeResult.visitedOrder;
        int totalVisited = order.isEmpty() ? activeResult.visited.size() : order.size();
        int limit = (searchStepLimit >= 0) ? Math.min(searchStepLimit, totalVisited) : totalVisited;

        // Considered / Open Frontier cells (subtle cyan tint)
        if (searchStepLimit < 0 && cellPx >= 5) {
            g2.setColor(new Color(56, 189, 248, 55));
            for (Point fp : activeResult.frontier) {
                if (fp.y < rMin || fp.y > rMax || fp.x < cMin || fp.x > cMax) continue;
                int px = ox + fp.x * cellPx;
                int py = oy + fp.y * cellPx;
                g2.fillRect(px, py, cellPx, cellPx);
                if (cellPx >= 12) {
                    g2.setColor(new Color(56, 189, 248, 150));
                    g2.drawRect(px + 1, py + 1, cellPx - 3, cellPx - 3);
                    g2.setColor(new Color(56, 189, 248, 55));
                }
            }
        }

        // Explored / Closed cells with progression heat color
        if (!order.isEmpty()) {
            int maxBucket = heatGradientCache.length - 1;
            Color lastColor = null;
            for (int i = 0; i < limit; i++) {
                Point p = order.get(i);
                if (p.y < rMin || p.y > rMax || p.x < cMin || p.x > cMax) continue;
                int bucket = totalVisited > 1 ? (int) ((i * (long) maxBucket) / (totalVisited - 1)) : 0;
                Color c = heatGradientCache[bucket];
                if (c != lastColor) {
                    g2.setColor(c);
                    lastColor = c;
                }
                int px = ox + p.x * cellPx;
                int py = oy + p.y * cellPx;
                g2.fillRect(px, py, cellPx, cellPx);

                // Highlight latest wave head during step-by-step animation
                if (searchStepLimit >= 0 && i == limit - 1) {
                    g2.setColor(Color.WHITE);
                    g2.setStroke(new BasicStroke(2f));
                    int sz = Math.max(2, cellPx - 2);
                    g2.drawRect(px + 1, py + 1, sz, sz);
                    lastColor = null;
                }

                // Draw f-cost (and g+h when zoomed in)
                if (showCellScores && cellPx >= 26) {
                    int[] ghf = activeResult.cellScores.get(p);
                    if (ghf != null) {
                        g2.setColor(Color.WHITE);
                        g2.setFont(new Font("SansSerif", Font.BOLD, cellPx >= 38 ? 11 : 9));
                        g2.drawString(String.valueOf(ghf[2]), px + 3, py + 11);
                        if (cellPx >= 42) {
                            g2.setColor(new Color(226, 232, 240));
                            g2.setFont(new Font("Monospaced", Font.PLAIN, 9));
                            g2.drawString(ghf[0] + "+" + ghf[1], px + 3, py + cellPx - 4);
                        }
                        lastColor = null;
                    }
                }
            }
        } else {
            g2.setColor(new Color(255, 209, 102, 120));
            for (Point p : activeResult.visited) {
                g2.fillRect(ox + p.x * cellPx, oy + p.y * cellPx, cellPx, cellPx);
            }
        }
    }

    private void paintLandmarks(Graphics2D g2, int ox, int oy, int cellPx) {
        landmarkHitBoxes.clear();
        List<Landmark> landmarks = map.getLandmarks();
        if (landmarks.isEmpty()) return;

        Object prevInterp = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        int boxSz = Math.max(30, Math.min(50, cellPx * 3 + 27));
        int stemH = 7;

        for (Landmark lm : landmarks) {
            int ax = ox + lm.col * cellPx + cellPx / 2;
            int ay = oy + lm.row * cellPx + cellPx / 2;
            if (ax < -80 || ax > getWidth() + 80 || ay < -80 || ay > getHeight() + 80) {
                continue;
            }

            boolean isStart = (engine == null || engine.getMode() == SimulationEngine.Mode.SINGLE_NPC)
                    && map.startR == lm.roadRow && map.startC == lm.roadCol;
            boolean isGoal = (engine == null || engine.getMode() == SimulationEngine.Mode.SINGLE_NPC)
                    && map.goalR == lm.roadRow && map.goalC == lm.roadCol;
            boolean isHovered = (lm == hoveredLandmark);

            Color borderCol = isStart ? new Color(20, 184, 166)
                    : isGoal ? new Color(245, 158, 11)
                    : isHovered ? Color.WHITE
                    : new Color(56, 189, 248);

            // Dotted link to road access point when zoomed in
            int rx = ox + lm.roadCol * cellPx + cellPx / 2;
            int ry = oy + lm.roadRow * cellPx + cellPx / 2;
            if (cellPx >= 3 && (Math.abs(rx - ax) > 2 || Math.abs(ry - ay) > 2)) {
                g2.setColor(new Color(borderCol.getRed(), borderCol.getGreen(), borderCol.getBlue(), 180));
                float[] dash = {3f, 3f};
                g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 4f, dash, 0f));
                g2.drawLine(ax, ay, rx, ry);
            }

            int bx = ax - boxSz / 2;
            int by = ay - stemH - boxSz;

            // Drop shadow
            g2.setColor(new Color(0, 0, 0, 145));
            g2.fillRoundRect(bx + 1, by + 2, boxSz, boxSz, 10, 10);

            // Pointer triangle stem
            Polygon pointer = new Polygon(
                    new int[]{ax - 5, ax + 5, ax},
                    new int[]{by + boxSz - 1, by + boxSz - 1, ay},
                    3);
            g2.setColor(borderCol);
            g2.fillPolygon(pointer);

            // White card frame so white-background university logos look crisp and clean
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(bx, by, boxSz, boxSz, 10, 10);

            if (lm.logoImage != null) {
                int pad = 3;
                int avail = boxSz - pad * 2;
                int iw = lm.logoImage.getWidth();
                int ih = lm.logoImage.getHeight();
                double scale = Math.min(avail / (double) iw, avail / (double) ih);
                int dw = Math.max(1, (int) Math.round(iw * scale));
                int dh = Math.max(1, (int) Math.round(ih * scale));
                int ix = bx + (boxSz - dw) / 2;
                int iy = by + (boxSz - dh) / 2;
                g2.drawImage(lm.logoImage, ix, iy, dw, dh, null);
            }

            // Colored pin border
            g2.setColor(borderCol);
            g2.setStroke(new BasicStroke(isStart || isGoal || isHovered ? 2.5f : 1.8f));
            g2.drawRoundRect(bx, by, boxSz, boxSz, 10, 10);

            // Campus anchor dot
            g2.fillOval(ax - 3, ay - 3, 6, 6);

            // Compact campus label pill underneath pin
            String tag = (cellPx >= 4 || isHovered) ? lm.name : lm.id;
            if (isStart) tag = "S • " + tag;
            else if (isGoal) tag = "G • " + tag;

            g2.setFont(new Font("SansSerif", Font.BOLD, 10));
            FontMetrics fm = g2.getFontMetrics();
            int tw = fm.stringWidth(tag) + 10;
            int th = 15;
            int tx = ax - tw / 2;
            int ty = ay + 4;

            g2.setColor(new Color(15, 23, 42, 225));
            g2.fillRoundRect(tx, ty, tw, th, 7, 7);
            g2.setColor(borderCol);
            g2.setStroke(new BasicStroke(1.1f));
            g2.drawRoundRect(tx, ty, tw, th, 7, 7);
            g2.setColor(Color.WHITE);
            g2.drawString(tag, tx + 5, ty + 11);

            landmarkHitBoxes.put(lm, new Rectangle(Math.min(bx, tx), by, Math.max(boxSz, tw), (ty + th) - by));
        }

        if (prevInterp != null) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, prevInterp);
        }
    }

    private void paintSingleModeRouteAndEntities(
            Graphics2D g2, int ox, int oy, int cellPx, boolean renderSprites) {
        // Draw active route if step-by-step search finished (or full mode)
        List<Point> route = activeResult != null ? activeResult.path : null;
        boolean showRouteNow = (searchStepLimit < 0)
                || (activeResult != null && searchStepLimit >= activeResult.visitedOrder.size());

        if (showRouteNow && route != null && route.size() >= 2) {
            Path2D.Float poly = new Path2D.Float();
            for (int i = 0; i < route.size(); i++) {
                Point p = route.get(i);
                float cx = ox + p.x * cellPx + cellPx / 2.0f;
                float cy = oy + p.y * cellPx + cellPx / 2.0f;
                if (i == 0) poly.moveTo(cx, cy);
                else poly.lineTo(cx, cy);
            }

            // Outer glow
            float strokeW = Math.max(2.6f, Math.min(7f, cellPx * 0.22f));
            g2.setColor(new Color(244, 63, 94, 110));
            g2.setStroke(new BasicStroke(strokeW * 2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(poly);

            // Core route line
            g2.setColor(new Color(251, 113, 133));
            g2.setStroke(new BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(poly);

            // Animated marching dashes showing movement direction
            if (cellPx >= 10) {
                g2.setColor(new Color(255, 255, 255, 210));
                float[] dash = {Math.max(4f, cellPx * 0.35f), Math.max(6f, cellPx * 0.45f)};
                g2.setStroke(new BasicStroke(
                        Math.max(1.5f, strokeW * 0.45f),
                        BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND,
                        10f,
                        dash,
                        Math.max(0f, 24f - dashPhase)));
                g2.draw(poly);
            }
        }

        // Draw campus landmark logo pins above terrain & route
        paintLandmarks(g2, ox, oy, cellPx);

        // Draw Start anchor badge
        drawAnchorMarker(g2, ox, oy, cellPx, map.startC, map.startR,
                new Color(20, 184, 166), "S", false, null);

        // Draw Goal marker (Morioh house sprite or tactical G target)
        drawAnchorMarker(g2, ox, oy, cellPx, map.goalC, map.goalR,
                new Color(245, 158, 11), "G", renderSprites, scaledGoalImg);

        // Draw Hero NPC at its smooth interpolated position
        Agent hero = (engine != null && !engine.getAgents().isEmpty()) ? engine.getAgents().get(0) : null;
        if (hero != null) {
            int cx = (int) Math.round(ox + hero.renderX * cellPx + cellPx / 2.0);
            int cy = (int) Math.round(oy + hero.renderY * cellPx + cellPx / 2.0);
            int px = ox + (int) Math.round(hero.renderX * cellPx);
            int py = oy + (int) Math.round(hero.renderY * cellPx);

            // Reactive reroute sonar ring
            long sinceReroute = System.currentTimeMillis() - hero.lastRerouteTimeMs;
            if (sinceReroute >= 0 && sinceReroute < 1100) {
                float progress = sinceReroute / 1100f;
                int baseR = Math.max(cellPx, 12);
                int expand = (int) (progress * baseR * 1.8f);
                int alpha = (int) ((1f - progress) * 230);
                g2.setColor(new Color(245, 158, 11, alpha));
                g2.setStroke(new BasicStroke(2.5f));
                int d = baseR + expand;
                g2.drawOval(cx - d / 2, cy - d / 2, d, d);
            }

            if (renderSprites && scaledStartImg != null) {
                g2.setColor(new Color(56, 189, 248, 175));
                g2.fillOval(px + 1, py + 1, cellPx - 2, cellPx - 2);
                g2.drawImage(scaledStartImg, px + 1, py + 1, cellPx - 2, cellPx - 2, null);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawOval(px + 1, py + 1, cellPx - 2, cellPx - 2);
            } else {
                int orbSz = Math.max(11, cellPx - Math.max(1, cellPx / 7) * 2);
                int oxOrb = cx - orbSz / 2;
                int oyOrb = cy - orbSz / 2;
                g2.setColor(UiTheme.ACCENT_CYAN);
                g2.fillOval(oxOrb, oyOrb, orbSz, orbSz);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(1.6f));
                g2.drawOval(oxOrb, oyOrb, orbSz, orbSz);
                if (cellPx >= 16) {
                    g2.setFont(new Font("SansSerif", Font.BOLD, Math.max(9, cellPx / 2)));
                    FontMetrics fm = g2.getFontMetrics();
                    String lbl = "N";
                    g2.drawString(lbl, px + (cellPx - fm.stringWidth(lbl)) / 2,
                            py + (cellPx + fm.getAscent() - fm.getDescent()) / 2);
                }
            }
        }
    }

    private void drawAnchorMarker(
            Graphics2D g2, int ox, int oy, int cellPx, int col, int row,
            Color color, String label, boolean useSprite, BufferedImage sprite) {
        int px = ox + col * cellPx;
        int py = oy + row * cellPx;
        if (useSprite && sprite != null) {
            g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 150));
            g2.fillRoundRect(px + 1, py + 1, cellPx - 2, cellPx - 2, 6, 6);
            g2.drawImage(sprite, px + 1, py + 1, cellPx - 2, cellPx - 2, null);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(2f));
            g2.drawRoundRect(px + 1, py + 1, cellPx - 2, cellPx - 2, 6, 6);
        } else {
            int cx = px + cellPx / 2;
            int cy = py + cellPx / 2;
            int sz = Math.max(13, cellPx - Math.max(1, cellPx / 6) * 2);
            int bx = cx - sz / 2;
            int by = cy - sz / 2;
            g2.setColor(color);
            g2.fillRoundRect(bx, by, sz, sz, 6, 6);
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(1.3f));
            g2.drawRoundRect(bx, by, sz, sz, 6, 6);
            if (sz >= 12) {
                g2.setFont(new Font("SansSerif", Font.BOLD, Math.max(9, sz / 2 + 2)));
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(label, bx + (sz - fm.stringWidth(label)) / 2,
                        by + (sz + fm.getAscent() - fm.getDescent()) / 2);
            }
        }
    }

    private void paintSwarmRoutesAndAgents(Graphics2D g2, int ox, int oy, int cellPx) {
        List<Agent> agents = engine.getAgents();
        Agent selected = engine.getSelectedAgent();

        // Draw faint paths for all agents; bold highlighted path for selected agent
        for (Agent npc : agents) {
            if (npc.path == null || npc.path.size() < 2) continue;
            boolean isSel = (npc == selected);
            if (!isSel && agents.size() > 65 && cellPx < 8) continue;

            g2.setColor(new Color(
                    npc.color.getRed(),
                    npc.color.getGreen(),
                    npc.color.getBlue(),
                    isSel ? 235 : 85));
            g2.setStroke(new BasicStroke(isSel ? Math.max(2.5f, cellPx * 0.18f) : Math.max(1f, cellPx * 0.08f)));

            int startIdx = Math.max(0, npc.pathIndex - 1);
            for (int i = startIdx; i < npc.path.size() - 1; i++) {
                Point p1 = npc.path.get(i);
                Point p2 = npc.path.get(i + 1);
                g2.drawLine(
                        ox + p1.x * cellPx + cellPx / 2,
                        oy + p1.y * cellPx + cellPx / 2,
                        ox + p2.x * cellPx + cellPx / 2,
                        oy + p2.y * cellPx + cellPx / 2);
            }

            // Goal pin
            int gx = ox + npc.goalC * cellPx + cellPx / 2;
            int gy = oy + npc.goalR * cellPx + cellPx / 2;
            int pinSz = Math.max(4, cellPx / 3);
            g2.fillRect(gx - pinSz / 2, gy - pinSz / 2, pinSz, pinSz);
        }

        // Draw NPC tokens
        long now = System.currentTimeMillis();
        for (Agent npc : agents) {
            int cx = (int) Math.round(ox + npc.renderX * cellPx + cellPx / 2.0);
            int cy = (int) Math.round(oy + npc.renderY * cellPx + cellPx / 2.0);
            int sz = Math.max(5, (int) (cellPx * 0.72));

            if (now - npc.lastRerouteTimeMs < 750) {
                g2.setColor(new Color(245, 158, 11, 180));
                g2.setStroke(new BasicStroke(1.8f));
                g2.drawOval(cx - sz / 2 - 2, cy - sz / 2 - 2, sz + 4, sz + 4);
            }

            g2.setColor(npc.unreachable ? UiTheme.ACCENT_CORAL : npc.color);
            g2.fillOval(cx - sz / 2, cy - sz / 2, sz, sz);

            if (npc == selected) {
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(2f));
                g2.drawOval(cx - sz / 2 - 1, cy - sz / 2 - 1, sz + 2, sz + 2);
            }
        }
    }

    private void paintHoverBrush(Graphics2D g2, int ox, int oy, int cellPx) {
        int r0 = Math.max(0, hoverRow - brushRadius);
        int c0 = Math.max(0, hoverCol - brushRadius);
        int r1 = Math.min(map.rows - 1, hoverRow + brushRadius);
        int c1 = Math.min(map.cols - 1, hoverCol + brushRadius);

        int px = ox + c0 * cellPx;
        int py = oy + r0 * cellPx;
        int pw = Math.max(3, (c1 - c0 + 1) * cellPx);
        int ph = Math.max(3, (r1 - r0 + 1) * cellPx);

        Color c = switch (currentTool) {
            case START -> UiTheme.ACCENT_TEAL;
            case GOAL -> UiTheme.ACCENT_AMBER;
            case GRASS -> UiTheme.ACCENT_EMERALD;
            case WATER -> UiTheme.ACCENT_CYAN;
            case STONE -> UiTheme.ACCENT_CORAL;
        };
        g2.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 45));
        g2.fillRect(px, py, pw, ph);
        g2.setColor(c);
        g2.setStroke(new BasicStroke(1.8f));
        g2.drawRect(px, py, pw, ph);
    }

    private void paintFloatingHud(Graphics2D g2, int cellPx) {
        // Top status alert pill (NO PATH, REROUTED, STEP WAVE, or BUDGET EXCEEDED)
        String bannerText = null;
        Color bannerColor = null;

        if (searchStepLimit >= 0 && activeResult != null) {
            int total = activeResult.visitedOrder.size();
            bannerText = String.format("STEP-BY-STEP SEARCH INSPECTION: %d / %d cells expanded",
                    Math.min(searchStepLimit, total), total);
            bannerColor = UiTheme.ACCENT_CYAN;
        } else if (engine != null) {
            String status = engine.getPathStatusBadge();
            if ("NO PATH".equals(status)) {
                bannerText = "NO PATH — TARGET IS UNREACHABLE (Obstacle blocks all valid routes)";
                bannerColor = UiTheme.ACCENT_CORAL;
            } else if (engine.isBudgetExceededLastFrame()) {
                bannerText = String.format("FRAME COMPUTE BUDGET EXCEEDED: %.2f ms > %.1f ms (%d pending in queue)",
                        engine.getLastFrameComputeMs(), engine.getFrameBudgetMs(), engine.getQueriesPendingCount());
                bannerColor = UiTheme.ACCENT_CORAL;
            } else if ("REROUTED".equals(status) && !engine.getAgents().isEmpty()
                    && (System.currentTimeMillis() - engine.getAgents().get(0).lastRerouteTimeMs < 2200)) {
                bannerText = String.format("REACTIVE REROUTE! New shortest detour cost: %d (%d cells expanded)",
                        engine.getLastPrimaryResult().totalCost, engine.getLastPrimaryResult().cellsExpanded);
                bannerColor = UiTheme.ACCENT_AMBER;
            }
        }

        if (bannerText != null && bannerColor != null) {
            g2.setFont(UiTheme.FONT_BOLD);
            FontMetrics fm = g2.getFontMetrics();
            int bw = fm.stringWidth(bannerText) + 28;
            int bh = 28;
            int bx = (getWidth() - bw) / 2;
            int by = 10;
            g2.setColor(new Color(15, 23, 42, 230));
            g2.fillRoundRect(bx, by, bw, bh, 14, 14);
            g2.setColor(bannerColor);
            g2.setStroke(new BasicStroke(1.6f));
            g2.drawRoundRect(bx, by, bw, bh, 14, 14);
            g2.drawString(bannerText, bx + 14, by + 18);
        }

        // Bottom-right live cell inspector HUD pill
        String info;
        if (hoveredLandmark != null) {
            info = String.format("%s  |  Road (%d,%d)  |  Alt+Click: Set Start  |  Double-Click: Set Goal",
                    hoveredLandmark.name, hoveredLandmark.roadCol, hoveredLandmark.roadRow);
        } else if (hoverRow >= 0 && hoverCol >= 0 && map.inBounds(hoverRow, hoverCol)) {
            Terrain t = map.get(hoverRow, hoverCol);
            int w = map.getCost(hoverRow, hoverCol);
            String scoreStr = "";
            if (activeResult != null) {
                int[] ghf = activeResult.cellScores.get(new Point(hoverCol, hoverRow));
                if (ghf != null) {
                    scoreStr = String.format("  |  g=%d  h=%d  f=%d", ghf[0], ghf[1], ghf[2]);
                }
            }
            info = String.format("Cell (x=%d, y=%d)  |  %s  |  Zoom: %dpx%s",
                    hoverCol, hoverRow,
                    t == Terrain.STONE ? "STONE (Blocked)" : t.name() + " (Cost " + w + ")",
                    cellPx, scoreStr);
        } else {
            info = String.format("Grid: %dx%d (%d cells)  |  Wheel: Zoom  |  Shift+Drag: Pan  |  Right-Drag: Erase",
                    map.cols, map.rows, map.rows * map.cols);
        }

        g2.setFont(UiTheme.FONT_MONO);
        FontMetrics fm = g2.getFontMetrics();
        int iw = fm.stringWidth(info) + 20;
        int ih = 24;
        int ix = Math.max(8, getWidth() - iw - 12);
        int iy = Math.max(8, getHeight() - ih - 10);

        g2.setColor(new Color(15, 23, 42, 215));
        g2.fillRoundRect(ix, iy, iw, ih, 8, 8);
        g2.setColor(UiTheme.BORDER);
        g2.drawRoundRect(ix, iy, iw, ih, 8, 8);
        g2.setColor(UiTheme.TEXT_PRIMARY);
        g2.drawString(info, ix + 10, iy + 16);
    }
}