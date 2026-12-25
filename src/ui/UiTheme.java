package ui;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Shared modern Dark Game Studio theme and custom Swing widget builders.
 */
public final class UiTheme {
    public static final Color BG_ROOT       = new Color(11, 17, 32);   // #0B1120
    public static final Color BG_PANEL      = new Color(17, 24, 39);   // #111827
    public static final Color BG_CARD       = new Color(30, 41, 59);   // #1E293B
    public static final Color BG_CARD_ALT   = new Color(23, 32, 48);   // #172030
    public static final Color BG_INPUT      = new Color(15, 23, 42);   // #0F172A
    public static final Color BORDER        = new Color(51, 65, 85);   // #334155
    public static final Color BORDER_BRIGHT = new Color(71, 85, 105);  // #475569

    public static final Color TEXT_PRIMARY  = new Color(241, 245, 249); // #F1F5F9
    public static final Color TEXT_MUTED    = new Color(148, 163, 184); // #94A3B8
    public static final Color TEXT_DIM      = new Color(100, 116, 139); // #64748B

    public static final Color ACCENT_CYAN    = new Color(56, 189, 248);  // #38BDF8
    public static final Color ACCENT_TEAL    = new Color(20, 184, 166);  // #14B8A6
    public static final Color ACCENT_EMERALD = new Color(16, 185, 129);  // #10B981
    public static final Color ACCENT_AMBER   = new Color(245, 158, 11);  // #F59E0B
    public static final Color ACCENT_CORAL   = new Color(244, 63, 94);   // #F43F5E
    public static final Color ACCENT_VIOLET  = new Color(168, 85, 247);  // #A855F7

    public static final Font FONT_HEADER     = new Font("SansSerif", Font.BOLD, 15);
    public static final Font FONT_SECTION    = new Font("SansSerif", Font.BOLD, 11);
    public static final Font FONT_BODY       = new Font("SansSerif", Font.PLAIN, 12);
    public static final Font FONT_BOLD       = new Font("SansSerif", Font.BOLD, 12);
    public static final Font FONT_SMALL      = new Font("SansSerif", Font.PLAIN, 11);
    public static final Font FONT_MONO       = new Font("Monospaced", Font.PLAIN, 11);
    public static final Font FONT_MONO_BOLD  = new Font("Monospaced", Font.BOLD, 12);
    public static final Font FONT_METRIC_VAL = new Font("SansSerif", Font.BOLD, 20);

    private UiTheme() {}

    public static void applyGlobalDefaults() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {}
        UIManager.put("Panel.background", BG_PANEL);
        UIManager.put("OptionPane.background", BG_PANEL);
        UIManager.put("OptionPane.messageForeground", TEXT_PRIMARY);
        UIManager.put("ToolTip.background", BG_CARD);
        UIManager.put("ToolTip.foreground", TEXT_PRIMARY);
        UIManager.put("ToolTip.border", BorderFactory.createLineBorder(ACCENT_CYAN, 1));
        UIManager.put("ComboBox.background", BG_CARD);
        UIManager.put("ComboBox.foreground", TEXT_PRIMARY);
        UIManager.put("ComboBox.selectionBackground", ACCENT_CYAN);
        UIManager.put("ComboBox.selectionForeground", BG_ROOT);
    }

    public static JPanel createCardPanel(LayoutManager layout) {
        JPanel panel = new JPanel(layout) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g2.setColor(BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBackground(BG_CARD);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        return panel;
    }

    public static JLabel createSectionLabel(String title) {
        JLabel lbl = new JLabel(title.toUpperCase());
        lbl.setFont(FONT_SECTION);
        lbl.setForeground(ACCENT_CYAN);
        lbl.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
        return lbl;
    }

    public static JButton createActionButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text) {
            private boolean hovered = false;
            {
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
                });
            }
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color base = isEnabled() ? bg : BG_CARD_ALT;
                if (hovered && isEnabled()) {
                    base = brighten(base, 1.14f);
                }
                g2.setColor(base);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                g2.setColor(brighten(base, 1.25f));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        btn.setFont(FONT_BOLD);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setOpaque(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setMargin(new Insets(6, 12, 6, 12));
        btn.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        return btn;
    }

    public static JToggleButton createStyledToggle(String text, Color activeAccent, boolean selected) {
        JToggleButton btn = new JToggleButton(text, selected) {
            private boolean hovered = false;
            {
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
                });
            }
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (isSelected()) {
                    g2.setColor(new Color(activeAccent.getRed(), activeAccent.getGreen(), activeAccent.getBlue(), 48));
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                    g2.setColor(activeAccent);
                    g2.setStroke(new BasicStroke(1.6f));
                    g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 8, 8);
                } else {
                    g2.setColor(hovered ? BG_CARD : BG_INPUT);
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                    g2.setColor(BORDER);
                    g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                }
                g2.dispose();
                setForeground(isSelected() ? TEXT_PRIMARY : TEXT_MUTED);
                super.paintComponent(g);
            }
        };
        btn.setFont(FONT_BOLD);
        btn.setFocusPainted(false);
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setOpaque(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        return btn;
    }

    public static void styleCheckBox(JCheckBox cb) {
        cb.setOpaque(false);
        cb.setForeground(TEXT_PRIMARY);
        cb.setFont(FONT_SMALL);
        cb.setFocusPainted(false);
        cb.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    public static void styleComboBox(JComboBox<?> box) {
        box.setBackground(BG_INPUT);
        box.setForeground(TEXT_PRIMARY);
        box.setFont(FONT_BODY);
        Border line = BorderFactory.createLineBorder(BORDER, 1);
        box.setBorder(line);
    }

    public static void styleSlider(JSlider slider) {
        slider.setOpaque(false);
        slider.setForeground(ACCENT_CYAN);
        slider.setFocusable(false);
    }

    public static void styleScrollPane(JScrollPane scroll) {
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        scroll.getVerticalScrollBar().setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                this.thumbColor = BORDER_BRIGHT;
                this.trackColor = BG_PANEL;
            }
            @Override
            protected JButton createDecreaseButton(int orientation) { return zeroButton(); }
            @Override
            protected JButton createIncreaseButton(int orientation) { return zeroButton(); }
            private JButton zeroButton() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }
        });
    }

    public static Color brighten(Color c, float factor) {
        int r = Math.min(255, (int) (c.getRed() * factor));
        int g = Math.min(255, (int) (c.getGreen() * factor));
        int b = Math.min(255, (int) (c.getBlue() * factor));
        return new Color(r, g, b, c.getAlpha());
    }
}
