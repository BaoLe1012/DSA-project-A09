package ui;

import model.Agent;
import model.SearchResult;
import simulation.SimulationEngine;

import javax.swing.*;
import java.awt.*;
import java.util.List;

/**
 * Right Dock displaying real-time Live Evidence:
 * - Path status badge (OPTIMAL / REROUTED / NO PATH / SWARM ACTIVE)
 * - Route cost & Dijkstra Oracle verification
 * - Search work (Expanded vs Oracle work-reduction bar, Frontier cells, BinaryMinHeap ops)
 * - Frame Compute Budget gauge (16.0 ms), p95 latency, batch queue, RAM, and Sparkline
 * - Inspectable Replan & Obstacle Event Trace
 */
public class EvidencePanel extends JPanel {

    private final SimulationEngine engine;

    private final JLabel lblStatusBadge = new JLabel("OPTIMAL");
    private final JLabel lblStatusSub = new JLabel("Start (3,12) -> Goal (36,12)");

    private final JLabel lblCostValue = new JLabel("0");
    private final JLabel lblOracleBadge = new JLabel("Matches Dijkstra Oracle ✓");

    private final JLabel lblExpandedValue = new JLabel("0 cells");
    private final JLabel lblWorkSub = new JLabel("Considered: 0  |  Heap Ops: 0");
    private final JProgressBar barWorkSaved = new JProgressBar(0, 100);

    private final JLabel lblTimingMain = new JLabel("0.000 ms");
    private final JLabel lblTimingSub = new JLabel("p95: 0.000 ms  |  RAM: 0.0 MB");
    private final JProgressBar barBudget = new JProgressBar(0, 1000);
    private final JLabel lblQueueSub = new JLabel("Batch: 1/frame  |  Overruns: 0");

    private final FrameSparkline sparkline = new FrameSparkline();
    private final JTextArea txtTrace = new JTextArea(8, 22);
    private String lastTopTraceLine = "";

    public EvidencePanel(SimulationEngine engine) {
        this.engine = engine;
        setLayout(new BorderLayout(0, 8));
        setBackground(UiTheme.BG_PANEL);
        setPreferredSize(new Dimension(336, 680));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, UiTheme.BORDER),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)
        ));

        JPanel topCards = new JPanel();
        topCards.setLayout(new BoxLayout(topCards, BoxLayout.Y_AXIS));
        topCards.setOpaque(false);

        JLabel dockHeader = new JLabel("VISIBLE EVIDENCE & TELEMETRY");
        dockHeader.setFont(UiTheme.FONT_SECTION);
        dockHeader.setForeground(UiTheme.TEXT_MUTED);
        dockHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        topCards.add(dockHeader);
        topCards.add(Box.createVerticalStrut(6));

        // Card 1: Path Status
        JPanel statusCard = UiTheme.createCardPanel(new BorderLayout(0, 3));
        statusCard.add(UiTheme.createSectionLabel("Path Status"), BorderLayout.NORTH);
        lblStatusBadge.setFont(UiTheme.FONT_METRIC_VAL);
        lblStatusBadge.setForeground(UiTheme.ACCENT_EMERALD);
        lblStatusSub.setFont(UiTheme.FONT_MONO);
        lblStatusSub.setForeground(UiTheme.TEXT_MUTED);
        statusCard.add(lblStatusBadge, BorderLayout.CENTER);
        statusCard.add(lblStatusSub, BorderLayout.SOUTH);
        addFixedCard(topCards, statusCard);

        // Card 2: Route Cost & Oracle Verification
        JPanel costCard = UiTheme.createCardPanel(new BorderLayout(0, 3));
        costCard.add(UiTheme.createSectionLabel("Route Cost & Oracle Check"), BorderLayout.NORTH);
        lblCostValue.setFont(UiTheme.FONT_METRIC_VAL);
        lblCostValue.setForeground(UiTheme.TEXT_PRIMARY);
        lblOracleBadge.setFont(UiTheme.FONT_BOLD);
        lblOracleBadge.setForeground(UiTheme.ACCENT_EMERALD);
        costCard.add(lblCostValue, BorderLayout.CENTER);
        costCard.add(lblOracleBadge, BorderLayout.SOUTH);
        addFixedCard(topCards, costCard);

        // Card 3: Computational Work
        JPanel workCard = UiTheme.createCardPanel(new BorderLayout(0, 4));
        workCard.add(UiTheme.createSectionLabel("Computational Work (Search)"), BorderLayout.NORTH);
        lblExpandedValue.setFont(new Font("SansSerif", Font.BOLD, 17));
        lblExpandedValue.setForeground(UiTheme.ACCENT_CYAN);
        workCard.add(lblExpandedValue, BorderLayout.CENTER);

        JPanel workSouth = new JPanel(new GridLayout(2, 1, 0, 3));
        workSouth.setOpaque(false);
        lblWorkSub.setFont(UiTheme.FONT_MONO);
        lblWorkSub.setForeground(UiTheme.TEXT_MUTED);
        styleProgressBar(barWorkSaved, UiTheme.ACCENT_TEAL);
        barWorkSaved.setStringPainted(true);
        barWorkSaved.setString("A* Heuristic Savings");
        workSouth.add(lblWorkSub);
        workSouth.add(barWorkSaved);
        workCard.add(workSouth, BorderLayout.SOUTH);
        addFixedCard(topCards, workCard);

        // Card 4: Frame Budget & Latency
        JPanel budgetCard = UiTheme.createCardPanel(new BorderLayout(0, 4));
        budgetCard.add(UiTheme.createSectionLabel("Frame Budget & Memory"), BorderLayout.NORTH);
        lblTimingMain.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblTimingMain.setForeground(UiTheme.TEXT_PRIMARY);
        budgetCard.add(lblTimingMain, BorderLayout.CENTER);

        JPanel budgetSouth = new JPanel();
        budgetSouth.setLayout(new BoxLayout(budgetSouth, BoxLayout.Y_AXIS));
        budgetSouth.setOpaque(false);
        styleProgressBar(barBudget, UiTheme.ACCENT_EMERALD);
        barBudget.setStringPainted(true);
        lblTimingSub.setFont(UiTheme.FONT_MONO);
        lblTimingSub.setForeground(UiTheme.TEXT_MUTED);
        lblQueueSub.setFont(UiTheme.FONT_MONO);
        lblQueueSub.setForeground(UiTheme.TEXT_DIM);

        barBudget.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblTimingSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblQueueSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        budgetSouth.add(barBudget);
        budgetSouth.add(Box.createVerticalStrut(3));
        budgetSouth.add(lblTimingSub);
        budgetSouth.add(lblQueueSub);
        budgetCard.add(budgetSouth, BorderLayout.SOUTH);
        addFixedCard(topCards, budgetCard);

        // Card 5: Sparkline Chart
        JPanel chartCard = UiTheme.createCardPanel(new BorderLayout(0, 4));
        chartCard.add(UiTheme.createSectionLabel("Live Frame Compute vs Budget"), BorderLayout.NORTH);
        sparkline.setPreferredSize(new Dimension(260, 56));
        chartCard.add(sparkline, BorderLayout.CENTER);
        addFixedCard(topCards, chartCard);

        add(topCards, BorderLayout.NORTH);

        // Card 6: Inspectable Trace Console (expands to fill bottom height)
        JPanel traceCard = UiTheme.createCardPanel(new BorderLayout(0, 4));
        traceCard.add(UiTheme.createSectionLabel("Inspectable Replan Trace"), BorderLayout.NORTH);
        txtTrace.setEditable(false);
        txtTrace.setLineWrap(true);
        txtTrace.setWrapStyleWord(true);
        txtTrace.setBackground(UiTheme.BG_INPUT);
        txtTrace.setForeground(new Color(203, 213, 225));
        txtTrace.setFont(UiTheme.FONT_MONO);
        txtTrace.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        JScrollPane traceScroll = new JScrollPane(txtTrace);
        traceScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER, 1));
        UiTheme.styleScrollPane(traceScroll);
        traceCard.add(traceScroll, BorderLayout.CENTER);
        add(traceCard, BorderLayout.CENTER);

        refresh();
    }

    private void addFixedCard(JPanel stack, JPanel card) {
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height + 12));
        stack.add(card);
        stack.add(Box.createVerticalStrut(7));
    }

    private void styleProgressBar(JProgressBar bar, Color fg) {
        bar.setBackground(UiTheme.BG_INPUT);
        bar.setForeground(fg);
        bar.setFont(new Font("Monospaced", Font.BOLD, 10));
        bar.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER, 1));
        bar.setPreferredSize(new Dimension(240, 16));
    }

    public void refresh() {
        String badge = engine.getPathStatusBadge();
        lblStatusBadge.setText(badge);
        Color badgeColor = switch (badge) {
            case "NO PATH", "BUDGET EXCEEDED" -> UiTheme.ACCENT_CORAL;
            case "REROUTED" -> UiTheme.ACCENT_AMBER;
            case "SWARM ACTIVE" -> UiTheme.ACCENT_VIOLET;
            default -> UiTheme.ACCENT_EMERALD;
        };
        lblStatusBadge.setForeground(badgeColor);

        SearchResult primary = engine.getLastPrimaryResult();
        SearchResult oracle = engine.getLastOracleResult();

        if (engine.getMode() == SimulationEngine.Mode.SINGLE_NPC) {
            Agent hero = engine.getAgents().isEmpty() ? null : engine.getAgents().get(0);
            if (hero != null) {
                lblStatusSub.setText(String.format("NPC (%d,%d) -> Goal (%d,%d) | Replans: %d",
                        hero.col, hero.row, hero.goalC, hero.goalR, hero.replanCount));
            }
            if (primary == null || !primary.hasPath()) {
                lblCostValue.setText("UNREACHABLE");
                lblCostValue.setForeground(UiTheme.ACCENT_CORAL);
                boolean oracleAgrees = (oracle == null || oracle.totalCost == -1);
                lblOracleBadge.setText(oracleAgrees ? "Oracle confirms NO PATH ✓" : "Oracle mismatch ✗");
                lblOracleBadge.setForeground(oracleAgrees ? UiTheme.ACCENT_AMBER : UiTheme.ACCENT_CORAL);
            } else {
                lblCostValue.setText(primary.totalCost + " cost  (" + Math.max(0, primary.path.size() - 1) + " steps)");
                lblCostValue.setForeground(UiTheme.TEXT_PRIMARY);
                if (engine.isVerifyWithOracle() && oracle != null && oracle.cellsExpanded > 0) {
                    boolean match = (primary.totalCost == oracle.totalCost);
                    lblOracleBadge.setText(match
                            ? "Matches Oracle ✓ (Dijkstra=" + oracle.totalCost + ")"
                            : "Mismatch ✗ (Oracle=" + oracle.totalCost + ")");
                    lblOracleBadge.setForeground(match ? UiTheme.ACCENT_EMERALD : UiTheme.ACCENT_CORAL);
                } else {
                    lblOracleBadge.setText("Active Solver: " + engine.getActiveStrategy().getName());
                    lblOracleBadge.setForeground(UiTheme.ACCENT_CYAN);
                }
            }

            int exp = primary != null ? primary.cellsExpanded : 0;
            int cons = primary != null ? primary.considered.size() : 0;
            int hops = primary != null ? primary.heapOps : 0;
            int oExp = (oracle != null && oracle.cellsExpanded > 0) ? oracle.cellsExpanded : exp;

            lblExpandedValue.setText(String.format("%d expanded  (Oracle: %d)", exp, oExp));
            lblWorkSub.setText(String.format("Considered: %d | Heap Ops: %d", cons, hops));

            int savedPct = (oExp > 0 && exp <= oExp) ? (int) Math.round((1.0 - (exp / (double) oExp)) * 100.0) : 0;
            barWorkSaved.setValue(Math.max(0, Math.min(100, savedPct)));
            barWorkSaved.setString(engine.isUseAStar()
                    ? String.format("A* pruned %d%% vs Dijkstra", savedPct)
                    : "Dijkstra Baseline (0% pruning)");
        } else {
            // Swarm Mode Summary
            List<Agent> swarm = engine.getAgents();
            int reachable = 0, goalsHit = 0;
            for (Agent a : swarm) {
                if (!a.unreachable) reachable++;
                goalsHit += a.goalsCompleted;
            }
            lblStatusSub.setText(String.format("NPCs: %d (%d routed) | Goals hit: %d",
                    swarm.size(), reachable, goalsHit));

            Agent sel = engine.getSelectedAgent();
            if (sel != null) {
                lblCostValue.setText(sel.name + " Cost: " + (sel.unreachable ? "NO PATH" : sel.currentPathCost));
                lblCostValue.setForeground(sel.unreachable ? UiTheme.ACCENT_CORAL : UiTheme.TEXT_PRIMARY);
                lblOracleBadge.setText(String.format("Ctrl+Click NPC to inspect | Replans: %d",
                        engine.getTotalReplansTriggered()));
                lblOracleBadge.setForeground(UiTheme.ACCENT_VIOLET);
            }

            lblExpandedValue.setText(engine.getCellsExpandedLastFrame() + " cells / frame");
            lblWorkSub.setText(String.format("Queries solved: %d | Queued: %d",
                    engine.getQueriesProcessedLastFrame(), engine.getQueriesPendingCount()));
            int qRatio = (int) Math.round(
                    (engine.getQueriesProcessedLastFrame() / (double) Math.max(1, engine.getMaxQueriesPerFrame())) * 100);
            barWorkSaved.setValue(Math.min(100, qRatio));
            barWorkSaved.setString(String.format("Batch utilization: %d / %d",
                    engine.getQueriesProcessedLastFrame(), engine.getMaxQueriesPerFrame()));
        }

        // Frame Compute & Latency
        double frameMs = engine.getLastFrameComputeMs();
        double budgetMs = engine.getFrameBudgetMs();
        double qMs = primary != null ? primary.timeMs : 0.0;
        lblTimingMain.setText(String.format("Query: %.3f ms | Frame: %.2f ms", qMs, frameMs));
        lblTimingMain.setFont(new Font("SansSerif", Font.BOLD, 14));

        int permille = (int) Math.round((frameMs / Math.max(0.1, budgetMs)) * 1000.0);
        barBudget.setValue(Math.max(0, Math.min(1000, permille)));
        barBudget.setForeground(frameMs > budgetMs ? UiTheme.ACCENT_CORAL
                : (frameMs > budgetMs * 0.75 ? UiTheme.ACCENT_AMBER : UiTheme.ACCENT_EMERALD));
        barBudget.setString(String.format("%.2f / %.1f ms Budget (%d%%)",
                frameMs, budgetMs, permille / 10));

        lblTimingSub.setText(String.format("p95: %.2f ms | RAM: %.1f / %.1f MB",
                engine.getP95QueryTimeMs(), engine.getUsedRamMb(), engine.getPeakRamMb()));
        lblQueueSub.setText(String.format("Pending Queue: %d | Budget Overruns: %d",
                engine.getQueriesPendingCount(), engine.getBudgetExceededTotalFrames()));

        sparkline.repaint();

        List<String> logs = engine.getTraceLog();
        String top = logs.isEmpty() ? "" : logs.get(0);
        if (!top.equals(lastTopTraceLine)) {
            lastTopTraceLine = top;
            txtTrace.setText(String.join("\n", logs));
            txtTrace.setCaretPosition(0);
        }
    }

    /** Custom mini chart plotting recent frame compute times against the 16ms frame budget line. */
    private class FrameSparkline extends JPanel {
        FrameSparkline() {
            setBackground(UiTheme.BG_INPUT);
            setBorder(BorderFactory.createLineBorder(UiTheme.BORDER, 1));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            double budget = engine.getFrameBudgetMs();
            List<Double> samples = engine.getRecentFrameTimes();
            double maxVal = Math.max(budget * 1.35, 1.0);
            for (double s : samples) {
                if (s > maxVal) maxVal = s * 1.1;
            }

            // Budget threshold dashed line
            int budgetY = h - 4 - (int) Math.round((budget / maxVal) * (h - 10));
            g2.setColor(new Color(244, 63, 94, 175));
            Stroke dashed = new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[]{4f, 4f}, 0);
            g2.setStroke(dashed);
            g2.drawLine(2, budgetY, w - 3, budgetY);
            g2.setFont(new Font("Monospaced", Font.PLAIN, 9));
            g2.drawString(String.format("Budget %.0fms", budget), 5, Math.max(10, budgetY - 3));

            if (!samples.isEmpty()) {
                int maxBars = 48;
                int start = Math.max(0, samples.size() - maxBars);
                int count = samples.size() - start;
                double barW = Math.max(2.0, (w - 8.0) / maxBars);

                for (int i = 0; i < count; i++) {
                    double val = samples.get(start + i);
                    int bh = Math.max(2, (int) Math.round((val / maxVal) * (h - 10)));
                    int bx = 4 + (int) Math.round(i * barW);
                    int by = h - 3 - bh;
                    g2.setColor(val > budget ? UiTheme.ACCENT_CORAL : UiTheme.ACCENT_CYAN);
                    g2.fillRect(bx, by, Math.max(2, (int) barW - 1), bh);
                }
            }
            g2.dispose();
        }
    }
}
