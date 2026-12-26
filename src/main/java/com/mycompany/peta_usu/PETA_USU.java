/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 */

package com.mycompany.peta_usu;

import com.mycompany.peta_usu.ui.UiTheme;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import javax.swing.*;

/**
 * PETA_USU - Main entry point
 * User langsung ke MapFrame (no login)
 * Admin bisa akses via LoginFrame terpisah
 * 
 * === 4 PILAR OOP ===
 * 1. ENCAPSULATION: Method showWelcomeScreen() PRIVATE (hide UI logic)
 * 2. INHERITANCE: Anonymous JPanel extends JPanel + override paintComponent
 * 3. POLYMORPHISM: Override paintComponent() untuk gradient background
 * 4. ABSTRACTION: Method main() sembunyikan detail SwingUtilities.invokeLater
 * 
 * @author PETA_USU Team
 */
public class PETA_USU {

    public static void main(String[] args) {
        // Pasang tema aplikasi
        UiTheme.install();

        // Show splash screen dengan pilihan
        SwingUtilities.invokeLater(() -> {
            showWelcomeScreen();
        });
    }
    
    private static void showWelcomeScreen() {
        JFrame welcomeFrame = new JFrame("PetaUSU - Navigasi Kampus USU");
        welcomeFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        welcomeFrame.setSize(860, 540);
        welcomeFrame.setLocationRelativeTo(null);
        welcomeFrame.setResizable(false);
        
        // ========== POLYMORPHISM: PhotoPanel meng-override paintComponent ==========
        JPanel panel = new UiTheme.PhotoPanel(null, "resources/biro-usu.jpg");
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(80, 60, 40, 60));
        
        JLabel campusLabel = new JLabel("UNIVERSITAS SUMATERA UTARA");
        campusLabel.setFont(UiTheme.font(Font.BOLD, 13));
        campusLabel.setForeground(new Color(0xA7E3C1));
        panel.add(campusLabel);
        panel.add(Box.createVerticalStrut(10));
        
        JLabel titleLabel = new JLabel("Selamat Datang di PetaUSU");
        titleLabel.setFont(UiTheme.font(Font.BOLD, 36));
        titleLabel.setForeground(Color.WHITE);
        panel.add(titleLabel);
        panel.add(Box.createVerticalStrut(6));
        
        JLabel subtitleLabel = new JLabel("Cari gedung dan rute di dalam kampus, lengkap dengan info jalan ditutup.");
        subtitleLabel.setFont(UiTheme.font(Font.PLAIN, 15));
        subtitleLabel.setForeground(new Color(0xE3F4EA));
        panel.add(subtitleLabel);
        panel.add(Box.createVerticalStrut(44));
        
        // Tombol pengguna
        JButton userButton = UiTheme.button("Lihat Peta Kampus", Color.WHITE, UiTheme.GREEN_DARK);
        userButton.setFont(UiTheme.font(Font.BOLD, 16));
        userButton.setMaximumSize(new Dimension(300, 52));
        
        userButton.addActionListener(e -> {
            welcomeFrame.dispose();
            try {
                MapFrame mapFrame = new MapFrame("guest");
                mapFrame.setVisible(true);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(null, 
                    "Error membuka peta: " + ex.getMessage(), 
                    "Error", 
                    JOptionPane.ERROR_MESSAGE);
            }
        });
        
        panel.add(userButton);
        panel.add(Box.createVerticalStrut(12));
        
        // Tombol admin
        JButton adminButton = UiTheme.button("Login Admin", UiTheme.GREEN, Color.WHITE);
        adminButton.setFont(UiTheme.font(Font.BOLD, 15));
        adminButton.setMaximumSize(new Dimension(300, 48));
        
        adminButton.addActionListener(e -> {
            welcomeFrame.dispose();
            LoginFrame loginFrame = new LoginFrame();
            loginFrame.setVisible(true);
        });
        
        panel.add(adminButton);
        panel.add(Box.createVerticalGlue());
        
        JLabel infoLabel = new JLabel("Pengguna dapat langsung melihat peta. Admin perlu login untuk membuka panel.");
        infoLabel.setFont(UiTheme.font(Font.PLAIN, 13));
        infoLabel.setForeground(new Color(0xD5EBDD));
        panel.add(infoLabel);
        
        welcomeFrame.add(panel);
        welcomeFrame.setVisible(true);
    }
}
