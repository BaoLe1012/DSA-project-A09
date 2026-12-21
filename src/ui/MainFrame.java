package ui;

import model.GridMap;
import model.Landmark;
import model.SearchResult;
import simulation.SimulationEngine;
import ui.MapPanel.Tool;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Main Game Sandbox Window connecting the Interactive MapPanel,
 * ControlPanel, Live EvidencePanel, Reproducible Presets,
 * ASCII/CSV Map Import-Export, and the 500x500 Benchmark Suite.
 */
public class MainFrame extends JFrame {

    private final GridMap map = new GridMap(25, 40);
    private final SimulationEngine engine;
    private final MapPanel mapPanel;
    private final ControlPanel controlPanel;
    private final EvidencePanel evidencePanel;

    private final Timer simTickTimer;
    private final Timer renderSmoothTimer;
    private final Timer searchWaveTimer;

    private boolean isPlaying = false;
    private BenchmarkDialog benchmarkDialog;
    private final JComboBox<String> presetCombo;
    private final JComboBox<String> sizeCombo;
    private boolean suppressComboEvents = false;

    private final JPanel campusRouteBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
    private final JComboBox<Landmark> campusFromCombo = new JComboBox<>();
    private final JComboBox<Landmark> campusToCombo = new JComboBox<>();
    private boolean suppressCampusEvents = false;
    private final List<String> extraCsvMapPaths = new ArrayList<>();

    public MainFrame() {
        UiTheme.applyGlobalDefaults();
        setTitle("Reactive Pathfinding Sandbox");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        getContentPane().setBackground(UiTheme.BG_ROOT);

        // Load rich default game map so launch immediately looks compelling
        map.loadMoriohTownPreset();
        this.engine = new SimulationEngine(map);
        this.mapPanel = new MapPanel(map, this::onMapEditedFromCanvas);
        this.mapPanel.setSimulationEngine(engine);
        this.mapPanel.setSearchResult(engine.getLastPrimaryResult());

        this.evidencePanel = new EvidencePanel(engine);
        this.controlPanel = new ControlPanel(engine, mapPanel, new ControlPanel.ControlCallbacks() {
            @Override public void onTogglePlayPause() { togglePlayPause(); }
            @Override public void onStepNpcTick() { stepSingleSimulationTick(); }
            @Override public void onResetNpc() { resetNpc(); }
            @Override public void onStartSearchWaveAnimation() { toggleSearchWaveAnimation(); }
            @Override public void onStepSearchWave() { stepSearchWaveOnce(); }
            @Override public void onRandomizeTerrain() { randomizeCurrentMap(); }
            @Override public void onClearMap() { clearCurrentMap(); }
            @Override public void onRefreshUi() { evidencePanel.refresh(); mapPanel.repaint(); }
            @Override public void onNpcSpeedChanged(int tickDelayMs) { simTickTimer.setDelay(tickDelayMs); }
        });

        // Top Studio Header Bar
        JPanel topBar = new JPanel(new BorderLayout(12, 4));
        topBar.setBackground(UiTheme.BG_PANEL);
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER),
                BorderFactory.createEmptyBorder(8, 14, 8, 14)
        ));

        JPanel brandBox = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        brandBox.setOpaque(false);
        JLabel titleLbl = new JLabel("REACTIVE PATHFINDING SANDBOX");
        titleLbl.setFont(UiTheme.FONT_HEADER);
        titleLbl.setForeground(UiTheme.TEXT_PRIMARY);
        brandBox.add(titleLbl);

        JPanel actionsBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actionsBox.setOpaque(false);

        JLabel lblPreset = new JLabel("Scenario:");
        lblPreset.setFont(UiTheme.FONT_SMALL);
        lblPreset.setForeground(UiTheme.TEXT_MUTED);

        List<String> presetItems = new ArrayList<>(Arrays.asList(
            "Morioh Town Streets (25x40)",
            "Detour Demo: (0,0)->(4,0) Open (Cost 4)",
            "Detour Demo: Block (2,0) -> Detour Cost 6",
            "Weighted Swamp Detour (Grass=1 vs Water=4)",
            "No-Path Sealed Fortress (Unreachable)",
            "Identical Start & Goal (0-Cost Check)",
            "VNU-HCM Urban Area - Khu đô thị ĐHQG (500x500)"
        ));
        discoverExtraCsvScenarios(presetItems);

        presetCombo = new JComboBox<>(presetItems.toArray(new String[0]));
        UiTheme.styleComboBox(presetCombo);
        presetCombo.addActionListener(e -> {
            if (!suppressComboEvents) {
                applySelectedPreset(presetCombo.getSelectedIndex());
            }
        });

        JLabel lblSize = new JLabel("Grid:");
        lblSize.setFont(UiTheme.FONT_SMALL);
        lblSize.setForeground(UiTheme.TEXT_MUTED);

        String[] sizes = {"25x40", "12x8", "50x50", "100x100", "250x250", "500x500"};
        sizeCombo = new JComboBox<>(sizes);
        UiTheme.styleComboBox(sizeCombo);
        sizeCombo.addActionListener(e -> {
            if (!suppressComboEvents) {
                applyGridResize((String) sizeCombo.getSelectedItem());
            }
        });

        JButton btnFit = UiTheme.createActionButton("Fit View", UiTheme.BG_CARD, UiTheme.TEXT_PRIMARY);
        btnFit.addActionListener(e -> mapPanel.fitToViewport());

        JButton btnIo = UiTheme.createActionButton("ASCII / CSV Map", UiTheme.BG_CARD, UiTheme.ACCENT_CYAN);
        btnIo.addActionListener(e -> openAsciiCsvDialog());

        JButton btnBench = UiTheme.createActionButton("⚡ Benchmark 500x500", new Color(126, 34, 206), Color.WHITE);
        btnBench.addActionListener(e -> openBenchmarkDialog(true));

        actionsBox.add(lblPreset);
        actionsBox.add(presetCombo);
        actionsBox.add(lblSize);
        actionsBox.add(sizeCombo);
        actionsBox.add(btnFit);
        actionsBox.add(btnIo);
        actionsBox.add(btnBench);

        // Secondary Campus Route Sub-Bar (shown automatically on landmark scenarios)
        buildCampusRouteBar();

        topBar.add(brandBox, BorderLayout.WEST);
        topBar.add(actionsBox, BorderLayout.EAST);
        topBar.add(campusRouteBar, BorderLayout.SOUTH);

        add(topBar, BorderLayout.NORTH);
        add(controlPanel, BorderLayout.WEST);
        add(mapPanel, BorderLayout.CENTER);
        add(evidencePanel, BorderLayout.EAST);

        // Timers: discrete NPC simulation loop + 60 FPS smooth visual interpolation + search wave stepper
        this.simTickTimer = new Timer(210, e -> {
            engine.stepSimulationTick();
            mapPanel.setSearchResult(engine.getLastPrimaryResult());
            evidencePanel.refresh();
        });

        this.renderSmoothTimer = new Timer(28, e -> {
            engine.updateSmoothAnimations(0.32);
            mapPanel.advanceDashAnimation();
            mapPanel.repaint();
        });
        this.renderSmoothTimer.start();

        this.searchWaveTimer = new Timer(22, e -> advanceSearchWaveTick());

        installKeyboardShortcuts();

        setMinimumSize(new Dimension(1180, 720));
        setSize(1380, 820);
        setLocationRelativeTo(null);

        engine.logEvent("Loaded Morioh Town preset. Press Play (Space) and drag Stone walls into the red path!");
        evidencePanel.refresh();
    }

    public SimulationEngine getSimulationEngine() { return engine; }
    public MapPanel getMapPanel() { return mapPanel; }
    public ControlPanel getControlPanel() { return controlPanel; }
    public EvidencePanel getEvidencePanel() { return evidencePanel; }

    private void onMapEditedFromCanvas() {
        syncCampusSelectionFromEndpoints();
        evidencePanel.refresh();
    }

    public void togglePlayPause() {
        stopSearchWaveIfRunning();
        isPlaying = !isPlaying;
        if (isPlaying) {
            simTickTimer.start();
            engine.logEvent("Playback STARTED — place obstacles across the route to watch live rerouting.");
        } else {
            simTickTimer.stop();
            engine.logEvent("Playback PAUSED.");
        }
        controlPanel.updatePlayButtonState(isPlaying);
        evidencePanel.refresh();
    }

    public void stepSingleSimulationTick() {
        stopSearchWaveIfRunning();
        if (isPlaying) {
            isPlaying = false;
            simTickTimer.stop();
            controlPanel.updatePlayButtonState(false);
        }
        engine.stepSimulationTick();
        mapPanel.setSearchResult(engine.getLastPrimaryResult());
        evidencePanel.refresh();
    }

    public void resetNpc() {
        stopSearchWaveIfRunning();
        engine.resetNpcToStart();
        mapPanel.setSearchResult(engine.getLastPrimaryResult());
        evidencePanel.refresh();
    }

    private void toggleSearchWaveAnimation() {
        if (searchWaveTimer.isRunning()) {
            stopSearchWaveIfRunning();
            return;
        }
        if (isPlaying) {
            togglePlayPause();
        }
        SearchResult res = engine.getLastPrimaryResult();
        if (res == null || res.visitedOrder.isEmpty()) return;
        mapPanel.setSearchStepLimit(1);
        controlPanel.updateWaveButtonState(true);
        searchWaveTimer.start();
    }

    private void advanceSearchWaveTick() {
        SearchResult res = engine.getLastPrimaryResult();
        if (res == null || res.visitedOrder.isEmpty()) {
            stopSearchWaveIfRunning();
            return;
        }
        int total = res.visitedOrder.size();
        int stepDelta = Math.max(1, total / 85);
        int next = mapPanel.getSearchStepLimit() + stepDelta;
        if (next >= total) {
            stopSearchWaveIfRunning();
        } else {
            mapPanel.setSearchStepLimit(next);
        }
    }

    private void stepSearchWaveOnce() {
        if (searchWaveTimer.isRunning()) {
            searchWaveTimer.stop();
            controlPanel.updateWaveButtonState(false);
        }
        SearchResult res = engine.getLastPrimaryResult();
        if (res == null || res.visitedOrder.isEmpty()) return;
        int curr = mapPanel.getSearchStepLimit();
        if (curr < 0 || curr >= res.visitedOrder.size()) {
            mapPanel.setSearchStepLimit(1);
        } else {
            mapPanel.setSearchStepLimit(curr + 1);
        }
    }

    private void stopSearchWaveIfRunning() {
        if (searchWaveTimer.isRunning()) {
            searchWaveTimer.stop();
        }
        controlPanel.updateWaveButtonState(false);
        mapPanel.setSearchStepLimit(-1);
    }

    private void discoverExtraCsvScenarios(List<String> presetItems) {
        String[] dirs = {"assets/maps", "../assets/maps", "map-scan/assets/maps"};
        File foundDir = null;
        for (String d : dirs) {
            File f = new File(d);
            if (f.exists() && f.isDirectory()) {
                foundDir = f;
                break;
            }
        }
        if (foundDir == null) return;
        File[] files = foundDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".csv"));
        if (files == null) return;
        Arrays.sort(files, Comparator.comparing(File::getName));
        for (File f : files) {
            String lower = f.getName().toLowerCase(Locale.ROOT);
            if (lower.equals("khu_do_thi_dhqg_500x500.csv")
                    || lower.equals("universities.csv")) {
                continue;
            }
            extraCsvMapPaths.add("assets/maps/" + f.getName());
            presetItems.add("Custom Map: " + f.getName());
        }
    }

    private void buildCampusRouteBar() {
        campusRouteBar.setOpaque(false);
        campusRouteBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.BORDER),
                BorderFactory.createEmptyBorder(6, 2, 0, 2)
        ));

        JLabel title = new JLabel("Campus Route:");
        title.setFont(UiTheme.FONT_BOLD);
        title.setForeground(UiTheme.ACCENT_CYAN);

        JLabel lblFrom = new JLabel("From (Start):");
        lblFrom.setFont(UiTheme.FONT_SMALL);
        lblFrom.setForeground(UiTheme.TEXT_MUTED);

        UiTheme.styleComboBox(campusFromCombo);
        campusFromCombo.addActionListener(e -> {
            if (!suppressCampusEvents) applySelectedCampusRoute();
        });

        JLabel arrow = new JLabel("→");
        arrow.setFont(UiTheme.FONT_BOLD);
        arrow.setForeground(UiTheme.TEXT_PRIMARY);

        JLabel lblTo = new JLabel("To (Goal):");
        lblTo.setFont(UiTheme.FONT_SMALL);
        lblTo.setForeground(UiTheme.TEXT_MUTED);

        UiTheme.styleComboBox(campusToCombo);
        campusToCombo.addActionListener(e -> {
            if (!suppressCampusEvents) applySelectedCampusRoute();
        });

        JButton btnSwap = UiTheme.createActionButton("⇄ Swap", UiTheme.BG_CARD, UiTheme.ACCENT_AMBER);
        btnSwap.addActionListener(e -> {
            Landmark from = (Landmark) campusFromCombo.getSelectedItem();
            Landmark to = (Landmark) campusToCombo.getSelectedItem();
            if (from != null && to != null) {
                suppressCampusEvents = true;
                campusFromCombo.setSelectedItem(to);
                campusToCombo.setSelectedItem(from);
                suppressCampusEvents = false;
                applySelectedCampusRoute();
            }
        });

        JLabel hint = new JLabel("Alt+Click pin: Start • Double-Click pin: Goal");
        hint.setFont(UiTheme.FONT_SMALL);
        hint.setForeground(UiTheme.TEXT_DIM);

        campusRouteBar.add(title);
        campusRouteBar.add(lblFrom);
        campusRouteBar.add(campusFromCombo);
        campusRouteBar.add(arrow);
        campusRouteBar.add(lblTo);
        campusRouteBar.add(campusToCombo);
        campusRouteBar.add(btnSwap);
        campusRouteBar.add(Box.createHorizontalStrut(8));
        campusRouteBar.add(hint);
        campusRouteBar.setVisible(false);
    }

    private void applySelectedCampusRoute() {
        Landmark from = (Landmark) campusFromCombo.getSelectedItem();
        Landmark to = (Landmark) campusToCombo.getSelectedItem();
        if (from == null || to == null) return;
        stopSearchWaveIfRunning();
        boolean allowSame = (from == to);
        map.setStart(from.roadRow, from.roadCol, allowSame);
        map.setGoal(to.roadRow, to.roadCol, allowSame);
        if (engine.getMode() != SimulationEngine.Mode.SINGLE_NPC) {
            engine.setMode(SimulationEngine.Mode.SINGLE_NPC);
            controlPanel.syncModeToggle();
        } else {
            engine.initSingleAgent(true);
        }
        mapPanel.setSearchResult(engine.getLastPrimaryResult());
        SearchResult res = engine.getLastPrimaryResult();
        String costDesc = res.hasPath() ? ("Optimal cost = " + res.totalCost) : "NO PATH";
        engine.logEvent("Campus Route: " + from.name + " -> " + to.name + " (" + costDesc + ")");
        evidencePanel.refresh();
    }

    private void refreshCampusRouteBar() {
        List<Landmark> landmarks = map.getLandmarks();
        suppressCampusEvents = true;
        campusFromCombo.removeAllItems();
        campusToCombo.removeAllItems();
        for (Landmark lm : landmarks) {
            campusFromCombo.addItem(lm);
            campusToCombo.addItem(lm);
        }
        suppressCampusEvents = false;
        syncCampusSelectionFromEndpoints();
        boolean show = !landmarks.isEmpty();
        if (campusRouteBar.isVisible() != show) {
            campusRouteBar.setVisible(show);
            revalidate();
        }
    }

    private void syncCampusSelectionFromEndpoints() {
        List<Landmark> landmarks = map.getLandmarks();
        if (landmarks.isEmpty()) return;
        suppressCampusEvents = true;
        for (Landmark lm : landmarks) {
            if (lm.roadRow == map.startR && lm.roadCol == map.startC) {
                campusFromCombo.setSelectedItem(lm);
            }
            if (lm.roadRow == map.goalR && lm.roadCol == map.goalC) {
                campusToCombo.setSelectedItem(lm);
            }
        }
        suppressCampusEvents = false;
    }

    public void applySelectedPreset(int index) {
        stopSearchWaveIfRunning();
        if (isPlaying) togglePlayPause();

        if (index >= 0 && index < presetCombo.getItemCount() && presetCombo.getSelectedIndex() != index) {
            suppressComboEvents = true;
            presetCombo.setSelectedIndex(index);
            suppressComboEvents = false;
        }

        switch (index) {
            case 0 -> {
                map.loadMoriohTownPreset();
                engine.logEvent("Loaded Scenario: Morioh Town Streets (25x40)");
            }
            case 1 -> {
                map.loadDetourDemoScenario(false);
                engine.logEvent("Loaded Demo: Open grid Start (0,0) -> Goal (4,0), Expected Cost = 4");
            }
            case 2 -> {
                map.loadDetourDemoScenario(true);
                engine.logEvent("Loaded Demo: Blocked (2,0) -> Expected Detour Cost = 6, matches Oracle ✓");
            }
            case 3 -> {
                map.loadWeightedDetourPreset();
                engine.logEvent("Loaded Scenario: Weighted Swamp Detour (Grass=1 vs Water=4)");
            }
            case 4 -> {
                map.loadNoPathPreset();
                engine.logEvent("Loaded Scenario: Sealed Fortress -> Expect NO PATH warning");
            }
            case 5 -> {
                map.resize(12, 16);
                map.reset();
                map.setStart(5, 7, true);
                map.setGoal(5, 7, true);
                engine.logEvent("Loaded Scenario: Identical Start & Goal (7,5) -> Expected Cost = 0");
            }
            case 6 -> {
                map.loadDhQgScenario();
                engine.logEvent("Loaded Scenario: VNU-HCM Urban Area (500x500) — 6 university landmarks loaded");
            }
            default -> {
                int extraIdx = index - 7;
                if (extraIdx >= 0 && extraIdx < extraCsvMapPaths.size()) {
                    String path = extraCsvMapPaths.get(extraIdx);
                    map.loadFromCsvFile(path);
                    engine.logEvent("Loaded Custom CSV Scenario: " + path + " (" + map.rows + "x" + map.cols + ")");
                }
            }
        }

        syncSizeComboDisplay();
        refreshCampusRouteBar();

        if (engine.getMode() == SimulationEngine.Mode.SINGLE_NPC) {
            engine.initSingleAgent(true);
        } else {
            engine.initSwarmAgents(engine.getSwarmSize());
        }
        mapPanel.fitToViewport();
        mapPanel.setSearchResult(engine.getLastPrimaryResult());
        evidencePanel.refresh();
    }

    private void syncSizeComboDisplay() {
        String label = (map.rows == 8 && map.cols == 12) ? "12x8" : (map.rows + "x" + map.cols);
        suppressComboEvents = true;
        for (int i = 0; i < sizeCombo.getItemCount(); i++) {
            if (label.equals(sizeCombo.getItemAt(i))) {
                sizeCombo.setSelectedIndex(i);
                break;
            }
        }
        suppressComboEvents = false;
    }

    private void applyGridResize(String spec) {
        if (spec == null) return;
        stopSearchWaveIfRunning();
        if (isPlaying) togglePlayPause();

        String[] parts = spec.split("x");
        int r = Integer.parseInt(parts[0]);
        int c = Integer.parseInt(parts[1]);
        // Note: "25x40" is 25 rows x 40 cols; "12x8" -> 8 rows x 12 cols
        if ("12x8".equals(spec)) {
            r = 8;
            c = 12;
        }
        map.resize(r, c);
        if (r >= 50) {
            map.generateRandomTerrain(0.20, 0.14, System.nanoTime());
        }
        refreshCampusRouteBar();
        if (engine.getMode() == SimulationEngine.Mode.SINGLE_NPC) {
            engine.initSingleAgent(true);
        } else {
            engine.initSwarmAgents(engine.getSwarmSize());
        }
        mapPanel.fitToViewport();
        mapPanel.setSearchResult(engine.getLastPrimaryResult());
        engine.logEvent(String.format("Resized grid to %d rows x %d cols (%d cells)", r, c, r * c));
        evidencePanel.refresh();
    }

    private void randomizeCurrentMap() {
        stopSearchWaveIfRunning();
        map.generateRandomTerrain(0.22, 0.14, System.nanoTime());
        refreshCampusRouteBar();
        if (engine.getMode() == SimulationEngine.Mode.SINGLE_NPC) {
            engine.initSingleAgent(true);
        } else {
            engine.initSwarmAgents(engine.getSwarmSize());
        }
        mapPanel.setSearchResult(engine.getLastPrimaryResult());
        engine.logEvent("Generated procedural terrain (Grass=1, Water=4, Stone=Blocked)");
        evidencePanel.refresh();
    }

    private void clearCurrentMap() {
        stopSearchWaveIfRunning();
        map.reset();
        refreshCampusRouteBar();
        if (engine.getMode() == SimulationEngine.Mode.SINGLE_NPC) {
            engine.initSingleAgent(true);
        } else {
            engine.initSwarmAgents(engine.getSwarmSize());
        }
        mapPanel.setSearchResult(engine.getLastPrimaryResult());
        engine.logEvent("Cleared all obstacles & terrain back to Grass (Cost 1)");
        evidencePanel.refresh();
    }

    public BenchmarkDialog openBenchmarkDialog(boolean autoStart) {
        if (benchmarkDialog == null) {
            benchmarkDialog = new BenchmarkDialog(this);
        }
        benchmarkDialog.setVisible(true);
        if (autoStart) {
            benchmarkDialog.startBenchmarkWorker();
        }
        return benchmarkDialog;
    }

    private void openAsciiCsvDialog() {
        JDialog dlg = new JDialog(this, "Import / Export ASCII or CSV GridMap", true);
        dlg.setSize(680, 500);
        dlg.setLocationRelativeTo(this);
        dlg.getContentPane().setBackground(UiTheme.BG_PANEL);
        dlg.setLayout(new BorderLayout(8, 8));

        JTextArea editor = new JTextArea(map.toAscii());
        editor.setFont(UiTheme.FONT_MONO);
        editor.setBackground(UiTheme.BG_INPUT);
        editor.setForeground(UiTheme.TEXT_PRIMARY);
        editor.setCaretColor(UiTheme.ACCENT_CYAN);
        editor.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JLabel help = new JLabel("Legend: S=Start, G=Goal, .=Grass(1), ~=Water(4), #/-1=Blocked, or CSV positive integer weights (1..9)");
        help.setFont(UiTheme.FONT_SMALL);
        help.setForeground(UiTheme.TEXT_MUTED);
        help.setBorder(BorderFactory.createEmptyBorder(10, 12, 0, 12));

        JScrollPane scroll = new JScrollPane(editor);
        scroll.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(0, 12, 0, 12),
                BorderFactory.createLineBorder(UiTheme.BORDER, 1)
        ));

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));
        bar.setOpaque(false);

        JButton btnShowAscii = UiTheme.createActionButton("View as ASCII", UiTheme.BG_CARD, UiTheme.TEXT_PRIMARY);
        btnShowAscii.addActionListener(e -> editor.setText(map.toAscii()));

        JButton btnShowCsv = UiTheme.createActionButton("View as CSV", UiTheme.BG_CARD, UiTheme.TEXT_PRIMARY);
        btnShowCsv.addActionListener(e -> editor.setText(map.toCsv()));

        JButton btnLoadFile = UiTheme.createActionButton("Open File...", UiTheme.BG_CARD, UiTheme.ACCENT_CYAN);
        btnLoadFile.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            if (fc.showOpenDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                try {
                    editor.setText(Files.readString(fc.getSelectedFile().toPath(), StandardCharsets.UTF_8));
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(dlg, "Failed to read file: " + ex.getMessage());
                }
            }
        });

        JButton btnSaveFile = UiTheme.createActionButton("Save File...", UiTheme.BG_CARD, UiTheme.TEXT_PRIMARY);
        btnSaveFile.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new File("grid_map.csv"));
            if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                try {
                    Files.writeString(fc.getSelectedFile().toPath(), editor.getText(), StandardCharsets.UTF_8);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(dlg, "Failed to save file: " + ex.getMessage());
                }
            }
        });

        JButton btnApply = UiTheme.createActionButton("Apply to Sandbox", UiTheme.ACCENT_EMERALD, Color.WHITE);
        btnApply.addActionListener(e -> {
            try {
                map.loadFromText(editor.getText());
                refreshCampusRouteBar();
                if (engine.getMode() == SimulationEngine.Mode.SINGLE_NPC) {
                    engine.initSingleAgent(true);
                } else {
                    engine.initSwarmAgents(engine.getSwarmSize());
                }
                mapPanel.fitToViewport();
                mapPanel.setSearchResult(engine.getLastPrimaryResult());
                engine.logEvent(String.format("Imported custom %dx%d grid from ASCII/CSV", map.rows, map.cols));
                evidencePanel.refresh();
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Invalid grid format: " + ex.getMessage());
            }
        });

        bar.add(btnShowAscii);
        bar.add(btnShowCsv);
        bar.add(btnLoadFile);
        bar.add(btnSaveFile);
        bar.add(btnApply);

        dlg.add(help, BorderLayout.NORTH);
        dlg.add(scroll, BorderLayout.CENTER);
        dlg.add(bar, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }

    private void installKeyboardShortcuts() {
        JRootPane root = getRootPane();
        InputMap im = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = root.getActionMap();

        bindKey(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "playPause", this::togglePlayPause);
        bindKey(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_N, 0), "stepTick", this::stepSingleSimulationTick);
        bindKey(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_R, 0), "resetNpc", this::resetNpc);
        bindKey(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_F, 0), "fitView", mapPanel::fitToViewport);
        bindKey(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_1, 0), "toolGrass", () -> controlPanel.selectToolInUi(Tool.GRASS));
        bindKey(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_2, 0), "toolWater", () -> controlPanel.selectToolInUi(Tool.WATER));
        bindKey(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_3, 0), "toolStone", () -> controlPanel.selectToolInUi(Tool.STONE));
        bindKey(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_S, 0), "toolStart", () -> controlPanel.selectToolInUi(Tool.START));
        bindKey(im, am, KeyStroke.getKeyStroke(KeyEvent.VK_G, 0), "toolGoal", () -> controlPanel.selectToolInUi(Tool.GOAL));
    }

    private void bindKey(InputMap im, ActionMap am, KeyStroke ks, String name, Runnable action) {
        im.put(ks, name);
        am.put(name, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                if (getFocusOwner() instanceof JTextArea || getFocusOwner() instanceof JTextField) return;
                action.run();
            }
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}
