package ui;

import simulation.BenchmarkRunner;
import simulation.BenchmarkRunner.BenchmarkReport;
import simulation.BenchmarkRunner.CorrectnessCheck;
import simulation.BenchmarkRunner.GridScaleRow;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.List;

/**
 * Interactive Benchmark & Verification Suite window:
 * Executes the 5 automated correctness checks (including detour check & 100 consecutive edits)
 * and 50x50 to 500x500 scalability benchmarks against the Dijkstra Oracle.
 */
public class BenchmarkDialog extends JDialog {

    private final JLabel lblProgress = new JLabel("Click 'Run Full Suite' to benchmark 50x50 -> 500x500 grids.");
    private final JProgressBar progressBar = new JProgressBar();
    private final JPanel checksContainer = new JPanel();
    private final DefaultTableModel tableModel;
    private final ExpansionChartPanel chartPanel = new ExpansionChartPanel();
    private final JButton btnRun;
    private final JButton btnCopyMd;
    private BenchmarkReport latestReport;

    public BenchmarkDialog(JFrame owner) {
        super(owner, "Reactive Pathfinding Sandbox — Verification & 500x500 Benchmark", false);
        setSize(1080, 650);
        setLocationRelativeTo(owner);
        getContentPane().setBackground(UiTheme.BG_ROOT);
        setLayout(new BorderLayout(10, 10));

        // Top Header
        JPanel header = new JPanel(new BorderLayout(12, 6));
        header.setBackground(UiTheme.BG_PANEL);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER),
                BorderFactory.createEmptyBorder(12, 16, 12, 16)
        ));

        JPanel titleBox = new JPanel(new GridLayout(2, 1, 0, 2));
        titleBox.setOpaque(false);
        JLabel title = new JLabel("Automated Verification & 500x500 Stress Suite");
        title.setFont(UiTheme.FONT_HEADER);
        title.setForeground(UiTheme.TEXT_PRIMARY);
        lblProgress.setFont(UiTheme.FONT_MONO);
        lblProgress.setForeground(UiTheme.ACCENT_CYAN);
        titleBox.add(title);
        titleBox.add(lblProgress);

        JPanel btnBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btnBox.setOpaque(false);
        btnCopyMd = UiTheme.createActionButton("Copy Markdown Report", UiTheme.BG_CARD, UiTheme.TEXT_PRIMARY);
        btnCopyMd.setEnabled(false);
        btnCopyMd.addActionListener(e -> copyMarkdownToClipboard());

        btnRun = UiTheme.createActionButton("⚡ Run Full Suite", UiTheme.ACCENT_EMERALD, Color.WHITE);
        btnRun.addActionListener(e -> startBenchmarkWorker());
        btnBox.add(btnCopyMd);
        btnBox.add(btnRun);

        progressBar.setIndeterminate(false);
        progressBar.setBackground(UiTheme.BG_INPUT);
        progressBar.setForeground(UiTheme.ACCENT_CYAN);
        progressBar.setPreferredSize(new Dimension(100, 5));
        progressBar.setBorder(null);

        header.add(titleBox, BorderLayout.CENTER);
        header.add(btnBox, BorderLayout.EAST);
        header.add(progressBar, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        // Center Content: Correctness Checks + Scalability Table + Visual Comparison Chart
        JPanel body = new JPanel(new BorderLayout(10, 10));
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(4, 14, 14, 14));

        // 1. Correctness cards
        JPanel checkCard = UiTheme.createCardPanel(new BorderLayout(0, 6));
        checkCard.add(UiTheme.createSectionLabel("Automated Correctness & Oracle Verification (5 Scenarios)"), BorderLayout.NORTH);
        checksContainer.setLayout(new GridLayout(5, 1, 0, 4));
        checksContainer.setOpaque(false);
        checkCard.add(checksContainer, BorderLayout.CENTER);
        body.add(checkCard, BorderLayout.NORTH);

        // 2. Scalability table (50x50 to 500x500)
        String[] cols = {
            "Grid", "A* Cells", "Oracle Cells", "Pruned",
            "A* Avg (ms)", "A* p95 (ms)", "Oracle (ms)", "Queries/16ms", "Peak RAM", "Oracle Check"
        };
        tableModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(tableModel);
        table.setBackground(UiTheme.BG_INPUT);
        table.setForeground(UiTheme.TEXT_PRIMARY);
        table.setGridColor(UiTheme.BORDER);
        table.setRowHeight(26);
        table.setFont(UiTheme.FONT_MONO);
        table.getTableHeader().setBackground(UiTheme.BG_CARD);
        table.getTableHeader().setForeground(UiTheme.ACCENT_CYAN);
        table.getTableHeader().setFont(UiTheme.FONT_BOLD);

        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(centerRenderer);
        }

        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.getViewport().setBackground(UiTheme.BG_INPUT);
        tableScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER, 1));

        JPanel scaleCard = UiTheme.createCardPanel(new BorderLayout(0, 8));
        scaleCard.add(UiTheme.createSectionLabel("Grid Scaling Benchmark (50x50 -> 500x500 | BinaryMinHeap A* vs Dijkstra)"), BorderLayout.NORTH);
        scaleCard.add(tableScroll, BorderLayout.CENTER);
        chartPanel.setPreferredSize(new Dimension(780, 125));
        scaleCard.add(chartPanel, BorderLayout.SOUTH);

        body.add(scaleCard, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);
    }

    public void startBenchmarkWorker() {
        btnRun.setEnabled(false);
        btnCopyMd.setEnabled(false);
        progressBar.setIndeterminate(true);
        checksContainer.removeAll();
        tableModel.setRowCount(0);
        checksContainer.revalidate();
        checksContainer.repaint();

        SwingWorker<BenchmarkReport, String> worker = new SwingWorker<>() {
            @Override
            protected BenchmarkReport doInBackground() {
                return BenchmarkRunner.runFullSuite(this::publish);
            }

            @Override
            protected void process(List<String> chunks) {
                if (!chunks.isEmpty()) {
                    lblProgress.setText(chunks.get(chunks.size() - 1));
                }
            }

            @Override
            protected void done() {
                progressBar.setIndeterminate(false);
                progressBar.setValue(100);
                btnRun.setEnabled(true);
                try {
                    latestReport = get();
                    populateReport(latestReport);
                    btnCopyMd.setEnabled(true);
                } catch (Exception ex) {
                    lblProgress.setText("Benchmark error: " + ex.getMessage());
                }
            }
        };
        worker.execute();
    }

    private void populateReport(BenchmarkReport report) {
        checksContainer.removeAll();
        for (CorrectnessCheck cc : report.correctnessChecks) {
            JPanel row = new JPanel(new BorderLayout(10, 0));
            row.setBackground(UiTheme.BG_INPUT);
            row.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

            JLabel badge = new JLabel(cc.passed ? " PASS ✓ " : " FAIL ✗ ");
            badge.setFont(UiTheme.FONT_MONO_BOLD);
            badge.setForeground(cc.passed ? UiTheme.ACCENT_EMERALD : UiTheme.ACCENT_CORAL);

            JLabel name = new JLabel(cc.testName);
            name.setFont(UiTheme.FONT_BOLD);
            name.setForeground(UiTheme.TEXT_PRIMARY);

            JLabel detail = new JLabel(cc.detail);
            detail.setFont(UiTheme.FONT_MONO);
            detail.setForeground(UiTheme.TEXT_MUTED);

            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            left.setOpaque(false);
            left.add(badge);
            left.add(name);

            row.add(left, BorderLayout.WEST);
            row.add(detail, BorderLayout.EAST);
            checksContainer.add(row);
        }

        tableModel.setRowCount(0);
        for (GridScaleRow r : report.scaleRows) {
            tableModel.addRow(new Object[]{
                r.gridSize + "x" + r.gridSize,
                String.format("%.0f", r.aStarAvgExpanded),
                String.format("%.0f", r.dijkstraAvgExpanded),
                String.format("%.1f%%", r.expansionReductionPct),
                String.format("%.3f", r.aStarAvgMs),
                String.format("%.3f", r.aStarP95Ms),
                String.format("%.3f", r.dijkstraAvgMs),
                String.format("%.1f q/frame", r.queriesPer16MsFrame),
                String.format("%.1f MB", r.peakRamMb),
                r.allMatchedOracle ? "100% MATCH ✓" : "MISMATCH ✗"
            });
        }

        chartPanel.setRows(report.scaleRows);
        checksContainer.revalidate();
        checksContainer.repaint();
    }

    private void copyMarkdownToClipboard() {
        if (latestReport == null) return;
        StringBuilder md = new StringBuilder();
        md.append("# Reactive Pathfinding Sandbox Benchmark Report\n\n");
        md.append("## Correctness Verification\n");
        for (CorrectnessCheck c : latestReport.correctnessChecks) {
            md.append("- [").append(c.passed ? "PASS" : "FAIL").append("] **")
              .append(c.testName).append("** — ").append(c.detail).append("\n");
        }
        md.append("\n## Grid Scaling (BinaryMinHeap A* vs Dijkstra Oracle)\n");
        md.append("| Grid | A* Expanded | Dijkstra Expanded | Saved | A* Avg (ms) | A* p95 (ms) | Queries/16ms | Peak RAM | Oracle |\n");
        md.append("|---|---|---|---|---|---|---|---|---|\n");
        for (GridScaleRow r : latestReport.scaleRows) {
            md.append(String.format("| %dx%d | %.0f | %.0f | %.1f%% | %.3f | %.3f | %.1f | %.1f MB | %s |\n",
                    r.gridSize, r.gridSize, r.aStarAvgExpanded, r.dijkstraAvgExpanded,
                    r.expansionReductionPct, r.aStarAvgMs, r.aStarP95Ms,
                    r.queriesPer16MsFrame, r.peakRamMb, r.allMatchedOracle ? "MATCH" : "FAIL"));
        }
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(md.toString()), null);
        lblProgress.setText("Copied Markdown benchmark table to clipboard!");
    }

    /** Visual bar chart comparing A* vs Dijkstra Oracle expanded cells across grid scales. */
    private static class ExpansionChartPanel extends JPanel {
        private List<GridScaleRow> rows;

        ExpansionChartPanel() {
            setBackground(UiTheme.BG_INPUT);
            setBorder(BorderFactory.createLineBorder(UiTheme.BORDER, 1));
        }

        void setRows(List<GridScaleRow> rows) {
            this.rows = rows;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (rows == null || rows.isEmpty()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            g2.setFont(UiTheme.FONT_SMALL);
            g2.setColor(UiTheme.TEXT_MUTED);
            g2.drawString("Avg Cells Expanded:  Cyan = A* (Manhattan + BinaryMinHeap)   |   Slate = Dijkstra Oracle", 12, 16);

            double maxExp = 1.0;
            for (GridScaleRow r : rows) {
                maxExp = Math.max(maxExp, Math.max(r.aStarAvgExpanded, r.dijkstraAvgExpanded));
            }

            int groupW = (w - 40) / rows.size();
            int chartBottom = h - 22;
            int chartTop = 26;
            int availH = Math.max(20, chartBottom - chartTop);

            for (int i = 0; i < rows.size(); i++) {
                GridScaleRow r = rows.get(i);
                int gx = 24 + i * groupW;
                int barW = Math.min(36, (groupW - 24) / 2);

                int hA = Math.max(3, (int) Math.round((r.aStarAvgExpanded / maxExp) * availH));
                int hD = Math.max(3, (int) Math.round((r.dijkstraAvgExpanded / maxExp) * availH));

                // A* bar
                g2.setColor(UiTheme.ACCENT_CYAN);
                g2.fillRoundRect(gx + 10, chartBottom - hA, barW, hA, 4, 4);

                // Dijkstra bar
                g2.setColor(UiTheme.BORDER_BRIGHT);
                g2.fillRoundRect(gx + 14 + barW, chartBottom - hD, barW, hD, 4, 4);

                g2.setColor(UiTheme.TEXT_PRIMARY);
                g2.setFont(UiTheme.FONT_MONO);
                String label = r.gridSize + "x" + r.gridSize + String.format(" (-%.0f%%)", r.expansionReductionPct);
                g2.drawString(label, gx + 6, h - 6);
            }
            g2.dispose();
        }
    }
}
