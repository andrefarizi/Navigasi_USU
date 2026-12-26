package com.mycompany.peta_usu.ui;

import com.mycompany.peta_usu.PETA_USU;
import com.mycompany.peta_usu.dao.MarkerDAO;
import com.mycompany.peta_usu.dao.ReportDAO;
import com.mycompany.peta_usu.dao.RoadDAO;
import com.mycompany.peta_usu.dao.RoadClosureDAO;
import com.mycompany.peta_usu.middleware.AuthMiddleware;
import com.mycompany.peta_usu.models.Marker;
import com.mycompany.peta_usu.models.Report;
import com.mycompany.peta_usu.models.Road;
import com.mycompany.peta_usu.models.RoadClosure;
import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.sql.Timestamp;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;

/**
 * Admin Dashboard - Versi Clean tanpa Search, Profile, Settings
 * Hanya Homepage, Maps, dan CRUD Panels untuk semua tabel
 * 
 * === 4 PILAR OOP YANG DITERAPKAN ===
 * 
 * 1. ENCAPSULATION (Enkapsulasi):
 *    - Semua panel (sidebarPanel, contentPanel, homePanel) PRIVATE
 *    - Tidak bisa diakses dari class lain
 *    - Method createSidebar(), createHomePanel() PRIVATE (internal use only)
 *    - Tujuan: Kontrol penuh terhadap tampilan UI
 * 
 * 2. INHERITANCE (Pewarisan):
 *    - Class ini EXTENDS JFrame (parent: javax.swing.JFrame)
 *      Mewarisi method: setTitle(), setSize(), setDefaultCloseOperation(), setLocationRelativeTo(), 
 *      setVisible(), add(), dispose(), setContentPane(), pack(), setResizable()
 *    - Dapatkan method: setTitle(), setSize(), add(), setVisible(), dll GRATIS
 *    - Tidak perlu coding dari nol, tinggal pakai warisan dari JFrame
 * 
 * 3. POLYMORPHISM (Polimorfisme):
 *    - Method setTitle() dipanggil dengan parameter String (dari JFrame)
 *    - Method add() bisa terima Component berbeda (Panel, Label, Button)
 *    - ActionListener lambda di menu: satu pattern, banyak menu berbeda
 * 
 * 4. ABSTRACTION (Abstraksi):
 *    - Dashboard ini ABSTRAKSI dari UI kompleks Swing
 *    - User cukup new AdminDashboard() → dashboard langsung muncul
 *    - Tidak perlu tahu detail: JPanel, BorderLayout, CardLayout, BoxLayout
 *    - Sembunyikan kompleksitas UI, tampilkan dashboard siap pakai
 * 
 */
public class AdminDashboard extends JFrame {
    private JPanel sidebarPanel, contentPanel;
    private JPanel homePanel, statsPanel;
    private JLabel lblTotalGedung, lblTotalFakultas, lblTotalReport, lblTotalMarker;
    private JLabel lblUnreadReports, lblActiveClosures;
    private JLabel lblTotalJalan, lblTotalFasilitas;
    private JPanel recentActivityPanel;
    private JPanel chartPanel;
    private final Map<String, JButton> menuItems = new LinkedHashMap<>();
    private String activePanel = "HOME";
    private List<Report> chartReports = List.of(); // Diisi sekali saat dimuat, bukan tiap kali digambar
    
    public AdminDashboard() {
        // Check middleware - pastikan user adalah admin
        try {
            AuthMiddleware.requireAdmin();
        } catch (SecurityException e) {
            JOptionPane.showMessageDialog(null,
                "Akses ditolak! Hanya admin yang dapat mengakses halaman ini.",
                "Akses Ditolak",
                JOptionPane.ERROR_MESSAGE);
            System.exit(0);
        }
        
        initComponents();
        loadDashboardStatistics();
        setVisible(true);
    }
    
    private void initComponents() {
        setTitle("Admin Dashboard - Peta USU");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 760);
        setMinimumSize(new Dimension(1000, 640));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());
        
        // Sidebar
        createSidebar();
        add(sidebarPanel, BorderLayout.WEST);
        
        // Content Panel
        contentPanel = new JPanel(new CardLayout());
        contentPanel.setBackground(Color.WHITE);
        
        // Home Panel dengan statistik
        createHomePanel();
        contentPanel.add(homePanel, "HOME");
        
        // CRUD Panels
        contentPanel.add(new ReportsPanel(), "REPORTS");
        contentPanel.add(new AdminMapPanel(AuthMiddleware.getCurrentUser().getUserId()), "MARKERS");
        contentPanel.add(new RoadMapPanel(AuthMiddleware.getCurrentUser().getUserId()), "ROADMAP");
        contentPanel.add(new RoadClosurePanel(AuthMiddleware.getCurrentUser().getUserId()), "CLOSURES");
        
        add(contentPanel, BorderLayout.CENTER);
    }
    
    private void createSidebar() {
        sidebarPanel = new JPanel();
        sidebarPanel.setPreferredSize(new Dimension(230, 700));
        sidebarPanel.setBackground(UiTheme.GREEN_DARK);
        sidebarPanel.setBorder(BorderFactory.createEmptyBorder(22, 14, 18, 14));
        sidebarPanel.setLayout(new BoxLayout(sidebarPanel, BoxLayout.Y_AXIS));
        
        // Logo/Title
        JLabel title = new JLabel("PetaUSU");
        title.setFont(UiTheme.font(Font.BOLD, 24));
        title.setForeground(Color.WHITE);
        title.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 0));
        sidebarPanel.add(title);
        
        JLabel subtitle = new JLabel("Panel Admin");
        subtitle.setForeground(new Color(0xA7E3C1));
        subtitle.setBorder(BorderFactory.createEmptyBorder(0, 12, 26, 0));
        sidebarPanel.add(subtitle);
        
        // Menu Items
        addMenuItem("Beranda", "HOME");
        addMenuItem("Laporan User", "REPORTS");
        addMenuItem("Marker Peta", "MARKERS");
        addMenuItem("Peta Jalan", "ROADMAP");
        addMenuItem("Penutupan Jalan", "CLOSURES");
        highlightMenu();
        
        sidebarPanel.add(Box.createVerticalGlue());
        
        // Logout Button
        JButton btnLogout = UiTheme.button("Keluar", UiTheme.DANGER, Color.WHITE);
        btnLogout.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        btnLogout.addActionListener(e -> logout());
        sidebarPanel.add(btnLogout);
    }
    
    private void addMenuItem(String text, String panelName) {
        JButton menuItem = UiTheme.button(text, UiTheme.GREEN_DARK, Color.WHITE);
        menuItem.setFont(UiTheme.font(Font.PLAIN, 15));
        menuItem.setHorizontalAlignment(SwingConstants.LEFT);
        menuItem.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        menuItem.addActionListener(e -> showPanel(panelName));
        
        // ========== POLYMORPHISM: Anonymous MouseAdapter + Override ==========
        menuItem.addMouseListener(new MouseAdapter() {
            @Override  // ← POLYMORPHISM: Override untuk hover effect
            public void mouseEntered(MouseEvent e) {
                menuItem.setBackground(UiTheme.GREEN);
            }
            
            @Override  // ← POLYMORPHISM: Override untuk remove hover
            public void mouseExited(MouseEvent e) {
                highlightMenu();
            }
        });
        
        menuItems.put(panelName, menuItem);
        sidebarPanel.add(menuItem);
        sidebarPanel.add(Box.createRigidArea(new Dimension(0, 6)));
    }
    
    /** Tandai menu yang sedang dibuka. */
    private void highlightMenu() {
        menuItems.forEach((name, item) -> {
            boolean active = name.equals(activePanel);
            item.setBackground(active ? UiTheme.GREEN : UiTheme.GREEN_DARK);
            item.setFont(UiTheme.font(active ? Font.BOLD : Font.PLAIN, 15));
        });
    }
    
    private void createHomePanel() {
        homePanel = new JPanel(new BorderLayout(0, 18));
        homePanel.setBackground(UiTheme.BACKGROUND);
        homePanel.setBorder(BorderFactory.createEmptyBorder(24, 26, 24, 26));
        
        // Header Panel dengan Welcome Message
        JLabel title = new JLabel("Beranda");
        title.setFont(UiTheme.font(Font.BOLD, 26));
        title.setForeground(UiTheme.TEXT);
        
        JLabel welcomeMsg = new JLabel("Selamat datang, " + AuthMiddleware.getCurrentUser().getName());
        welcomeMsg.setFont(UiTheme.font(Font.PLAIN, 14));
        welcomeMsg.setForeground(UiTheme.MUTED);
        
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setOpaque(false);
        headerPanel.add(title, BorderLayout.NORTH);
        headerPanel.add(welcomeMsg, BorderLayout.SOUTH);
        homePanel.add(headerPanel, BorderLayout.NORTH);
        
        // Kartu statistik
        statsPanel = new JPanel(new GridLayout(2, 4, 14, 14));
        statsPanel.setOpaque(false);
        statsPanel.add(createStatCard("Laporan belum dibaca", lblUnreadReports = new JLabel("0"), UiTheme.DANGER));
        statsPanel.add(createStatCard("Jalan sedang ditutup", lblActiveClosures = new JLabel("0"), UiTheme.WARNING));
        statsPanel.add(createStatCard("Total laporan", lblTotalReport = new JLabel("0"), UiTheme.GREEN));
        statsPanel.add(createStatCard("Total jalan", lblTotalJalan = new JLabel("0"), UiTheme.GREEN));
        statsPanel.add(createStatCard("Fakultas", lblTotalFakultas = new JLabel("0"), UiTheme.GREEN));
        statsPanel.add(createStatCard("Gedung", lblTotalGedung = new JLabel("0"), UiTheme.GREEN));
        statsPanel.add(createStatCard("Fasilitas", lblTotalFasilitas = new JLabel("0"), UiTheme.GREEN));
        statsPanel.add(createStatCard("Semua marker", lblTotalMarker = new JLabel("0"), UiTheme.GREEN));
        
        // Aktivitas terakhir & grafik
        JPanel bottomSection = new JPanel(new GridLayout(1, 2, 14, 0));
        bottomSection.setOpaque(false);
        recentActivityPanel = createRecentActivityPanel();
        bottomSection.add(recentActivityPanel);
        chartPanel = createChartPanel();
        bottomSection.add(chartPanel);
        
        JPanel mainContent = new JPanel(new BorderLayout(0, 14));
        mainContent.setOpaque(false);
        mainContent.add(statsPanel, BorderLayout.NORTH);
        mainContent.add(bottomSection, BorderLayout.CENTER);
        homePanel.add(mainContent, BorderLayout.CENTER);
    }
    
    private JPanel createStatCard(String title, JLabel lblValue, Color accent) {
        JPanel card = new UiTheme.Card(new BorderLayout(0, 2), 16);
        
        JLabel lblTitle = new JLabel(title);
        lblTitle.setForeground(UiTheme.MUTED);
        card.add(lblTitle, BorderLayout.NORTH);
        
        lblValue.setFont(UiTheme.font(Font.BOLD, 32));
        lblValue.setForeground(accent);
        card.add(lblValue, BorderLayout.CENTER);
        return card;
    }
    
    private JPanel createRecentActivityPanel() {
        JPanel panel = new UiTheme.Card(new BorderLayout(), 18);
        
        JLabel title = new JLabel("Aktivitas Terakhir");
        title.setFont(UiTheme.font(Font.BOLD, 16));
        title.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        panel.add(title, BorderLayout.NORTH);
        
        // Activity list
        JPanel activityList = new JPanel();
        activityList.setLayout(new BoxLayout(activityList, BoxLayout.Y_AXIS));
        activityList.setBackground(Color.WHITE);
        
        JScrollPane scrollPane = new JScrollPane(activityList);
        scrollPane.setBorder(null);
        scrollPane.setPreferredSize(new Dimension(0, 250));
        panel.add(scrollPane, BorderLayout.CENTER);
        
        return panel;
    }
    
    private JPanel createChartPanel() {
        JPanel panel = new UiTheme.Card(new BorderLayout(), 18);
        
        JLabel title = new JLabel("Laporan per Bulan (6 Bulan Terakhir)");
        title.setFont(UiTheme.font(Font.BOLD, 16));
        title.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        panel.add(title, BorderLayout.NORTH);
        
        // Chart area
        JPanel chartArea = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                drawBarChart(g, getWidth(), getHeight());
            }
        };
        chartArea.setBackground(Color.WHITE);
        chartArea.setPreferredSize(new Dimension(0, 250));
        
        panel.add(chartArea, BorderLayout.CENTER);
        
        return panel;
    }
    
    private void drawBarChart(Graphics g, int width, int height) {
        Graphics2D g2d = (Graphics2D) g;
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        
        // Get report data per month
        Map<String, Integer> monthlyData = getMonthlyReportData();
        
        if (monthlyData.isEmpty()) {
            g2d.setColor(Color.GRAY);
            g2d.setFont(UiTheme.font(Font.PLAIN, 14));
            String msg = "Tidak ada data laporan";
            FontMetrics fm = g2d.getFontMetrics();
            int msgWidth = fm.stringWidth(msg);
            g2d.drawString(msg, (width - msgWidth) / 2, height / 2);
            return;
        }
        
        int bottom = height - 26;                 // Garis dasar, di bawahnya nama bulan
        int maxHeight = bottom - 26;              // Sisakan ruang untuk angka
        int slot = width / monthlyData.size();
        int barWidth = Math.min(44, slot / 2);
        int maxValue = Math.max(1, monthlyData.values().stream().max(Integer::compareTo).orElse(1));
        
        g2d.setColor(UiTheme.BORDER);
        g2d.drawLine(0, bottom, width, bottom);
        
        int center = slot / 2;
        for (Map.Entry<String, Integer> entry : monthlyData.entrySet()) {
            int barHeight = entry.getValue() * maxHeight / maxValue;
            int y = bottom - barHeight;
            
            g2d.setColor(UiTheme.GREEN);
            g2d.fillRoundRect(center - barWidth / 2, y, barWidth, barHeight, 8, 8);
            if (barHeight > 8) {
                g2d.fillRect(center - barWidth / 2, bottom - 8, barWidth, 8); // Alas rata di garis dasar
            }
            
            g2d.setFont(UiTheme.font(Font.BOLD, 12));
            g2d.setColor(entry.getValue() == 0 ? UiTheme.MUTED : UiTheme.TEXT);
            String value = String.valueOf(entry.getValue());
            g2d.drawString(value, center - g2d.getFontMetrics().stringWidth(value) / 2, y - 6);
            
            g2d.setFont(UiTheme.font(Font.PLAIN, 12));
            g2d.setColor(UiTheme.MUTED);
            g2d.drawString(entry.getKey(),
                center - g2d.getFontMetrics().stringWidth(entry.getKey()) / 2, bottom + 18);
            center += slot;
        }
    }
    
    /** Jumlah laporan 6 bulan terakhir, urut dari yang paling lama. */
    private Map<String, Integer> getMonthlyReportData() {
        DateTimeFormatter label = DateTimeFormatter.ofPattern("MMM yy", Locale.forLanguageTag("id-ID"));
        YearMonth current = YearMonth.now();
        Map<String, Integer> monthlyData = new LinkedHashMap<>();
        for (int i = 5; i >= 0; i--) {
            monthlyData.put(current.minusMonths(i).format(label), 0);
        }
        for (Report report : chartReports) {
            YearMonth month = YearMonth.from(report.getCreatedAt().toLocalDateTime());
            monthlyData.computeIfPresent(month.format(label), (key, count) -> count + 1);
        }
        return monthlyData;
    }
    
    private void loadRecentActivities() {
        JPanel activityList = (JPanel) ((JScrollPane) recentActivityPanel.getComponent(1)).getViewport().getView();
        activityList.removeAll();
        
        try {
            ReportDAO reportDAO = new ReportDAO();
            RoadClosureDAO closureDAO = new RoadClosureDAO();
            
            List<Report> recentReports = reportDAO.getAllReports();
            List<RoadClosure> recentClosures = closureDAO.getActiveClosures();
            
            int count = 0;
            
            // Show last 5 reports
            for (int i = 0; i < Math.min(3, recentReports.size()); i++) {
                Report report = recentReports.get(i);
                String timeStr = getTimeAgo(report.getCreatedAt());
                String activity = report.getUserName() + " melaporkan " + 
                                report.getReportType().toString().toLowerCase().replace('_', ' ') + 
                                " - " + timeStr;
                activityList.add(createActivityItem(activity, !report.isRead()));
                count++;
            }
            
            // Show last 2 closures
            for (int i = 0; i < Math.min(2, recentClosures.size()); i++) {
                RoadClosure closure = recentClosures.get(i);
                String timeStr = getTimeAgo(closure.getCreatedAt());
                String activity = closure.getRoadName() + ": " + 
                                switch (closure.getClosureType()) {
                                    case TEMPORARY -> "ditutup sementara";
                                    case PERMANENT -> "ditutup permanen";
                                    case ONE_WAY -> "satu arah";
                                } + " - " + timeStr;
                activityList.add(createActivityItem(activity, false));
                count++;
            }
            
            if (count == 0) {
                JLabel noActivity = new JLabel("Belum ada aktivitas");
                noActivity.setFont(UiTheme.font(Font.ITALIC, 12));
                noActivity.setForeground(Color.GRAY);
                activityList.add(noActivity);
            }
            
        } catch (Exception e) {
            e.printStackTrace();
        }
        
        activityList.revalidate();
        activityList.repaint();
    }
    
    private JPanel createActivityItem(String text, boolean isNew) {
        JPanel item = new JPanel(new BorderLayout(10, 5));
        item.setBackground(isNew ? new Color(255, 245, 245) : Color.WHITE);
        item.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(230, 230, 230)),
            BorderFactory.createEmptyBorder(8, 5, 8, 5)
        ));
        item.setMaximumSize(new Dimension(Integer.MAX_VALUE, 50));
        
        JLabel lblText = new JLabel("<html>" + text + "</html>");
        lblText.setFont(UiTheme.font(Font.PLAIN, 12));
        
        if (isNew) {
            JLabel badge = new JLabel("●");
            badge.setForeground(UiTheme.DANGER);
            badge.setFont(UiTheme.font(Font.BOLD, 16));
            item.add(badge, BorderLayout.WEST);
        }
        
        item.add(lblText, BorderLayout.CENTER);
        
        return item;
    }
    
    private String getTimeAgo(Timestamp timestamp) {
        long diff = System.currentTimeMillis() - timestamp.getTime();
        long seconds = diff / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;
        long days = hours / 24;
        
        if (days > 0) return days + " hari lalu";
        if (hours > 0) return hours + " jam lalu";
        if (minutes > 0) return minutes + " menit lalu";
        return "Baru saja";
    }
    
    private void loadDashboardStatistics() {
        SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
            private int totalFakultas = 0;
            private int totalGedung = 0;
            private int totalReport = 0;
            private int totalJalan = 0;
            private int unreadReports = 0;
            private int activeClosures = 0;
            private int totalMarker = 0;
            private int totalFasilitas = 0;
            private List<Report> reports = List.of();
            
            @Override
            protected Void doInBackground() throws Exception {
                try {
                    
                    // Load Marker statistics (Fakultas & Gedung dari markers table)
                    MarkerDAO markerDAO = new MarkerDAO();
                    
                    // Hitung Fakultas dari markers dengan type "Fakultas"
                    List<Marker> fakultasList = markerDAO.getMarkersByType("Fakultas");
                    totalFakultas = fakultasList.size();
                    
                    // Gedung bisa tersimpan sebagai "Gedung" atau "Building"
                    totalGedung = markerDAO.getMarkersByType("Gedung").size()
                        + markerDAO.getMarkersByType("Building").size();
                    totalMarker = markerDAO.getAllMarkers().size();
                    
                    // Hitung Fasilitas dari markers dengan type "Fasilitas"
                    List<Marker> fasilitasList = markerDAO.getMarkersByType("Fasilitas");
                    totalFasilitas = fasilitasList.size();
                    
                    // Load Report statistics
                    ReportDAO reportDAO = new ReportDAO();
                    List<Report> reportsList = reportDAO.getAllReports();
                    totalReport = reportsList.size();
                    reports = reportsList;
                    unreadReports = reportDAO.getUnreadCount();
                    
                    // Load Road statistics - Total Jalan dari roads table
                    RoadDAO roadDAO = new RoadDAO();
                    List<Road> roadsList = roadDAO.getAllRoads();
                    totalJalan = roadsList.size();
                    
                    // Load Road Closure statistics
                    RoadClosureDAO closureDAO = new RoadClosureDAO();
                    List<RoadClosure> closuresList = closureDAO.getActiveClosures();
                    activeClosures = (int) closuresList.stream().filter(RoadClosure::isCurrentlyActive).count()
                        + (int) roadsList.stream().filter(r -> r.getRoadType() == Road.RoadType.CLOSED).count();
                    
                    
                } catch (Exception e) {
                    System.err.println("Failed to load statistics: " + e.getMessage());
                    e.printStackTrace();
                }
                return null;
            }
            
            @Override
            protected void done() {
                lblTotalFakultas.setText(String.valueOf(totalFakultas));
                lblTotalGedung.setText(String.valueOf(totalGedung));
                lblTotalReport.setText(String.valueOf(totalReport));
                lblTotalJalan.setText(String.valueOf(totalJalan));
                lblUnreadReports.setText(String.valueOf(unreadReports));
                lblActiveClosures.setText(String.valueOf(activeClosures));
                lblTotalMarker.setText(String.valueOf(totalMarker));
                lblTotalFasilitas.setText(String.valueOf(totalFasilitas));
                
                // Load recent activities
                loadRecentActivities();
                
                // Refresh chart
                chartReports = reports;
                if (chartPanel != null) {
                    chartPanel.repaint();
                }
            }
        };
        worker.execute();
    }
    
    private void showPanel(String panelName) {
        CardLayout cl = (CardLayout) contentPanel.getLayout();
        cl.show(contentPanel, panelName);
        activePanel = panelName;
        highlightMenu();
        
        // Refresh statistics if returning to home
        if ("HOME".equals(panelName)) {
            loadDashboardStatistics();
        }
    }
    
    private void logout() {
        int confirm = JOptionPane.showConfirmDialog(this,
            "Yakin ingin kembali ke halaman utama?",
            "Konfirmasi Keluar",
            JOptionPane.YES_NO_OPTION);
        
        if (confirm == JOptionPane.YES_OPTION) {
            AuthMiddleware.logout();
            this.dispose();
            
            // Return to welcome screen (halaman hijau)
            PETA_USU.main(new String[]{});
        }
    }
    
    public static void main(String[] args) {
        UiTheme.install();
        SwingUtilities.invokeLater(() -> new AdminDashboard());
    }
}
