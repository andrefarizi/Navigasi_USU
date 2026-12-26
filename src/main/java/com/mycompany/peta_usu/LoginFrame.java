/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package com.mycompany.peta_usu;

import com.mycompany.peta_usu.ui.UiTheme;
import com.mycompany.peta_usu.middleware.AuthMiddleware;
import javax.swing.*;
import java.awt.*;

/**
 * LoginFrame - Login HANYA untuk Admin
 * User tidak perlu login, langsung ke MapFrame
 * 
 * === 4 PILAR OOP YANG DITERAPKAN ===
 * 
 * 1. ENCAPSULATION (Enkapsulasi):
 *    - Field usernameField, passwordField, loginButton PRIVATE
 *    - Tidak bisa diakses dari luar class
 *    - Method setupLoginUI() dan login() PRIVATE (internal only)
 *    - Tujuan: Keamanan form login, cegah manipulasi dari luar
 * 
 * 2. INHERITANCE (Pewarisan):
 *    - Class ini EXTENDS JFrame (parent: javax.swing.JFrame)
 *    - Mewarisi method dari JFrame:
 *      • setTitle() - set judul window
 *      • setSize() - set ukuran window
 *      • setDefaultCloseOperation() - set close behavior
 *      • setLocationRelativeTo() - posisi window
 *      • setVisible() - show/hide window
 *      • add() - tambah component ke frame
 *      • setContentPane() - set main container
 *      • pack() - resize sesuai component
 *    - Anonymous inner class: new JPanel() { paintComponent() } → override method dari JPanel
 * 
 * 3. POLYMORPHISM (Polimorfisme):
 *    - Override paintComponent() untuk custom background image
 *    - ActionListener lambda: berbagai button, behavior berbeda
 *    - loginButton.addActionListener(e -> login()) → polymorphic callback
 * 
 * 4. ABSTRACTION (Abstraksi):
 *    - LoginFrame ABSTRAKSI dari proses autentikasi kompleks
 *    - User cukup new LoginFrame() → form login muncul
 *    - Tidak perlu tahu: AuthMiddleware, UserDAO, database connection
 *    - Klik login → otomatis validasi, autentikasi, buka AdminDashboard
 *    - Sembunyikan kompleksitas di balik UI sederhana
 * 
 * @author PETA_USU Team
 */
public class LoginFrame extends javax.swing.JFrame {
    // === ENCAPSULATION: Semua field UI PRIVATE ===
    // usernameField, passwordField tidak bisa diakses dari luar
    // Cegah manipulasi input dari class lain
    private JTextField usernameField;
    private JPasswordField passwordField;
    private JButton loginButton;
    private JButton backButton;
    private JCheckBox showPassword;
    private static final java.util.logging.Logger logger = java.util.logging.Logger.getLogger(LoginFrame.class.getName());
    
    
    /**
     * Creates new form LoginFrame
     */
    public LoginFrame() {
        initComponents();
        setupLoginUI();
    }
    
    private void setupLoginUI() {
        setTitle("Admin Login - Peta USU");
        setSize(860, 580);
        setMinimumSize(new Dimension(480, 520));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        // === POLYMORPHISM: PhotoPanel & Card meng-override paintComponent() ===
        // Behavior custom: tampilkan foto kampus dan kartu bersudut bulat
        JPanel mainPanel = new UiTheme.PhotoPanel(new GridBagLayout(), "resources/biro-usu.jpg");
        JPanel loginPanel = new UiTheme.Card(new GridBagLayout(), 32);

        JLabel titleLabel = new JLabel("Login Admin");
        titleLabel.setFont(UiTheme.font(Font.BOLD, 26));
        titleLabel.setForeground(UiTheme.GREEN_DARK);

        JLabel subtitleLabel = new JLabel("Masuk untuk mengelola data Peta USU");
        subtitleLabel.setForeground(UiTheme.MUTED);

        usernameField = new JTextField(22);
        usernameField.setFont(UiTheme.font(Font.PLAIN, 14));
        passwordField = new JPasswordField(22);
        passwordField.setFont(UiTheme.font(Font.PLAIN, 14));

        showPassword = new JCheckBox("Tampilkan password");
        showPassword.setOpaque(false);
        char hiddenChar = passwordField.getEchoChar();
        showPassword.addActionListener(e ->
            passwordField.setEchoChar(showPassword.isSelected() ? (char) 0 : hiddenChar));

        loginButton = UiTheme.primaryButton("Masuk");
        loginButton.setFont(UiTheme.font(Font.BOLD, 15));
        loginButton.addActionListener(e -> login());
        getRootPane().setDefaultButton(loginButton); // Enter langsung login

        backButton = UiTheme.secondaryButton("Kembali");
        backButton.addActionListener(e -> {
            dispose();
            // Kembali ke halaman welcome
            PETA_USU.main(new String[]{});
        });

        addRow(loginPanel, titleLabel, 0, 24);
        addRow(loginPanel, subtitleLabel, 2, 20);
        addRow(loginPanel, new JLabel("Username"), 22, 18);
        addRow(loginPanel, usernameField, 5, 38);
        addRow(loginPanel, new JLabel("Password"), 14, 18);
        addRow(loginPanel, passwordField, 5, 38);
        addRow(loginPanel, showPassword, 8, 22);
        addRow(loginPanel, loginButton, 18, 42);
        addRow(loginPanel, backButton, 8, 38);

        mainPanel.add(loginPanel);
        setContentPane(mainPanel);
    }
    
    /** Tambah satu baris selebar kartu login. */
    private void addRow(JPanel panel, JComponent component, int gapAbove, int minHeight) {
        Dimension size = component.getPreferredSize();
        component.setPreferredSize(new Dimension(Math.max(300, size.width), Math.max(minHeight, size.height)));
        GridBagConstraints row = new GridBagConstraints();
        row.gridx = 0;
        row.fill = GridBagConstraints.HORIZONTAL;
        row.insets = new Insets(gapAbove, 0, 0, 0);
        panel.add(component, row);
    }
    
    private void login() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        
        if (username.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this, 
                "Username dan Password harus diisi!", 
                "Error", 
                JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        // Gunakan middleware untuk autentikasi
        if (AuthMiddleware.authenticateAdmin(username, password)) {
            try {
            JOptionPane.showMessageDialog(this,
                "Login Berhasil!\n\nSelamat datang, " + AuthMiddleware.getCurrentUser().getName() + "!",
                "Login Berhasil",
                JOptionPane.INFORMATION_MESSAGE);
            
            // Sukses login sebagai admin, buka AdminDashboard
            com.mycompany.peta_usu.ui.AdminDashboard adminFrame = new com.mycompany.peta_usu.ui.AdminDashboard();
            adminFrame.setVisible(true);
            this.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this,
                    "Error membuka admin panel: " + ex.getMessage(),
                    "Error",
                    JOptionPane.ERROR_MESSAGE);
                logger.severe("Error opening admin panel: " + ex.getMessage());
                ex.printStackTrace();
            }
        } else {
            JOptionPane.showMessageDialog(this,
                "Username atau password salah!\nAtau Anda bukan admin.",
                "Login Gagal",
                JOptionPane.ERROR_MESSAGE);
        }
    }
    
    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 400, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 300, Short.MAX_VALUE)
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        UiTheme.install();

        /* Create and display the form */
        java.awt.EventQueue.invokeLater(() -> new LoginFrame().setVisible(true));
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    // End of variables declaration//GEN-END:variables
}
