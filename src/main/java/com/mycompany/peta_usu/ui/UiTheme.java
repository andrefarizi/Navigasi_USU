package com.mycompany.peta_usu.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

/**
 * UiTheme - Satu tempat untuk warna, font, dan komponen dasar aplikasi,
 * supaya semua layar tampil seragam.
 *
 * === INHERITANCE + POLYMORPHISM ===
 * Card EXTENDS JPanel dan override paintComponent() untuk sudut membulat.
 *
 * @author PETA_USU Team
 */
public final class UiTheme {

    public static final Color GREEN = new Color(0x1F7A4D);
    public static final Color GREEN_DARK = new Color(0x14532D);
    public static final Color GREEN_SOFT = new Color(0xE8F5EE);
    public static final Color BACKGROUND = new Color(0xF4F7F5);
    public static final Color BORDER = new Color(0xDDE5E0);
    public static final Color TEXT = new Color(0x1F2A24);
    public static final Color MUTED = new Color(0x66756C);
    public static final Color DANGER = new Color(0xD93A3A);
    public static final Color WARNING = new Color(0xE67E00);
    public static final Color INFO = new Color(0x1A73E8);

    public static final String FONT = "Segoe UI";

    private UiTheme() {
    }

    /** Pasang tema. Dipanggil sekali sebelum jendela pertama dibuat. */
    public static void install() {
        if (UIManager.getLookAndFeel() instanceof FlatLaf) {
            return;
        }
        FlatLaf.setGlobalExtraDefaults(Map.of("@accentColor", "#1F7A4D"));
        FlatLightLaf.setup();
        UIManager.put("defaultFont", font(Font.PLAIN, 13));
        UIManager.put("Button.arc", 10);
        UIManager.put("Component.arc", 10);
        UIManager.put("TextComponent.arc", 10);
        UIManager.put("Button.margin", new Insets(6, 14, 6, 14));
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.width", 11);
        UIManager.put("Table.rowHeight", 32);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.gridColor", BORDER);
        UIManager.put("Table.selectionBackground", new Color(0xCFE8DA));
        UIManager.put("Table.selectionForeground", TEXT);
        UIManager.put("TableHeader.background", GREEN_SOFT);
        UIManager.put("TableHeader.foreground", GREEN_DARK);
        UIManager.put("TableHeader.height", 34);
        UIManager.put("Panel.background", BACKGROUND);
        UIManager.put("OptionPane.background", Color.WHITE);
        UIManager.put("SplitPane.background", BACKGROUND);
        UIManager.put("TitledBorder.titleColor", GREEN_DARK);
    }

    public static Font font(int style, int size) {
        return new Font(FONT, style, size);
    }

    public static JButton primaryButton(String text) {
        return button(text, GREEN, Color.WHITE);
    }

    public static JButton secondaryButton(String text) {
        return button(text, Color.WHITE, GREEN_DARK);
    }

    public static JButton button(String text, Color background, Color foreground) {
        JButton button = new JButton(text);
        button.setFont(font(Font.BOLD, 13));
        button.setBackground(background);
        button.setForeground(foreground);
        button.setFocusPainted(false);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        if (!Color.WHITE.equals(background)) {
            button.putClientProperty(FlatClientProperties.STYLE, "borderWidth: 0; focusWidth: 0");
        }
        return button;
    }

    /** Judul halaman admin beserta penjelasan singkat. */
    public static JPanel pageHeader(String title, String description) {
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(font(Font.BOLD, 26));
        titleLabel.setForeground(TEXT);
        JLabel descriptionLabel = new JLabel(description);
        descriptionLabel.setFont(font(Font.PLAIN, 14));
        descriptionLabel.setForeground(MUTED);

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(titleLabel, BorderLayout.NORTH);
        header.add(descriptionLabel, BorderLayout.SOUTH);
        return header;
    }

    /** Panel putih bersudut bulat dengan garis tepi tipis. */
    public static class Card extends JPanel {
        private final Color fill;

        public Card(LayoutManager layout, int padding) {
            this(layout, padding, Color.WHITE);
        }

        public Card(LayoutManager layout, int padding, Color fill) {
            super(layout);
            this.fill = fill;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(padding, padding, padding, padding));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(fill);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            if (fill.getAlpha() == 255) {
                g.setColor(Color.WHITE.equals(fill) ? BORDER : fill);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            }
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** Latar foto kampus (memenuhi panel tanpa gepeng) dengan lapisan hijau agar teks terbaca. */
    public static class PhotoPanel extends JPanel {
        private final Image photo;

        public PhotoPanel(LayoutManager layout, String photoPath) {
            super(layout);
            ImageIcon icon = new ImageIcon(photoPath);
            photo = icon.getIconWidth() > 0 ? icon.getImage() : null;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            int w = getWidth();
            int h = getHeight();
            g.setColor(GREEN_DARK);
            g.fillRect(0, 0, w, h);
            if (photo != null) {
                double scale = Math.max(w / (double) photo.getWidth(null), h / (double) photo.getHeight(null));
                int pw = (int) Math.ceil(photo.getWidth(null) * scale);
                int ph = (int) Math.ceil(photo.getHeight(null) * scale);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(photo, (w - pw) / 2, (h - ph) / 2, pw, ph, null);
            }
            g.setPaint(new GradientPaint(0, 0, new Color(13, 56, 31, 235), w, 0, new Color(20, 83, 45, 120)));
            g.fillRect(0, 0, w, h);
            g.dispose();
        }
    }
}
