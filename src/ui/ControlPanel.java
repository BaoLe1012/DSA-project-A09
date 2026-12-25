package ui;

import simulation.SimulationEngine;
import ui.MapPanel.Tool;

import javax.swing.*;
import java.awt.*;
import java.util.EnumMap;
import java.util.Map;

/**
 * Left interactive Control Dock managing both Single-NPC Inspector Mode
 * and Multi-NPC Swarm Mode (20-100 agents, batch queries, 16ms frame budget).
 */
public class ControlPanel extends JPanel {

    public interface ControlCallbacks {
        void onTogglePlayPause();
        void onStepNpcTick();
        void onResetNpc();
        void onStartSearchWaveAnimation();
        void onStepSearchWave();
        void onRandomizeTerrain();
        void onClearMap();
        void onRefreshUi();
        void onNpcSpeedChanged(int tickDelayMs);
    }

    private final SimulationEngine engine;
    private final MapPanel mapPanel;
    private final ControlCallbacks callbacks;

    private final JToggleButton btnSingleMode;
    private final JToggleButton btnSwarmMode;
    private final Map<Tool, JToggleButton> toolButtons = new EnumMap<>(Tool.class);
    private final JButton btnPlayPause;
    private final JButton btnWaveAnim;

    private final JSlider sliderSwarmSize;
    private final JLabel lblSwarmVal;
    private final JSlider sliderBatchLimit;
    private final JLabel lblBatchVal;
    private final JSlider sliderBudgetMs;
    private final JLabel lblBudgetVal;
    private final JCheckBox chkMovingObstacles = new JCheckBox("Dynamic Moving Obstacles", false);
    private final JCheckBox chkAutoGoals = new JCheckBox("Auto-assign new goals on arrival", true);

    public ControlPanel(SimulationEngine engine, MapPanel mapPanel, ControlCallbacks callbacks) {
        this.engine = engine;
        this.mapPanel = mapPanel;
        this.callbacks = callbacks;

        setLayout(new BorderLayout());
        setBackground(UiTheme.BG_PANEL);
        setPreferredSize(new Dimension(322, 680));
        setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, UiTheme.BORDER));

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setBackground(UiTheme.BG_PANEL);
        stack.setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 12));

        // 1. Simulation Mode Switcher Card
        JPanel modeCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        modeCard.add(UiTheme.createSectionLabel("1. Simulation Mode"), BorderLayout.NORTH);
        JPanel modeRow = new JPanel(new GridLayout(1, 2, 6, 0));
        modeRow.setOpaque(false);
        ButtonGroup modeGroup = new ButtonGroup();
        btnSingleMode = UiTheme.createStyledToggle("Single NPC", UiTheme.ACCENT_CYAN, true);
        btnSwarmMode = UiTheme.createStyledToggle("Swarm (20-100)", UiTheme.ACCENT_VIOLET, false);
        modeGroup.add(btnSingleMode);
        modeGroup.add(btnSwarmMode);

        btnSingleMode.addActionListener(e -> {
            engine.setMode(SimulationEngine.Mode.SINGLE_NPC);
            this.chkMovingObstacles.setSelected(false);
            mapPanel.setSearchResult(engine.getLastPrimaryResult());
            callbacks.onRefreshUi();
        });
        btnSwarmMode.addActionListener(e -> {
            engine.setMode(SimulationEngine.Mode.MULTI_SWARM);
            mapPanel.setSearchResult(engine.getLastPrimaryResult());
            callbacks.onRefreshUi();
        });
        modeRow.add(btnSingleMode);
        modeRow.add(btnSwarmMode);
        modeCard.add(modeRow, BorderLayout.CENTER);
        addCardToStack(stack, modeCard);

        // 2. Map Brush & Terrain Editor Card
        JPanel brushCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        brushCard.add(UiTheme.createSectionLabel("2. Interactive Map Editor"), BorderLayout.NORTH);

        JPanel toolsGrid = new JPanel(new GridLayout(3, 2, 6, 6));
        toolsGrid.setOpaque(false);
        ButtonGroup brushGroup = new ButtonGroup();
        addBrushButton(toolsGrid, brushGroup, "Stone (Block)", Tool.STONE, UiTheme.ACCENT_CORAL, true);
        addBrushButton(toolsGrid, brushGroup, "Water (Cost 4)", Tool.WATER, UiTheme.ACCENT_CYAN, false);
        addBrushButton(toolsGrid, brushGroup, "Grass (Cost 1)", Tool.GRASS, UiTheme.ACCENT_EMERALD, false);
        addBrushButton(toolsGrid, brushGroup, "Set Start (S)", Tool.START, UiTheme.ACCENT_TEAL, false);
        addBrushButton(toolsGrid, brushGroup, "Set Goal (G)", Tool.GOAL, UiTheme.ACCENT_AMBER, false);

        JToggleButton btnBrush3x3 = UiTheme.createStyledToggle("3x3 Brush", UiTheme.ACCENT_AMBER, false);
        btnBrush3x3.addActionListener(e -> mapPanel.setBrushRadius(btnBrush3x3.isSelected() ? 1 : 0));
        toolsGrid.add(btnBrush3x3);
        brushCard.add(toolsGrid, BorderLayout.CENTER);

        JPanel mapActions = new JPanel(new GridLayout(2, 1, 0, 4));
        mapActions.setOpaque(false);
        JPanel mapBtnRow = new JPanel(new GridLayout(1, 2, 6, 0));
        mapBtnRow.setOpaque(false);
        JButton btnRandom = UiTheme.createActionButton("Random Maze", UiTheme.BG_INPUT, UiTheme.TEXT_PRIMARY);
        btnRandom.addActionListener(e -> callbacks.onRandomizeTerrain());
        JButton btnClear = UiTheme.createActionButton("Clear Map", UiTheme.BG_INPUT, UiTheme.TEXT_PRIMARY);
        btnClear.addActionListener(e -> callbacks.onClearMap());
        mapBtnRow.add(btnRandom);
        mapBtnRow.add(btnClear);

        JLabel tipLbl = new JLabel("Drag S/G directly • Right-drag erases wall");
        tipLbl.setFont(UiTheme.FONT_SMALL);
        tipLbl.setForeground(UiTheme.TEXT_DIM);
        mapActions.add(mapBtnRow);
        mapActions.add(tipLbl);
        brushCard.add(mapActions, BorderLayout.SOUTH);
        addCardToStack(stack, brushCard);

        // 3. Playback & Search Wave Inspector Card
        JPanel playCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        playCard.add(UiTheme.createSectionLabel("3. Playback & Step Inspector"), BorderLayout.NORTH);

        JPanel playInner = new JPanel();
        playInner.setLayout(new BoxLayout(playInner, BoxLayout.Y_AXIS));
        playInner.setOpaque(false);

        JPanel navRow = new JPanel(new GridLayout(1, 3, 5, 0));
        navRow.setOpaque(false);
        btnPlayPause = UiTheme.createActionButton("▶ Play", UiTheme.ACCENT_EMERALD, Color.WHITE);
        btnPlayPause.addActionListener(e -> callbacks.onTogglePlayPause());
        JButton btnStep = UiTheme.createActionButton("⏭ Step", UiTheme.BG_INPUT, UiTheme.TEXT_PRIMARY);
        btnStep.addActionListener(e -> callbacks.onStepNpcTick());
        JButton btnResetNpc = UiTheme.createActionButton("↺ Reset", UiTheme.BG_INPUT, UiTheme.TEXT_PRIMARY);
        btnResetNpc.addActionListener(e -> callbacks.onResetNpc());
        navRow.add(btnPlayPause);
        navRow.add(btnStep);
        navRow.add(btnResetNpc);
        playInner.add(navRow);
        playInner.add(Box.createVerticalStrut(6));

        JPanel waveRow = new JPanel(new GridLayout(1, 2, 6, 0));
        waveRow.setOpaque(false);
        btnWaveAnim = UiTheme.createActionButton("Animate Search", new Color(14, 116, 144), Color.WHITE);
        btnWaveAnim.addActionListener(e -> callbacks.onStartSearchWaveAnimation());
        JButton btnWaveStep = UiTheme.createActionButton("+1 Cell Step", UiTheme.BG_INPUT, UiTheme.ACCENT_CYAN);
        btnWaveStep.addActionListener(e -> callbacks.onStepSearchWave());
        waveRow.add(btnWaveAnim);
        waveRow.add(btnWaveStep);
        playInner.add(waveRow);
        playInner.add(Box.createVerticalStrut(6));

        JPanel speedRow = new JPanel(new BorderLayout(6, 0));
        speedRow.setOpaque(false);
        JLabel lblSpd = new JLabel("NPC Speed:");
        lblSpd.setFont(UiTheme.FONT_SMALL);
        lblSpd.setForeground(UiTheme.TEXT_MUTED);
        JSlider sliderSpeed = new JSlider(1, 10, 5);
        UiTheme.styleSlider(sliderSpeed);
        sliderSpeed.addChangeListener(e -> {
            int level = sliderSpeed.getValue(); // 1 (slow 360ms) -> 10 (fast 45ms)
            int delayMs = Math.max(40, 390 - level * 34);
            callbacks.onNpcSpeedChanged(delayMs);
        });
        speedRow.add(lblSpd, BorderLayout.WEST);
        speedRow.add(sliderSpeed, BorderLayout.CENTER);
        playInner.add(speedRow);

        playCard.add(playInner, BorderLayout.CENTER);
        addCardToStack(stack, playCard);

        // 4. Algorithm & Visual Overlays Card
        JPanel algoCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        algoCard.add(UiTheme.createSectionLabel("4. Solver & Visual Layers"), BorderLayout.NORTH);

        JPanel algoInner = new JPanel();
        algoInner.setLayout(new BoxLayout(algoInner, BoxLayout.Y_AXIS));
        algoInner.setOpaque(false);

        String[] solvers = {"A* Search (BinaryMinHeap)", "Dijkstra Search (Oracle)"};
        JComboBox<String> solverBox = new JComboBox<>(solvers);
        UiTheme.styleComboBox(solverBox);
        solverBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        solverBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        solverBox.addActionListener(e -> {
            engine.setUseAStar(solverBox.getSelectedIndex() == 0);
            mapPanel.setSearchResult(engine.getLastPrimaryResult());
            callbacks.onRefreshUi();
        });
        algoInner.add(solverBox);
        algoInner.add(Box.createVerticalStrut(6));

        JCheckBox chkOracle = new JCheckBox("Verify against Dijkstra Oracle", true);
        UiTheme.styleCheckBox(chkOracle);
        chkOracle.addActionListener(e -> {
            engine.setVerifyWithOracle(chkOracle.isSelected());
            callbacks.onRefreshUi();
        });

        JCheckBox chkDiag = new JCheckBox("Allow 8-Direction Diagonal Motion", false);
        UiTheme.styleCheckBox(chkDiag);
        chkDiag.addActionListener(e -> {
            engine.setAllowDiagonal(chkDiag.isSelected());
            mapPanel.setSearchResult(engine.getLastPrimaryResult());
            callbacks.onRefreshUi();
        });

        JCheckBox chkVisited = new JCheckBox("Show Explored & Frontier Cells", true);
        UiTheme.styleCheckBox(chkVisited);
        chkVisited.addActionListener(e -> mapPanel.setShowSearchOverlay(chkVisited.isSelected()));

        JCheckBox chkScores = new JCheckBox("Show Cell (g, h, f) Cost Scores", false);
        UiTheme.styleCheckBox(chkScores);
        chkScores.addActionListener(e -> mapPanel.setShowCellScores(chkScores.isSelected()));

        JCheckBox chkSprites = new JCheckBox("Game Sprites (Morioh Assets)", true);
        UiTheme.styleCheckBox(chkSprites);
        chkSprites.addActionListener(e -> mapPanel.setUseGameSprites(chkSprites.isSelected()));

        UiTheme.styleCheckBox(chkMovingObstacles);
        chkMovingObstacles.addActionListener(e -> {
            engine.setMovingObstaclesEnabled(chkMovingObstacles.isSelected());
            mapPanel.setSearchResult(engine.getLastPrimaryResult());
            callbacks.onRefreshUi();
        });

        for (JCheckBox cb : new JCheckBox[]{chkOracle, chkDiag, chkVisited, chkScores, chkSprites, chkMovingObstacles}) {
            cb.setAlignmentX(Component.LEFT_ALIGNMENT);
            algoInner.add(cb);
        }

        algoCard.add(algoInner, BorderLayout.CENTER);
        addCardToStack(stack, algoCard);

        // 5. Swarm & Per-Frame Compute Budget Card (20-100 Agents)
        JPanel swarmCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        swarmCard.add(UiTheme.createSectionLabel("5. Multi-NPC & Frame Budget"), BorderLayout.NORTH);

        JPanel swarmInner = new JPanel();
        swarmInner.setLayout(new BoxLayout(swarmInner, BoxLayout.Y_AXIS));
        swarmInner.setOpaque(false);

        lblSwarmVal = createSliderHeader(swarmInner, "Active NPCs: 35 agents");
        sliderSwarmSize = new JSlider(20, 100, 35);
        sliderSwarmSize.setAlignmentX(Component.LEFT_ALIGNMENT);
        UiTheme.styleSlider(sliderSwarmSize);
        sliderSwarmSize.addChangeListener(e -> {
            int n = sliderSwarmSize.getValue();
            lblSwarmVal.setText("Active NPCs: " + n + " agents");
            if (!sliderSwarmSize.getValueIsAdjusting()) {
                if (engine.getMode() != SimulationEngine.Mode.MULTI_SWARM) {
                    btnSwarmMode.setSelected(true);
                    engine.setSwarmSize(n);
                    engine.setMode(SimulationEngine.Mode.MULTI_SWARM);
                } else {
                    engine.setSwarmSize(n);
                }
                mapPanel.setSearchResult(engine.getLastPrimaryResult());
                callbacks.onRefreshUi();
            }
        });
        swarmInner.add(sliderSwarmSize);

        lblBatchVal = createSliderHeader(swarmInner, "Batch Queries / Frame: 25");
        sliderBatchLimit = new JSlider(1, 100, 25);
        sliderBatchLimit.setAlignmentX(Component.LEFT_ALIGNMENT);
        UiTheme.styleSlider(sliderBatchLimit);
        sliderBatchLimit.addChangeListener(e -> {
            int b = sliderBatchLimit.getValue();
            lblBatchVal.setText("Batch Queries / Frame: " + b);
            engine.setMaxQueriesPerFrame(b);
        });
        swarmInner.add(sliderBatchLimit);

        lblBudgetVal = createSliderHeader(swarmInner, "Frame Compute Budget: 16.0 ms");
        sliderBudgetMs = new JSlider(1, 32, 16);
        sliderBudgetMs.setAlignmentX(Component.LEFT_ALIGNMENT);
        UiTheme.styleSlider(sliderBudgetMs);
        sliderBudgetMs.addChangeListener(e -> {
            double ms = sliderBudgetMs.getValue();
            lblBudgetVal.setText(String.format("Frame Compute Budget: %.1f ms", ms));
            engine.setFrameBudgetMs(ms);
            callbacks.onRefreshUi();
        });
        swarmInner.add(sliderBudgetMs);

        UiTheme.styleCheckBox(chkAutoGoals);
        chkAutoGoals.setAlignmentX(Component.LEFT_ALIGNMENT);
        chkAutoGoals.addActionListener(e -> engine.setAutoChangingGoals(chkAutoGoals.isSelected()));
        swarmInner.add(chkAutoGoals);

        swarmCard.add(swarmInner, BorderLayout.CENTER);
        addCardToStack(stack, swarmCard);

        JScrollPane scroll = new JScrollPane(stack);
        scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getViewport().setBackground(UiTheme.BG_PANEL);
        UiTheme.styleScrollPane(scroll);
        add(scroll, BorderLayout.CENTER);
    }

    private void addCardToStack(JPanel stack, JPanel card) {
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height + 16));
        stack.add(card);
        stack.add(Box.createVerticalStrut(8));
    }

    private JLabel createSliderHeader(JPanel parent, String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(UiTheme.FONT_SMALL);
        lbl.setForeground(UiTheme.TEXT_MUTED);
        lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        parent.add(lbl);
        return lbl;
    }

    private void addBrushButton(
            JPanel parent, ButtonGroup group, String label, Tool tool, Color accent, boolean selected) {
        JToggleButton btn = UiTheme.createStyledToggle(label, accent, selected);
        btn.setFont(UiTheme.FONT_SMALL);
        btn.addActionListener(e -> mapPanel.setCurrentTool(tool));
        group.add(btn);
        parent.add(btn);
        toolButtons.put(tool, btn);
    }

    public void selectToolInUi(Tool tool) {
        JToggleButton btn = toolButtons.get(tool);
        if (btn != null) {
            btn.setSelected(true);
            mapPanel.setCurrentTool(tool);
        }
    }

    public void updatePlayButtonState(boolean playing) {
        btnPlayPause.setText(playing ? "⏸ Pause" : "▶ Play");
    }

    public void updateWaveButtonState(boolean animating) {
        btnWaveAnim.setText(animating ? "⏹ Stop Wave" : "Animate Search");
    }

    public void syncModeToggle() {
        if (engine.getMode() == SimulationEngine.Mode.SINGLE_NPC) {
            btnSingleMode.setSelected(true);
        } else {
            btnSwarmMode.setSelected(true);
        }
    }
}
