package ru.example.chat.client;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;

final class ChatTheme {
    static final Color BASE = new Color(0x12141F);
    static final Color SIDE = new Color(0x191C2A);
    static final Color FIELD = new Color(0x222638);
    static final Color BORDER = new Color(0x31364B);
    static final Color TEXT = new Color(0xF5F5FF);
    static final Color MUTED = new Color(0xADB3CB);
    static final Color ACCENT = new Color(0xB9AAFF);
    static final Color ACTIVE = new Color(0x3B335D);
    static final Color GREEN = new Color(0x78E6B5);
    static final Color RED = new Color(0xFFADB8);
    static final Font BODY = new Font(Font.DIALOG, Font.PLAIN, 14);
    static final Font EMOJI = new Font("Segoe UI Emoji", Font.PLAIN, 23);

    private ChatTheme() { }

    static JPanel panel(LayoutManager layout, Color color) {
        JPanel panel = new JPanel(layout);
        panel.setBackground(color);
        return panel;
    }

    static JLabel label(String text, float size, Color color, boolean bold) {
        JLabel label = new JLabel(text);
        label.setFont(BODY.deriveFont(bold ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
        label.putClientProperty("html.disable", true);
        return label;
    }

    static JTextField field(String text, int columns) {
        JTextField field = new JTextField(text, columns);
        field.setFont(BODY);
        field.setForeground(TEXT);
        field.setDisabledTextColor(MUTED);
        field.setCaretColor(ACCENT);
        field.setSelectionColor(ACTIVE);
        field.setBackground(FIELD);
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        return field;
    }

    static JButton button(String title, boolean accent) {
        JButton button = new JButton(title) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color background = !isEnabled() ? FIELD : accent ? ACCENT : getModel().isSelected() ? ACTIVE : FIELD;
                g.setColor(getModel().isRollover() && isEnabled() ? background.brighter() : background);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                if (isFocusOwner()) {
                    g.setColor(accent ? BASE : ACCENT);
                    g.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 9, 9);
                }
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        button.putClientProperty("html.disable", true);
        button.setForeground(accent ? BASE : TEXT);
        button.setFont(BODY.deriveFont(Font.BOLD));
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(9, 13, 9, 13));
        return button;
    }

    static JScrollPane scroll(Component component, Color background) {
        JScrollPane pane = new JScrollPane(component);
        pane.setBorder(BorderFactory.createEmptyBorder());
        pane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        pane.getViewport().setBackground(background);
        pane.getVerticalScrollBar().setUnitIncrement(20);
        pane.getVerticalScrollBar().setPreferredSize(new Dimension(9, 0));
        pane.getVerticalScrollBar().setUI(new BasicScrollBarUI() {
            @Override
            protected JButton createDecreaseButton(int orientation) { return noArrow(); }

            @Override
            protected JButton createIncreaseButton(int orientation) { return noArrow(); }

            @Override
            protected void paintTrack(Graphics g, JComponent c, Rectangle bounds) {
                g.setColor(background);
                g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }

            @Override
            protected void paintThumb(Graphics g, JComponent c, Rectangle bounds) {
                if (bounds.isEmpty() || !((JScrollBar) c).isEnabled()) return;
                g.setColor(BORDER);
                g.fillRoundRect(bounds.x + 2, bounds.y, bounds.width - 4, bounds.height, 5, 5);
            }

            private JButton noArrow() {
                JButton button = new JButton();
                Dimension size = new Dimension(0, 0);
                button.setPreferredSize(size);
                button.setMinimumSize(size);
                button.setMaximumSize(size);
                return button;
            }
        });
        return pane;
    }
}
