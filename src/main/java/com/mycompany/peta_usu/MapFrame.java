/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package com.mycompany.peta_usu;

import com.mycompany.peta_usu.dao.BuildingDAO;
import com.mycompany.peta_usu.dao.MarkerDAO;
import com.mycompany.peta_usu.dao.RoadDAO;
import com.mycompany.peta_usu.dao.RoadClosureDAO;
import com.mycompany.peta_usu.dao.ReportDAO;
import com.mycompany.peta_usu.models.Building;
import com.mycompany.peta_usu.models.Marker;
import com.mycompany.peta_usu.models.Road;
import com.mycompany.peta_usu.models.RoadClosure;
import com.mycompany.peta_usu.models.Report;
import com.mycompany.peta_usu.config.DatabaseConnection;
import com.mycompany.peta_usu.services.CampusArea;
import com.mycompany.peta_usu.services.DirectionsService;
import com.mycompany.peta_usu.services.GeoUtils;
import com.mycompany.peta_usu.services.RoadRestriction;
import com.mycompany.peta_usu.services.TrafficLevel;
import com.mycompany.peta_usu.services.TravelMode;
import com.mycompany.peta_usu.ui.UiTheme;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.json.*;
import org.jxmapviewer.JXMapViewer;
import org.jxmapviewer.input.PanMouseInputListener;
import org.jxmapviewer.viewer.DefaultTileFactory;
import org.jxmapviewer.viewer.DefaultWaypoint;
import org.jxmapviewer.viewer.GeoPosition;
import org.jxmapviewer.viewer.TileFactoryInfo;
import org.jxmapviewer.viewer.WaypointPainter;
import org.jxmapviewer.painter.CompoundPainter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.util.ArrayList;

/**
 * MapFrame - User Map View (Responsive)
 * Langsung accessible tanpa login
 * Integrated dengan database untuk building info
 * 
 * === 4 PILAR OOP YANG DITERAPKAN ===
 * 
 * 1. ENCAPSULATION (Enkapsulasi):
 *    - Field mapViewer, waypoints, userPosition PRIVATE
 *    - Method loadBuildingsFromDatabase(), handleMarkerClick() PRIVATE
 *    - Tujuan: Lindungi data map dari akses/modifikasi tidak sah
 *    - User hanya interaksi lewat UI, tidak bisa manipulasi waypoint langsung
 * 
 * 2. INHERITANCE (Pewarisan):
 *    - Class ini EXTENDS JFrame (parent: javax.swing.JFrame)
 *      Mewarisi method: setTitle(), setSize(), setDefaultCloseOperation(), setLocationRelativeTo(), setVisible(), add(), dispose()
 *    - Inner class CustomWaypoint EXTENDS DefaultWaypoint (parent: org.jxmapviewer.viewer.DefaultWaypoint)
 *      Mewarisi method: getPosition(), equals(), hashCode()
 *    - Dapat semua fitur DefaultWaypoint + tambahan: iconPath, buildingId, type
 *    - Tujuan: Reuse code dari JFrame dan DefaultWaypoint
 * 
 * 3. POLYMORPHISM (Polimorfisme):
 *    - MouseAdapter: Override mouseClicked() untuk handle klik marker
 *    - ComponentAdapter: Override componentResized() untuk responsive layout
 *    - DocumentListener: Override insertUpdate/removeUpdate untuk search real-time
 *    - Tujuan: Satu event listener, berbagai behavior tergantung event
 * 
 * 4. ABSTRACTION (Abstraksi):
 *    - MapFrame ABSTRAKSI dari JXMapViewer yang kompleks
 *    - User tidak perlu tahu: TileFactory, GeoPosition, WaypointPainter
 *    - Cukup new MapFrame(nim) → peta USU muncul dengan marker
 *    - Klik marker → info gedung muncul (tanpa tahu DAO/database)
 *    - Sembunyikan: database query, koordinat conversion, tile loading
 * 
 * @author PETA_USU Team
 */
public class MapFrame extends javax.swing.JFrame {
    private JXMapViewer mapViewer;
    private String studentNim;
    private Set<CustomWaypoint> waypoints;
    private JDialog loadingDialog;
    private JComboBox<String> titikAwalCombo;
    private JComboBox<String> titikTujuanCombo;
    private JPanel infoPanel; // Left sidebar untuk info gedung
    private JEditorPane infoPane; // Isi sidebar: info lokasi atau hasil rute
    private static final String INFO_HINT = "Klik ikon di peta untuk melihat detail lokasi, "
        + "atau pilih titik awal dan tujuan lalu tekan <b>Cari Rute</b>.<br><br>"
        + "Penanda biru <b>Posisi Saya</b> bisa digeser.";
    private CustomWaypoint selectedWaypoint; // Waypoint yang diklik
    
    // User position marker
    private GeoPosition userPosition;
    private boolean isDraggingUserMarker = false;
    private org.jxmapviewer.painter.Painter<JXMapViewer> overlayPainter; // Painter untuk overlay abu-abu
    private static final String USER_MARKER_NAME = "Posisi Saya";
    
    // === BATAS KAMPUS USU: mengikuti garis batas kampus sebenarnya (data/batas_usu.geojson) ===
    private static final CampusArea CAMPUS = CampusArea.getInstance();
    private static final GeoPosition USU_CENTER = CAMPUS.getCenter();
    
    // CATATAN: Di JXMapViewer, angka KECIL = zoom IN (dekat), angka BESAR = zoom OUT (jauh)
    private static final int TOTAL_ZOOM = 19;
    private static final int MIN_ZOOM = 1;     // Paling dekat (level Google 18)
    private static final int MAX_ZOOM = 3;     // Seluruh kampus terlihat (level Google 16)
    private static final int DEFAULT_ZOOM = 3;
    
    // Pan listener reference to preserve it when removing other listeners
    private PanMouseInputListener panListener;
    
    // Responsive layout components
    private JPanel mainPanel;
    private JPanel centerContainer;
    private boolean isMobileLayout = false;
    private static final int MOBILE_BREAKPOINT = 768; // Screen width threshold for mobile layout
    
    // Routing components
    private GeoPosition startPosition = null;
    private GeoPosition endPosition = null;
    private List<GeoPosition> routePath = new ArrayList<>();
    private boolean routeVisible = false;
    private List<TrafficLevel> routeTraffic = new ArrayList<>(); // Kondisi lalu lintas tiap ruas routePath
    private JComboBox<TravelMode> modeCombo;
    private JButton cariRuteButton;
    private JProgressBar routeProgress;
    private final Map<String, BufferedImage> iconCache = new HashMap<>(); // Supaya ikon tidak dibaca dari disk tiap repaint
    
    private static final java.util.logging.Logger logger = java.util.logging.Logger.getLogger(MapFrame.class.getName());
    
    // Database DAO
    private BuildingDAO buildingDAO;
    private MarkerDAO markerDAO;
    private RoadDAO roadDAO;
    private RoadClosureDAO roadClosureDAO;
    private List<Building> buildings;
    private List<Marker> markers;
    private volatile List<Road> roads;
    private volatile List<RoadClosure> activeClosures;
    private volatile Map<Integer, RoadClosure> closureMap;
    private JPanel legendPanel; // Panel legenda yang akan di-refresh
    
    private static final Color PRIMARY_GREEN = UiTheme.GREEN;
    private static final Color ROAD_CLOSED = new Color(0xD32F2F);
    private static final Color ROAD_TEMPORARY = new Color(0xFB8C00);
    private static final Color ROAD_ONE_WAY = new Color(0x3949AB);
    private static final Color ROAD_TWO_WAY = new Color(0x2E7D32);
    private static final Color ROUTE_COLOR = UiTheme.INFO;
    private static final Color TRAFFIC_SLOW = new Color(0xF9A825);
    private static final Color TRAFFIC_JAM = new Color(0xC62828);
    private static final Font MAIN_FONT = UiTheme.font(Font.PLAIN, 14);
    private static final Font LEGEND_FONT = UiTheme.font(Font.BOLD, 16);
    
    /**
     * Creates new form MapFrame
     * Inisialisasi dengan DAO untuk load building data
     */
    public MapFrame(String nim) {
        this.studentNim = nim;
        this.waypoints = java.util.Collections.synchronizedSet(new HashSet<>());
        this.buildingDAO = new BuildingDAO();
        this.markerDAO = new MarkerDAO();
        this.roadDAO = new RoadDAO();
        this.roadClosureDAO = new RoadClosureDAO();
        this.buildings = new ArrayList<>();
        this.markers = new ArrayList<>();
        this.roads = new ArrayList<>();
        this.activeClosures = new ArrayList<>();
        this.closureMap = new HashMap<>();
        
        // Initialize user position at USU center
        this.userPosition = USU_CENTER;
        
        // Register this MapFrame for auto-refresh when admin adds markers
        com.mycompany.peta_usu.utils.MapRefreshUtil.registerMapFrame(this);
        
        // Komponen Swing harus dibuat di EDT, hanya data yang dimuat di background
        initComponents();
        setupMapUI();
        showLoadingDialog();
        
        // ========== POLYMORPHISM: Anonymous SwingWorker + Override ==========
        SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
            @Override  // ← POLYMORPHISM: Override doInBackground untuk async loading
            protected Void doInBackground() throws Exception {
                loadBuildingsFromDatabase();
                loadMarkersFromDatabase();
                loadRoadsFromDatabase();
                return null;
            }
            
            @Override  // ← POLYMORPHISM: Override done untuk UI update di EDT
            protected void done() {
                hideLoadingDialog();
                updateWaypoints(); // Render icons after loading complete
                updateLocationComboBoxes(); // Populate combo boxes with loaded data
                refreshLegend(); // Refresh legend setelah markers dimuat
            }
        };
        worker.execute();
    }
    
    /**
     * Load buildings dari database
     */
    private void loadBuildingsFromDatabase() {
        try {
            buildings = buildingDAO.getAllBuildings();
            logger.info("Loaded " + buildings.size() + " buildings from database");
            
            // Add buildings sebagai waypoints
            for (Building building : buildings) {
                CustomWaypoint wp = new CustomWaypoint(
                    building.getBuildingName(),
                    new GeoPosition(building.getLatitude(), building.getLongitude()),
                    building.getBuildingType().getValue(),
                    null, // no custom icon for buildings
                    building.getDescription() != null ? building.getDescription() : ""
                );
                waypoints.add(wp);
            }
            
        } catch (Exception e) {
            logger.warning("Failed to load buildings: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    /**
     * Load markers with custom icons from database (uploaded by admin)
     */
    private void loadMarkersFromDatabase() {
        try {
            markers = markerDAO.getAllMarkers();
            logger.info("Loaded " + markers.size() + " markers from database");
            
            // Add markers dengan custom icons
            for (Marker marker : markers) {
                CustomWaypoint wp = new CustomWaypoint(
                    marker.getMarkerName(),
                    new GeoPosition(marker.getLatitude(), marker.getLongitude()),
                    marker.getMarkerType(),
                    marker.getIconPath(), // custom icon path
                    marker.getDescription() != null ? marker.getDescription() : ""
                );
                waypoints.add(wp);
            }
            
        } catch (Exception e) {
            logger.warning("Failed to load markers: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    /**
     * Load roads and closures from database untuk ditampilkan di map
     */
    private void loadRoadsFromDatabase() {
        try {
            List<Road> newRoads = roadDAO.getAllRoads();
            List<RoadClosure> newClosures = new ArrayList<>();
            Map<Integer, RoadClosure> newClosureMap = new HashMap<>();
            for (RoadClosure closure : roadClosureDAO.getActiveClosures()) {
                if (closure.isCurrentlyActive()) {
                    newClosures.add(closure);
                    // Jika ada beberapa aturan, penutupan lebih penting daripada satu arah
                    newClosureMap.merge(closure.getRoadId(), closure, (a, b) ->
                        a.getClosureType() == RoadClosure.ClosureType.ONE_WAY ? b : a);
                }
            }
            
            // Ganti sekaligus, karena peta bisa sedang digambar saat data dimuat
            roads = newRoads;
            activeClosures = newClosures;
            closureMap = newClosureMap;
            logger.info("Loaded " + roads.size() + " roads, " + activeClosures.size() + " active closures");
            
        } catch (Exception e) {
            logger.warning("Failed to load roads: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
     private void showLoadingDialog() {
        loadingDialog = new JDialog(this, "Memuat Peta", true);
        loadingDialog.setUndecorated(true);
        
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(PRIMARY_GREEN, 3),
            BorderFactory.createEmptyBorder(20, 30, 20, 30)
        ));
        panel.setBackground(Color.WHITE);
        
        JLabel iconLabel = new JLabel("");
        iconLabel.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 48));
        iconLabel.setHorizontalAlignment(SwingConstants.CENTER);
        
        JLabel textLabel = new JLabel("Memuat Peta USU...");
        textLabel.setFont(UiTheme.font(Font.BOLD, 16));
        textLabel.setForeground(PRIMARY_GREEN);
        textLabel.setHorizontalAlignment(SwingConstants.CENTER);
        
        JProgressBar progressBar = new JProgressBar();
        progressBar.setIndeterminate(true);
        progressBar.setPreferredSize(new Dimension(250, 10));
        progressBar.setForeground(PRIMARY_GREEN);
        
        panel.add(iconLabel, BorderLayout.NORTH);
        panel.add(textLabel, BorderLayout.CENTER);
        panel.add(progressBar, BorderLayout.SOUTH);
        
        loadingDialog.add(panel);
        loadingDialog.pack();
        loadingDialog.setLocationRelativeTo(null);
        
        SwingUtilities.invokeLater(() -> {
            if (loadingDialog != null) {
                loadingDialog.setVisible(true);
            }
        });
    }
    
    private void hideLoadingDialog() {
        if (loadingDialog != null) {
            JDialog dialog = loadingDialog;
            loadingDialog = null; // Batalkan jika belum sempat tampil
            dialog.dispose();
        }
    }
    
    private void setupMapUI() {
        setTitle("Peta Kampus USU");
        setSize(1200, 800);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        
        // Make responsive
        addComponentListener(new java.awt.event.ComponentAdapter() {
            public void componentResized(java.awt.event.ComponentEvent evt) {
                // Auto-adjust layout saat window di-resize
                revalidate();
                repaint();
            }
        });

        mainPanel = new JPanel(new BorderLayout());
        mainPanel.setBackground(Color.WHITE);

        JPanel headerPanel = createHeaderPanel();
        mainPanel.add(headerPanel, BorderLayout.NORTH);

        // Left info sidebar
        infoPanel = createInfoPanel();
        mainPanel.add(infoPanel, BorderLayout.WEST);

        centerContainer = new JPanel(new BorderLayout());
        centerContainer.setBackground(Color.WHITE);
        
        JPanel routePanel = createRouteSelectionPanel();
        centerContainer.add(routePanel, BorderLayout.NORTH);
        
        JPanel mapPanel = createMapPanel();
        centerContainer.add(mapPanel, BorderLayout.CENTER);
        
        mainPanel.add(centerContainer, BorderLayout.CENTER);
        
        // Add control panel with report button on the right
        JPanel controlPanel = createControlPanel();
        JScrollPane controlScrollPane = new JScrollPane(controlPanel);
        controlScrollPane.setBorder(null);
        controlScrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        controlScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        mainPanel.add(controlScrollPane, BorderLayout.EAST);

        setContentPane(mainPanel);
        
        // Add ComponentListener for responsive layout
        // ========== POLYMORPHISM: Anonymous ComponentAdapter ==========
        addComponentListener(new ComponentAdapter() {
            @Override  // ← POLYMORPHISM: Override componentResized untuk responsive
            public void componentResized(ComponentEvent e) {
                updateLayoutForScreenSize();
            }
        });
        
        // Maximize window for better responsiveness
        setExtendedState(JFrame.MAXIMIZED_BOTH);
        
        // Initial layout check
        SwingUtilities.invokeLater(() -> updateLayoutForScreenSize());
    }
    
    private JPanel createHeaderPanel() {
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBackground(UiTheme.GREEN_DARK);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));

        JLabel titleLabel = new JLabel("Peta Kampus USU");
        titleLabel.setFont(UiTheme.font(Font.BOLD, 20));
        titleLabel.setForeground(Color.WHITE);
        JLabel subtitleLabel = new JLabel("Universitas Sumatera Utara, Medan");
        subtitleLabel.setFont(UiTheme.font(Font.PLAIN, 12));
        subtitleLabel.setForeground(new Color(0xBFE3CE));

        JPanel textPanel = new JPanel(new GridLayout(2, 1));
        textPanel.setOpaque(false);
        textPanel.add(titleLabel);
        textPanel.add(subtitleLabel);

        JButton logoutButton = UiTheme.secondaryButton("Keluar");
        logoutButton.addActionListener(e -> logout());
        JPanel buttonPanel = new JPanel(new GridBagLayout());
        buttonPanel.setOpaque(false);
        buttonPanel.add(logoutButton);

        headerPanel.add(textPanel, BorderLayout.CENTER);
        headerPanel.add(buttonPanel, BorderLayout.EAST);
        return headerPanel;
    }
    
    private JComboBox<String> createSearchableComboBox(List<String> allItems) {
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        for (String s : allItems) model.addElement(s);

        JComboBox<String> combo = new JComboBox<>(model);
        combo.setEditable(true);
        combo.setMaximumRowCount(10);
        combo.setFont(MAIN_FONT);
        combo.setBackground(Color.WHITE);

        JTextField editor = (JTextField) combo.getEditor().getEditorComponent();
        List<String> master = new ArrayList<>(allItems);
        combo.putClientProperty("allItems", master); // Diperbarui oleh updateLocationComboBoxes()
        AtomicBoolean updating = new AtomicBoolean(false);
        combo.putClientProperty("updating", updating);

        editor.getDocument().addDocumentListener(new DocumentListener() {
            private void doFilter() {
                if (updating.get()) return;

                SwingUtilities.invokeLater(() -> {
                    updating.set(true);
                    try {
                        String text = editor.getText(); 
                        int caretPos = editor.getCaretPosition();

                        model.removeAllElements();
                        String searchText = text.toLowerCase(); 

                        for (String s : master) {
                            if (searchText.isEmpty() || s.toLowerCase().contains(searchText)) {
                                model.addElement(s);
                            }
                        }

                        combo.setSelectedItem(null);
                        editor.setText(text);
                        editor.setCaretPosition(Math.min(caretPos, text.length()));

                        if (model.getSize() > 0 && !text.isEmpty()) {
                            combo.showPopup();
                        } else {
                            combo.hidePopup();
                        }
                    } finally {
                        updating.set(false);
                    }
                });
            }

            // ========== POLYMORPHISM: DocumentListener overrides untuk search ==========
            @Override  // ← POLYMORPHISM: Override insertUpdate untuk text change
            public void insertUpdate(DocumentEvent e) { doFilter(); }
            @Override  // ← POLYMORPHISM: Override removeUpdate untuk text delete
            public void removeUpdate(DocumentEvent e) { doFilter(); }
            @Override  // ← POLYMORPHISM: Override changedUpdate (tidak dipakai)
            public void changedUpdate(DocumentEvent e) {}
        });

        combo.addActionListener(e -> {
            if (updating.get()) return;

            Object sel = combo.getSelectedItem();
            if (sel != null) {
                String selectedText = sel.toString();
                String currentText = editor.getText();

                if (!selectedText.equals(currentText)) {
                    updating.set(true);
                    try {
                        editor.setText(selectedText);
                        editor.setCaretPosition(selectedText.length());
                        combo.hidePopup();
                    } finally {
                        updating.set(false);
                    }
                }
            }
        });

        // ========== POLYMORPHISM: FocusAdapter override ==========
        editor.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override  // ← POLYMORPHISM: Override focusGained untuk show popup
            public void focusGained(java.awt.event.FocusEvent e) {
                SwingUtilities.invokeLater(() -> {
                    if (!updating.get() && combo.isShowing()) {
                        editor.selectAll(); 
                        combo.showPopup();
                    }
                });
            }
        });

        // ========== POLYMORPHISM: KeyAdapter override ==========
        editor.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override  // ← POLYMORPHISM: Override keyPressed untuk Enter/Esc
            public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ENTER) {
                    if (combo.isPopupVisible() && model.getSize() > 0) {
                        updating.set(true);
                        try {
                            combo.setSelectedIndex(0);
                            Object sel = combo.getSelectedItem();
                            if (sel != null) {
                                editor.setText(sel.toString());
                            }
                            combo.hidePopup();
                        } finally {
                            updating.set(false);
                        }
                    }
                } else if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ESCAPE) {
                    combo.hidePopup();
                }
            }
        });

        return combo;
    }
     
    private JPanel createRouteSelectionPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER),
            BorderFactory.createEmptyBorder(12, 16, 12, 16)
        ));

        // Isi daftar lokasi dilakukan updateLocationComboBoxes() setelah data dimuat
        List<String> lokasiUSU = List.of(USER_MARKER_NAME);
        titikAwalCombo = createSearchableComboBox(lokasiUSU);
        titikTujuanCombo = createSearchableComboBox(lokasiUSU);
        for (JComboBox<String> combo : List.of(titikAwalCombo, titikTujuanCombo)) {
            combo.setPreferredSize(new Dimension(220, 36));
            combo.setMinimumSize(new Dimension(120, 36));
            combo.setSelectedItem(null);
        }
        modeCombo = new JComboBox<>(TravelMode.values());
        modeCombo.setFont(MAIN_FONT);
        modeCombo.setPreferredSize(new Dimension(130, 36));
        modeCombo.setToolTipText("Data macet hanya berlaku untuk kendaraan");

        cariRuteButton = UiTheme.primaryButton("Cari Rute");
        cariRuteButton.setPreferredSize(new Dimension(120, 36));
        cariRuteButton.addActionListener(e -> {
            String awal = (String) titikAwalCombo.getSelectedItem();
            String tujuan = (String) titikTujuanCombo.getSelectedItem();
            if (awal == null || tujuan == null || awal.isBlank() || tujuan.isBlank() || awal.equals(tujuan)) {
                JOptionPane.showMessageDialog(this,
                    "Pilih titik awal dan titik tujuan yang berbeda!",
                    "Peringatan",
                    JOptionPane.WARNING_MESSAGE);
            } else {
                calculateAndShowRoute(awal, tujuan);
            }
        });

        routeProgress = new JProgressBar();
        routeProgress.setIndeterminate(true);
        routeProgress.setPreferredSize(new Dimension(0, 3));
        routeProgress.setVisible(false);

        addRouteField(panel, 0, 1, "Titik Awal", titikAwalCombo);
        addRouteField(panel, 1, 1, "Titik Tujuan", titikTujuanCombo);
        addRouteField(panel, 2, 0, "Moda", modeCombo);
        addRouteField(panel, 3, 0, " ", cariRuteButton);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridy = 2;
        gbc.gridwidth = 4;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(8, 0, 0, 0);
        panel.add(routeProgress, gbc);
        return panel;
    }

    /** Satu kolom di panel rute: label kecil di atas komponennya. */
    private void addRouteField(JPanel panel, int column, double weight, String label, JComponent field) {
        JLabel caption = new JLabel(label);
        caption.setFont(UiTheme.font(Font.BOLD, 12));
        caption.setForeground(UiTheme.MUTED);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = column;
        gbc.weightx = weight;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(0, column == 0 ? 0 : 12, 4, 0);
        panel.add(caption, gbc);
        gbc.gridy = 1;
        gbc.insets = new Insets(0, column == 0 ? 0 : 12, 0, 0);
        panel.add(field, gbc);
    }
     
    private JPanel createMapPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder());
        panel.setBackground(Color.WHITE);

        mapViewer = new JXMapViewer();

        // ========== POLYMORPHISM: Anonymous TileFactoryInfo ==========
        TileFactoryInfo info = new TileFactoryInfo(0, TOTAL_ZOOM, TOTAL_ZOOM, 256, true, true,
                "http://mt0.google.com/vt/lyrs=m", "x", "y", "z") {
            @Override  // ← POLYMORPHISM: Override getTileUrl untuk Google Maps
            public String getTileUrl(int x, int y, int zoom) {
                zoom = this.getTotalMapZoom() - zoom;
                return String.format("https://mt0.google.com/vt/lyrs=m&x=%d&y=%d&z=%d", x, y, zoom);
            }
        };

        DefaultTileFactory tileFactory = new DefaultTileFactory(info);
        tileFactory.setThreadPoolSize(8);
        mapViewer.setTileFactory(tileFactory);

        mapViewer.setZoom(DEFAULT_ZOOM);
        mapViewer.setAddressLocation(USU_CENTER);
        
        // === RESTRICT ZOOM LEVEL: Agar peta tetap fokus di area USU ===
        mapViewer.addPropertyChangeListener("zoom", evt -> {
            int currentZoom = mapViewer.getZoom();
            if (currentZoom < MIN_ZOOM) {
                mapViewer.setZoom(MIN_ZOOM);  // Prevent zoom in terlalu dekat
            } else if (currentZoom > MAX_ZOOM) {
                mapViewer.setZoom(MAX_ZOOM);  // Prevent zoom out terlalu jauh
            }
        });
        
        // === RESTRICT PANNING: Agar peta tidak keluar dari bounding box USU ===
        mapViewer.addPropertyChangeListener("center", evt -> {
            GeoPosition center = mapViewer.getCenterPosition();
            double lat = center.getLatitude();
            double lng = center.getLongitude();
            
            // Clamp koordinat agar tetap di sekitar kampus USU
            double clampedLat = Math.max(CAMPUS.getSouth(), Math.min(CAMPUS.getNorth(), lat));
            double clampedLng = Math.max(CAMPUS.getWest(), Math.min(CAMPUS.getEast(), lng));
            boolean needsAdjustment = clampedLat != lat || clampedLng != lng;
            
            if (needsAdjustment) {
                mapViewer.setCenterPosition(new GeoPosition(clampedLat, clampedLng));
            }
        });

        // === POTONGAN PETA: area di luar garis batas kampus ditutup ===
        overlayPainter = new org.jxmapviewer.painter.Painter<JXMapViewer>() {
            @Override
            public void paint(Graphics2D graphics, JXMapViewer map, int w, int h) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Path2D campus = toScreenPath(map, CAMPUS.getBoundary());
                campus.closePath();
                
                Area outside = new Area(new Rectangle(0, 0, w, h));
                outside.subtract(new Area(campus));
                g.setColor(new Color(236, 241, 238, 215));
                g.fill(outside);
                
                g.setColor(UiTheme.GREEN_DARK);
                g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(campus);
                g.dispose();
            }
        };
        
        // Set overlay painter pertama kali (akan digabungkan dengan waypoint painter nanti)
        mapViewer.setOverlayPainter(overlayPainter);

        // Custom pan listener that respects isDraggingUserMarker flag
        // ========== POLYMORPHISM: Override PanMouseInputListener methods ==========
        panListener = new PanMouseInputListener(mapViewer) {
            @Override  // ← POLYMORPHISM: Override mousePressed dengan kondisi
            public void mousePressed(MouseEvent e) {
                if (!isDraggingUserMarker) {
                    super.mousePressed(e);
                }
            }
            
            @Override  // ← POLYMORPHISM: Override mouseReleased dengan kondisi
            public void mouseReleased(MouseEvent e) {
                if (!isDraggingUserMarker) {
                    super.mouseReleased(e);
                }
            }
            
            @Override  // ← POLYMORPHISM: Override mouseDragged dengan kondisi
            public void mouseDragged(MouseEvent e) {
                if (!isDraggingUserMarker) {
                    super.mouseDragged(e);
                }
            }
        };
        mapViewer.addMouseListener(panListener);
        mapViewer.addMouseMotionListener(panListener);
        
        // Batas zoom dijaga oleh listener "zoom" di atas
        mapViewer.addMouseWheelListener(e -> zoomMap(e.getWheelRotation() > 0 ? 1 : -1));

        panel.add(mapViewer, BorderLayout.CENTER);
        logger.info("Map panel created with Google Maps");
        return panel;
    }
    
    private void zoomMap(int step) {
        int zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, mapViewer.getZoom() + step));
        if (zoom != mapViewer.getZoom()) {
            GeoPosition center = mapViewer.getCenterPosition();
            mapViewer.setZoom(zoom);
            mapViewer.setCenterPosition(center);
        }
    }
    
    /** Ubah titik-titik geografis menjadi garis di koordinat layar. */
    private static Path2D toScreenPath(JXMapViewer map, List<GeoPosition> points) {
        Rectangle viewport = map.getViewportBounds();
        Path2D path = new Path2D.Double();
        for (int i = 0; i < points.size(); i++) {
            Point2D pixel = map.getTileFactory().geoToPixel(points.get(i), map.getZoom());
            double x = pixel.getX() - viewport.getX();
            double y = pixel.getY() - viewport.getY();
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        return path;
    }
     
    private JPanel createControlPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 1, 0, 0, UiTheme.BORDER),
            BorderFactory.createEmptyBorder(18, 16, 18, 16)
        ));

        panel.add(createSectionTitle("Kondisi Jalan"));
        panel.add(createLineLegend("Jalan ditutup", ROAD_CLOSED, false));
        panel.add(createLineLegend("Ditutup sementara", ROAD_TEMPORARY, false));
        panel.add(createLineLegend("Satu arah", ROAD_ONE_WAY, true));
        panel.add(Box.createRigidArea(new Dimension(0, 16)));

        panel.add(createSectionTitle("Rute"));
        panel.add(createLineLegend("Rute / lancar", ROUTE_COLOR, false));
        panel.add(createLineLegend("Padat", TRAFFIC_SLOW, false));
        panel.add(createLineLegend("Macet", TRAFFIC_JAM, false));
        panel.add(Box.createRigidArea(new Dimension(0, 16)));

        panel.add(createSectionTitle("Lokasi"));
        legendPanel = new JPanel(); // Gunakan field class, bukan variabel lokal
        legendPanel.setLayout(new BoxLayout(legendPanel, BoxLayout.Y_AXIS));
        legendPanel.setBackground(Color.WHITE);
        legendPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        // Legenda akan di-load oleh refreshLegend() setelah markers dimuat
        addLegendItem(legendPanel, "Memuat...", PRIMARY_GREEN, null);
        panel.add(legendPanel);
        panel.add(Box.createRigidArea(new Dimension(0, 16)));
        
        JButton btnReport = UiTheme.button("Lapor Kondisi Jalan", UiTheme.WARNING, Color.WHITE);
        btnReport.addActionListener(e -> showReportDialog());
        JButton btnRefresh = UiTheme.secondaryButton("Reset Rute");
        btnRefresh.setToolTipText("Reset titik awal dan tujuan, hapus rute dari peta");
        btnRefresh.addActionListener(e -> resetRoute());
        for (JButton button : List.of(btnReport, btnRefresh)) {
            button.setAlignmentX(Component.LEFT_ALIGNMENT);
            button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
            button.setPreferredSize(new Dimension(210, 38));
            panel.add(button);
            panel.add(Box.createRigidArea(new Dimension(0, 8)));
        }
        
        return panel;
    }
    
    /** Hapus rute dan muat ulang data peta, tanpa membuka jendela baru. */
    private void resetRoute() {
        routeVisible = false;
        routePath = new ArrayList<>();
        routeTraffic = new ArrayList<>();
        startPosition = null;
        endPosition = null;
        userPosition = USU_CENTER;
        for (JComboBox<String> combo : List.of(titikAwalCombo, titikTujuanCombo)) {
            AtomicBoolean updating = (AtomicBoolean) combo.getClientProperty("updating");
            updating.set(true);
            combo.setSelectedItem(null);
            updating.set(false);
        }
        setInfoText(INFO_HINT);
        mapViewer.setZoom(DEFAULT_ZOOM);
        mapViewer.setAddressLocation(USU_CENTER);
        refreshLegendFromDatabase();
    }
    
    private JLabel createSectionTitle(String text) {
        JLabel title = new JLabel(text);
        title.setFont(LEGEND_FONT);
        title.setForeground(UiTheme.TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        title.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
        return title;
    }
    
    /** Baris legenda dengan contoh garis seperti yang tampil di peta. */
    private JLabel createLineLegend(String text, Color color, boolean dashed) {
        JLabel label = new JLabel(text, new Icon() {
            @Override  // ← POLYMORPHISM: Override paintIcon untuk contoh garis
            public void paintIcon(Component c, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.setStroke(roadStroke(5, dashed));
                g.drawLine(x + 3, y + 8, x + 25, y + 8);
                g.dispose();
            }
            @Override
            public int getIconWidth() { return 28; }
            @Override
            public int getIconHeight() { return 16; }
        }, SwingConstants.LEFT);
        label.setIconTextGap(10);
        label.setFont(MAIN_FONT);
        label.setForeground(UiTheme.TEXT);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        label.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
        return label;
    }
    
    private static BasicStroke roadStroke(float width, boolean dashed) {
        return dashed
            ? new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 0, new float[]{9, 5}, 0)
            : new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }
    
    /**
     * Create left info panel untuk menampilkan info gedung saat diklik
     */
    private JPanel createInfoPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setPreferredSize(new Dimension(270, 0));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 0, 1, UiTheme.BORDER),
            BorderFactory.createEmptyBorder(18, 16, 18, 16)
        ));
        
        panel.add(createSectionTitle("Informasi"), BorderLayout.NORTH);
        
        infoPane = new JEditorPane();
        infoPane.setContentType("text/html");
        infoPane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        infoPane.setFont(MAIN_FONT);
        infoPane.setForeground(UiTheme.TEXT);
        infoPane.setBackground(Color.WHITE);
        infoPane.setEditable(false);
        infoPane.setBorder(null);
        setInfoText(INFO_HINT);
        
        JScrollPane scroll = new JScrollPane(infoPane);
        scroll.setBorder(null);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }
    
    private void setInfoText(String bodyHtml) {
        infoPane.setText("<html><body>" + bodyHtml + "</body></html>");
        infoPane.setCaretPosition(0);
    }
    
    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
    
    private void showWaypointInfo(CustomWaypoint waypoint) {
        GeoPosition pos = waypoint.getPosition();
        StringBuilder info = new StringBuilder();
        info.append("<b>").append(escapeHtml(waypoint.getName())).append("</b><br>");
        info.append(escapeHtml(String.valueOf(waypoint.getType()))).append("<br><br>");
        if (waypoint.getDescription() != null && !waypoint.getDescription().isEmpty()) {
            info.append(escapeHtml(waypoint.getDescription())).append("<br><br>");
        }
        info.append(String.format(java.util.Locale.US, "Koordinat: %.6f, %.6f<br><br>",
            pos.getLatitude(), pos.getLongitude()));
        info.append("Pilih sebagai titik tujuan untuk melihat rute.");
        setInfoText(info.toString());
        selectedWaypoint = waypoint;
    }
    
    /**
     * Tambah baris legenda lokasi
     * @param iconPath Path ke file icon gambar, atau null untuk titik berwarna
     */
    private void addLegendItem(JPanel panel, String text, Color color, String iconPath) {
        JLabel item = new JLabel(text);
        item.setFont(MAIN_FONT);
        item.setForeground(UiTheme.TEXT);
        item.setIconTextGap(10);
        item.setAlignmentX(Component.LEFT_ALIGNMENT);
        item.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
        
        BufferedImage image = loadIcon(iconPath);
        if (image != null) {
            item.setIcon(new ImageIcon(image.getScaledInstance(24, 24, Image.SCALE_SMOOTH)));
        } else {
            item.setText("●  " + text);
            item.setForeground(color);
        }
        panel.add(item);
    }
    
    /** Baca ikon sekali saja; null jika file tidak ada atau bukan gambar. */
    private BufferedImage loadIcon(String iconPath) {
        if (iconPath == null || iconPath.isEmpty()) return null;
        
        return iconCache.computeIfAbsent(iconPath, path -> {
            try {
                File file = new File(path);
                return file.exists() ? ImageIO.read(file) : null;
            } catch (java.io.IOException e) {
                logger.warning("Gagal memuat ikon " + path + ": " + e.getMessage());
                return null;
            }
        });
    }
    
    /**
     * Refresh legenda panel dengan data marker dari database
     */
    private void refreshLegend() {
        if (legendPanel == null) return;
        
        SwingUtilities.invokeLater(() -> {
            legendPanel.removeAll();
            
            try {
                // Map untuk group by icon path (bukan marker type)
                java.util.Map<String, Marker> uniqueMarkers = new java.util.LinkedHashMap<>();
                
                // Group markers by icon path untuk avoid duplicates
                for (Marker marker : markers) {
                    String iconPath = marker.getIconPath();
                    if (iconPath != null && !iconPath.isEmpty() && !uniqueMarkers.containsKey(iconPath)) {
                        uniqueMarkers.put(iconPath, marker);
                    }
                }
                
                // Tampilkan GAMBAR ICON + nama untuk setiap unique icon
                for (Marker marker : uniqueMarkers.values()) {
                    String displayName = marker.getMarkerName();
                    if (displayName == null || displayName.isEmpty()) {
                        displayName = formatMarkerTypeName(marker.getMarkerType());
                    }
                    addLegendItem(legendPanel, displayName, PRIMARY_GREEN, marker.getIconPath());
                }
                
                // Jika tidak ada marker dari database, gunakan default
                if (uniqueMarkers.isEmpty()) {
                    addLegendItem(legendPanel, "Lokasi", PRIMARY_GREEN, null);
                }
            } catch (Exception e) {
                logger.warning("Gagal refresh legenda: " + e.getMessage());
                addLegendItem(legendPanel, "Lokasi", PRIMARY_GREEN, null);
            }
            
            legendPanel.revalidate();
            legendPanel.repaint();
        });
    }
    
    /**
     * Format marker type name untuk tampilan yang rapi
     */
    private String formatMarkerTypeName(String markerType) {
        if (markerType == null || markerType.isEmpty()) {
            return "Lokasi";
        }
        
        // Remove underscore dan ambil kata pertama yang meaningful
        String[] parts = markerType.split("[_-]");
        if (parts.length > 0) {
            String firstPart = parts[0];
            // Capitalize first letter
            if (firstPart.length() > 0) {
                return firstPart.substring(0, 1).toUpperCase() + 
                       firstPart.substring(1).toLowerCase();
            }
        }
        
        return markerType;
    }
    
    /** Posisi lokasi berdasarkan nama, atau null jika tidak ada di peta. */
    private GeoPosition findLocation(String name) {
        if (name.equals(USER_MARKER_NAME)) {
            return userPosition;
        }
        synchronized (waypoints) {
            for (CustomWaypoint wp : waypoints) {
                if (wp.getName().equalsIgnoreCase(name)) {
                    return wp.getPosition();
                }
            }
        }
        return null;
    }
    
    /**
     * Cari rute lalu tampilkan di peta. Pencarian berjalan di background supaya
     * jendela tidak membeku saat menunggu Google Maps.
     */
    private void calculateAndShowRoute(String startName, String endName) {
        GeoPosition from = findLocation(startName);
        GeoPosition to = findLocation(endName);
        if (from == null || to == null) {
            JOptionPane.showMessageDialog(this,
                "Lokasi tidak ditemukan di map!",
                "Error",
                JOptionPane.ERROR_MESSAGE);
            return;
        }
        TravelMode mode = (TravelMode) modeCombo.getSelectedItem();
        setSearchingRoute(true);
        
        new SwingWorker<DirectionsService.DirectionsResult, Void>() {
            private boolean closuresKnown;
            
            @Override  // ← POLYMORPHISM: Override doInBackground untuk pencarian rute
            protected DirectionsService.DirectionsResult doInBackground() {
                // Selalu pakai data penutupan TERBARU, admin bisa saja baru mengubahnya
                closuresKnown = DatabaseConnection.getInstance().testConnection();
                if (closuresKnown) {
                    loadRoadsFromDatabase();
                }
                return new DirectionsService().getDirections(
                    from, to, mode, RoadRestriction.from(roads, activeClosures));
            }
            
            @Override  // ← POLYMORPHISM: Override done untuk menampilkan hasil di EDT
            protected void done() {
                setSearchingRoute(false);
                try {
                    showRoute(startName, endName, from, to, get(), closuresKnown);
                } catch (Exception e) {
                    logger.log(Level.SEVERE, "Pencarian rute gagal", e);
                    JOptionPane.showMessageDialog(MapFrame.this,
                        "Pencarian rute gagal. Silakan coba lagi.",
                        "Error",
                        JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }
    
    private void setSearchingRoute(boolean searching) {
        cariRuteButton.setEnabled(!searching);
        cariRuteButton.setText(searching ? "Mencari..." : "Cari Rute");
        routeProgress.setVisible(searching);
    }
    
    private void showRoute(String startName, String endName, GeoPosition from, GeoPosition to,
            DirectionsService.DirectionsResult route, boolean closuresKnown) {
        if (route.polyline.isEmpty()) {
            String reason = route.avoidedRoads.isEmpty()
                ? "Tidak ada jalan yang bisa dilewati."
                : "Semua jalan menuju tujuan terhalang: " + String.join(", ", route.avoidedRoads);
            JOptionPane.showMessageDialog(this,
                "Tidak dapat menemukan rute!\n" + reason,
                "Error",
                JOptionPane.ERROR_MESSAGE);
            return;
        }
        
        startPosition = from;
        endPosition = to;
        routePath = route.polyline;
        routeTraffic = route.traffic;
        routeVisible = true;
        fitRouteOnMap();
        mapViewer.repaint();
        
        String info = buildRouteInfo(startName, endName, route, closuresKnown);
        setInfoText(info);
        boolean warning = !closuresKnown || route.unreachedMeters > 0;
        JOptionPane.showMessageDialog(this,
            "<html><body style='width: 330px;'>" + info + "</body></html>",
            "Info Rute",
            warning ? JOptionPane.WARNING_MESSAGE : JOptionPane.INFORMATION_MESSAGE);
    }
    
    /** Atur posisi dan zoom supaya seluruh rute terlihat. */
    private void fitRouteOnMap() {
        double north = -90, south = 90, east = -180, west = 180;
        for (GeoPosition p : routePath) {
            north = Math.max(north, p.getLatitude());
            south = Math.min(south, p.getLatitude());
            east = Math.max(east, p.getLongitude());
            west = Math.min(west, p.getLongitude());
        }
        GeoPosition topLeft = new GeoPosition(north, west);
        GeoPosition bottomRight = new GeoPosition(south, east);
        int zoom = MIN_ZOOM;
        while (zoom < MAX_ZOOM) {
            Point2D a = mapViewer.getTileFactory().geoToPixel(topLeft, zoom);
            Point2D b = mapViewer.getTileFactory().geoToPixel(bottomRight, zoom);
            if (b.getX() - a.getX() < mapViewer.getWidth() * 0.85
                    && b.getY() - a.getY() < mapViewer.getHeight() * 0.85) {
                break;
            }
            zoom++;
        }
        mapViewer.setZoom(zoom);
        mapViewer.setAddressLocation(new GeoPosition((north + south) / 2, (east + west) / 2));
    }
    
    private String buildRouteInfo(String startName, String endName,
            DirectionsService.DirectionsResult route, boolean closuresKnown) {
        StringBuilder html = new StringBuilder();
        html.append("<b>").append(escapeHtml(startName)).append("</b> ke <b>")
            .append(escapeHtml(endName)).append("</b><br><br>");
        html.append("<b>Estimasi waktu:</b> ").append(route.durationMinutes).append(" menit (")
            .append(route.mode.toString().toLowerCase()).append(")<br>");
        html.append(String.format("<b>Jarak:</b> %.2f km<br>", route.distanceKm));
        
        if (route.mode == TravelMode.DRIVING) {
            html.append("<b>Lalu lintas:</b> ").append(describeTraffic(route)).append("<br>");
        }
        if (!route.roadNames.isEmpty()) {
            int shown = Math.min(route.roadNames.size(), 5);
            html.append("<b>Melewati:</b> ")
                .append(escapeHtml(String.join(" → ", route.roadNames.subList(0, shown))));
            if (route.roadNames.size() > shown) {
                html.append(" → ... (").append(route.roadNames.size() - shown).append(" jalan lainnya)");
            }
            html.append("<br>");
        }
        html.append("<br>");
        
        if (route.unreachedMeters > 0) {
            html.append("<font color='#C62828'><b>Tujuan tidak bisa dicapai penuh.</b> Rute berhenti sekitar ")
                .append(route.unreachedMeters).append(" m dari tujuan.</font><br>");
        }
        if (!route.avoidedRoads.isEmpty()) {
            html.append("<font color='#B45309'><b>Rute dialihkan</b> untuk menghindari: ")
                .append(escapeHtml(String.join(", ", route.avoidedRoads))).append("</font><br>");
        }
        if (!closuresKnown) {
            html.append("<font color='#C62828'><b>Database tidak terhubung</b>, "
                + "jalan yang ditutup mungkin belum diperhitungkan.</font><br>");
        } else if (route.avoidedRoads.isEmpty() && route.unreachedMeters == 0) {
            html.append("<font color='#1F7A4D'>Rute tidak melewati jalan yang ditutup.</font><br>");
        }
        if (!route.fromGoogle) {
            html.append("<font color='#66756C'>Dihitung dari peta jalan kampus (© OpenStreetMap).</font>");
        }
        return html.toString();
    }
    
    private String describeTraffic(DirectionsService.DirectionsResult route) {
        if (!route.trafficAvailable) {
            return "data tidak tersedia"
                + (route.googleProblem.isEmpty() ? "" : " (" + escapeHtml(route.googleProblem) + ")");
        }
        long jam = Math.round(route.metersWith(TrafficLevel.JAM));
        long slow = Math.round(route.metersWith(TrafficLevel.SLOW));
        List<String> parts = new ArrayList<>();
        if (jam > 0) parts.add("<font color='#C62828'>macet " + jam + " m</font>");
        if (slow > 0) parts.add("<font color='#B45309'>padat " + slow + " m</font>");
        if (parts.isEmpty()) return "<font color='#1F7A4D'>lancar</font>";
        return String.join(", ", parts)
            + (route.trafficDelayMinutes > 0 ? " (+" + route.trafficDelayMinutes + " menit)" : "");
    }
    
    /**
     * Draw small arrow for road direction (less intrusive)
     */
    private void drawSmallRoadArrow(Graphics2D g, int x1, int y1, int x2, int y2, Color color, int midX, int midY) {
        double angle = Math.atan2(y2 - y1, x2 - x1);
        int arrowSize = 11;
        
        int[] xPoints = new int[3];
        int[] yPoints = new int[3];
        
        // Arrow tip at midpoint
        xPoints[0] = midX;
        yPoints[0] = midY;
        
        // Left wing
        xPoints[1] = (int)(midX - arrowSize * Math.cos(angle - Math.PI / 6));
        yPoints[1] = (int)(midY - arrowSize * Math.sin(angle - Math.PI / 6));
        
        // Right wing
        xPoints[2] = (int)(midX - arrowSize * Math.cos(angle + Math.PI / 6));
        yPoints[2] = (int)(midY - arrowSize * Math.sin(angle + Math.PI / 6));
        
        // Fill with road color (no outline for cleaner look)
        g.setColor(color);
        g.fillPolygon(xPoints, yPoints, 3);
    }
    
    /**
     * Update combo boxes with loaded waypoints
     */
    private void updateLocationComboBoxes() {
        SwingUtilities.invokeLater(() -> {
            // Nama gedung urut abjad, posisi pengguna selalu paling atas
            Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            synchronized (waypoints) {
                for (CustomWaypoint wp : waypoints) {
                    names.add(wp.getName());
                }
            }
            List<String> lokasiUSU = new ArrayList<>();
            lokasiUSU.add(USER_MARKER_NAME);
            lokasiUSU.addAll(names);
            
            fillLocationCombo(titikAwalCombo, lokasiUSU);
            fillLocationCombo(titikTujuanCombo, lokasiUSU);
        });
    }
    
    /** Isi ulang combo box tanpa menghilangkan pilihan pengguna. */
    @SuppressWarnings("unchecked")
    private void fillLocationCombo(JComboBox<String> combo, List<String> items) {
        if (combo == null) return;
        
        AtomicBoolean updating = (AtomicBoolean) combo.getClientProperty("updating");
        String selected = ((JTextField) combo.getEditor().getEditorComponent()).getText();
        updating.set(true);
        try {
            List<String> master = (List<String>) combo.getClientProperty("allItems");
            master.clear();
            master.addAll(items);
            combo.removeAllItems();
            for (String item : items) {
                combo.addItem(item);
            }
            combo.setSelectedItem(items.contains(selected) ? selected : null);
        } finally {
            updating.set(false);
        }
    }

    /** Gambar jalan dari admin; warnanya sama dengan legenda. */
    private void drawRoads(Graphics2D g, JXMapViewer map) {
        for (Road road : roads) {
            RoadClosure closure = closureMap.get(road.getRoadId());
            RoadClosure.ClosureType closureType = closure == null ? null : closure.getClosureType();
            boolean oneWay = false;
            Color color;
            if (road.getRoadType() == Road.RoadType.CLOSED || closureType == RoadClosure.ClosureType.PERMANENT) {
                color = ROAD_CLOSED;
            } else if (closureType == RoadClosure.ClosureType.TEMPORARY) {
                color = ROAD_TEMPORARY;
            } else if (closureType == RoadClosure.ClosureType.ONE_WAY
                    || road.getRoadType() == Road.RoadType.ONE_WAY || road.isOneWay()) {
                color = ROAD_ONE_WAY;
                oneWay = true;
            } else if (road.getRoadType() == Road.RoadType.TWO_WAY) {
                color = ROAD_TWO_WAY;
            } else {
                color = Color.DARK_GRAY;
            }
            
            List<GeoPosition> line = roadLine(road);
            Path2D path = toScreenPath(map, line);
            g.setColor(color);
            g.setStroke(roadStroke(6, oneWay));
            g.draw(path);
            
            if (oneWay) {
                int middle = line.size() / 2;
                Point2D a = toScreen(map, line.get(middle - 1));
                Point2D b = toScreen(map, line.get(middle));
                g.setStroke(new BasicStroke(1));
                drawSmallRoadArrow(g, (int) a.getX(), (int) a.getY(), (int) b.getX(), (int) b.getY(), color,
                    (int) (a.getX() + b.getX()) / 2, (int) (a.getY() + b.getY()) / 2);
            }
        }
    }
    
    private static List<GeoPosition> roadLine(Road road) {
        if (road.getPolylinePoints() != null && !road.getPolylinePoints().isEmpty()) {
            List<GeoPosition> line = GeoUtils.decodePolyline(road.getPolylinePoints());
            if (line.size() > 1) {
                return GeoUtils.trimHooks(line);
            }
        }
        return List.of(new GeoPosition(road.getStartLat(), road.getStartLng()),
                       new GeoPosition(road.getEndLat(), road.getEndLng()));
    }
    
    private static Point2D toScreen(JXMapViewer map, GeoPosition position) {
        Point2D pixel = map.getTileFactory().geoToPixel(position, map.getZoom());
        Rectangle viewport = map.getViewportBounds();
        return new Point2D.Double(pixel.getX() - viewport.getX(), pixel.getY() - viewport.getY());
    }
    
    /** Gambar rute; ruas padat dan macet diberi warna berbeda. */
    private void drawRoute(Graphics2D g, JXMapViewer map) {
        // Garis putus-putus: jalan kaki dari titik awal/tujuan ke jalan terdekat
        g.setColor(new Color(0x5F6368));
        g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0, new float[]{2, 7}, 0));
        g.draw(toScreenPath(map, List.of(startPosition, routePath.get(0))));
        g.draw(toScreenPath(map, List.of(routePath.get(routePath.size() - 1), endPosition)));
        
        g.setColor(Color.WHITE);
        g.setStroke(roadStroke(11, false));
        g.draw(toScreenPath(map, routePath));
        g.setColor(ROUTE_COLOR);
        g.setStroke(roadStroke(7, false));
        g.draw(toScreenPath(map, routePath));
        for (int i = 0; i < routeTraffic.size(); i++) {
            TrafficLevel level = routeTraffic.get(i);
            if (level == TrafficLevel.SLOW || level == TrafficLevel.JAM) {
                g.setColor(level == TrafficLevel.JAM ? TRAFFIC_JAM : TRAFFIC_SLOW);
                g.draw(toScreenPath(map, routePath.subList(i, i + 2)));
            }
        }
        
        drawRouteEnd(g, toScreen(map, startPosition), "A", UiTheme.GREEN);
        drawRouteEnd(g, toScreen(map, endPosition), "B", UiTheme.DANGER);
    }
    
    private void drawRouteEnd(Graphics2D g, Point2D point, String label, Color color) {
        int x = (int) point.getX();
        int y = (int) point.getY() - 24; // Di atas ikon lokasi, supaya keduanya terbaca
        g.setColor(Color.WHITE);
        g.fillOval(x - 13, y - 13, 26, 26);
        g.setColor(color);
        g.fillOval(x - 11, y - 11, 22, 22);
        g.setColor(Color.WHITE);
        g.setFont(UiTheme.font(Font.BOLD, 13));
        FontMetrics fm = g.getFontMetrics();
        g.drawString(label, x - fm.stringWidth(label) / 2, y + fm.getAscent() / 2 - 1);
    }
    
    private void updateWaypoints() {
        WaypointPainter<CustomWaypoint> waypointPainter = new WaypointPainter<CustomWaypoint>() {
            // ========== POLYMORPHISM: Override WaypointPainter untuk custom rendering ==========
            @Override  // ← POLYMORPHISM: Override doPaint() untuk menggambar custom markers, routes, dan user position di map
            protected void doPaint(Graphics2D g, JXMapViewer map, int width, int height) {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                drawRoads(g, map);
                if (routeVisible && routePath.size() > 1) {
                    drawRoute(g, map);
                }

                // Calculate icon size based on zoom level
                int zoom = map.getZoom();
                double zoomFactor = zoom >= MAX_ZOOM ? 1.0 : 1.25; // Sedikit lebih besar saat didekatkan
                int iconSize = (int)(28 * zoomFactor);
                int iconHalf = iconSize / 2;
                int fontSize = (int)(11 * zoomFactor);

                // Synchronized iteration to prevent ConcurrentModificationException
                synchronized (waypoints) {
                    for (CustomWaypoint wp : waypoints) {
                        // Convert geo position to pixel using tile factory (consistent with Google Maps)
                        Point2D pixel = map.getTileFactory().geoToPixel(wp.getPosition(), map.getZoom());
                        Rectangle viewportBounds = map.getViewportBounds();
                        int x = (int)(pixel.getX() - viewportBounds.getX());
                        int y = (int)(pixel.getY() - viewportBounds.getY());

                        // If waypoint has custom icon path, render uploaded icon
                        if (wp.getIconPath() != null && !wp.getIconPath().isEmpty()) {
                            BufferedImage icon = loadIcon(wp.getIconPath());
                            if (icon != null) {
                                // Render icon centered at position with zoom-scaled size
                                g.drawImage(icon, x - iconHalf, y - iconHalf, iconSize, iconSize, null);
                            } else {
                                // Fallback to default pin if file not found
                                g.setFont(new Font("Segoe UI Emoji", Font.PLAIN, (int)(18 * zoomFactor)));
                                g.drawString("📍", x - (int)(8 * zoomFactor), y + (int)(6 * zoomFactor));
                            }
                        } else {
                            // Default emoji icon for buildings and GeoJSON markers
                            g.setFont(new Font("Segoe UI Emoji", Font.PLAIN, (int)(18 * zoomFactor)));
                            String iconEmoji = wp.getIcon() != null && !wp.getIcon().isEmpty() ? wp.getIcon() : "📍";
                            g.drawString(iconEmoji, x - (int)(8 * zoomFactor), y + (int)(6 * zoomFactor));
                        }

                        // Draw label below icon with scaled font
                        g.setFont(UiTheme.font(Font.BOLD, fontSize));
                        FontMetrics fm = g.getFontMetrics();
                        int labelWidth = fm.stringWidth(wp.getName());

                        g.setColor(new Color(255, 255, 255, 230));
                        g.fillRoundRect(x - labelWidth/2 - 5, y + iconHalf + 2, labelWidth + 10, fm.getHeight(), 8, 8);
                        g.setColor(Color.BLACK);
                        g.drawString(wp.getName(), x - labelWidth/2, y + iconHalf + 2 + fm.getAscent());
                    }
                }
                
                // Draw USER POSITION MARKER (16px, draggable, blue with location pin icon)
                if (userPosition != null) {
                    Point2D userPixel = map.getTileFactory().geoToPixel(userPosition, map.getZoom());
                    Rectangle viewportBounds = map.getViewportBounds();
                    int ux = (int)(userPixel.getX() - viewportBounds.getX());
                    int uy = (int)(userPixel.getY() - viewportBounds.getY());
                    
                    // Draw outer circle (blue)
                    g.setColor(new Color(33, 150, 243)); // Material Blue
                    g.fillOval(ux - 8, uy - 8, 16, 16);
                    
                    // Draw inner circle (white)
                    g.setColor(Color.WHITE);
                    g.fillOval(ux - 5, uy - 5, 10, 10);
                    
                    // Draw center dot (blue)
                    g.setColor(new Color(33, 150, 243));
                    g.fillOval(ux - 3, uy - 3, 6, 6);
                    
                    // Draw label "Posisi Saya"
                    g.setFont(UiTheme.font(Font.BOLD, 11));
                    FontMetrics fm = g.getFontMetrics();
                    String label = "Posisi Saya";
                    int labelWidth = fm.stringWidth(label);
                    
                    g.setColor(new Color(255, 255, 255, 240));
                    g.fillRoundRect(ux - labelWidth/2 - 6, uy + 12, labelWidth + 12, 18, 6, 6);
                    g.setColor(new Color(33, 150, 243));
                    g.drawString(label, ux - labelWidth/2, uy + 25);
                }
            }
        };

        waypointPainter.setWaypoints(waypoints);

        // === GABUNGKAN overlay abu-abu dengan waypoint painter menggunakan CompoundPainter ===
        List<org.jxmapviewer.painter.Painter<JXMapViewer>> painters = new ArrayList<>();
        painters.add(overlayPainter);  // Overlay abu-abu di layer pertama (background)
        painters.add(waypointPainter);  // Waypoint di layer kedua (foreground)
        
        CompoundPainter<JXMapViewer> compoundPainter = new CompoundPainter<>(painters);
        mapViewer.setOverlayPainter(compoundPainter);
        
        // Force repaint to show route immediately
        mapViewer.repaint();

        // Remove ONLY old custom mouse listeners (preserve PanMouseInputListener)
        MouseListener[] listeners = mapViewer.getMouseListeners();
        for (MouseListener ml : listeners) {
            // Keep the pan listener, remove anonymous custom listeners
            if (ml != panListener && ml.getClass().isAnonymousClass()) {
                mapViewer.removeMouseListener(ml);
            }
        }
        
        // Remove old mouse motion listeners (preserve PanMouseInputListener)
        java.awt.event.MouseMotionListener[] motionListeners = mapViewer.getMouseMotionListeners();
        for (java.awt.event.MouseMotionListener mml : motionListeners) {
            // Keep the pan listener, remove anonymous custom listeners
            if (mml != panListener && mml.getClass().isAnonymousClass()) {
                mapViewer.removeMouseMotionListener(mml);
            }
        }

        // Add custom listener for user marker dragging
        // IMPORTANT: Don't use e.consume() - just set flag and let pan listener check it
        MouseAdapter markerMouseListener = new MouseAdapter() {
            // ========== POLYMORPHISM: Override MouseAdapter untuk detect user marker drag ==========
            @Override  // ← POLYMORPHISM: Override mousePressed() untuk mendeteksi awal drag pada user marker
            public void mousePressed(MouseEvent e) {
                // Check if clicking on user marker
                if (userPosition != null) {
                    Point2D userPixel = mapViewer.getTileFactory().geoToPixel(userPosition, mapViewer.getZoom());
                    Rectangle viewportBounds = mapViewer.getViewportBounds();
                    int ux = (int)(userPixel.getX() - viewportBounds.getX());
                    int uy = (int)(userPixel.getY() - viewportBounds.getY());
                    
                    if (e.getPoint().distance(new Point(ux, uy)) < 15) {
                        isDraggingUserMarker = true;
                        logger.info("Started dragging user marker");
                    }
                }
            }
            
            // ========== POLYMORPHISM: Override MouseAdapter untuk end user marker drag ==========
            @Override  // ← POLYMORPHISM: Override mouseReleased() untuk menyelesaikan drag user marker dan update UI
            public void mouseReleased(MouseEvent e) {
                if (isDraggingUserMarker) {
                    isDraggingUserMarker = false;
                    logger.info("Stopped dragging user marker at: " + userPosition);
                    
                    // Update combo boxes after moving user position
                    updateLocationComboBoxes();
                }
            }
        };
        
        java.awt.event.MouseMotionAdapter markerMotionListener = new java.awt.event.MouseMotionAdapter() {
            // ========== POLYMORPHISM: Override MouseMotionAdapter untuk drag user marker ==========
            @Override  // ← POLYMORPHISM: Override mouseDragged() untuk update posisi user marker secara real-time saat di-drag
            public void mouseDragged(MouseEvent e) {
                if (isDraggingUserMarker) {
                    // Convert screen coordinates to geo position
                    Point screenPoint = e.getPoint();
                    Rectangle viewportBounds = mapViewer.getViewportBounds();
                    
                    // Calculate world coordinates
                    Point2D worldPoint = new Point2D.Double(
                        screenPoint.x + viewportBounds.getX(),
                        screenPoint.y + viewportBounds.getY()
                    );
                    
                    // Convert to geo position
                    GeoPosition newPos = mapViewer.getTileFactory().pixelToGeo(worldPoint, mapViewer.getZoom());
                    userPosition = newPos;
                    
                    // Immediate repaint to show smooth dragging
                    mapViewer.repaint();
                }
            }
        };
        
        mapViewer.addMouseListener(markerMouseListener);
        mapViewer.addMouseMotionListener(markerMotionListener);
        
        // Add click listener for showing waypoint info (separate from drag)
        mapViewer.addMouseListener(new MouseAdapter() {
            // ========== POLYMORPHISM: Override MouseAdapter untuk show waypoint info ==========
            @Override  // ← POLYMORPHISM: Override mouseClicked() untuk menampilkan info waypoint saat diklik
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 1 && !isDraggingUserMarker) {
                    Point point = e.getPoint();
                    
                    // Check if clicking on user marker - do nothing (already handled by drag listener)
                    if (userPosition != null) {
                        Point2D userPixel = mapViewer.getTileFactory().geoToPixel(userPosition, mapViewer.getZoom());
                        Rectangle viewportBounds = mapViewer.getViewportBounds();
                        int ux = (int)(userPixel.getX() - viewportBounds.getX());
                        int uy = (int)(userPixel.getY() - viewportBounds.getY());
                        
                        if (point.distance(new Point(ux, uy)) < 15) {
                            return; // Don't show info for user marker
                        }
                    }
                    
                    // Check waypoints
                    synchronized (waypoints) {
                        for (CustomWaypoint wp : waypoints) {
                            Point2D pixel = mapViewer.getTileFactory().geoToPixel(wp.getPosition(), mapViewer.getZoom());
                            Rectangle viewportBounds = mapViewer.getViewportBounds();
                            int wpX = (int)(pixel.getX() - viewportBounds.getX());
                            int wpY = (int)(pixel.getY() - viewportBounds.getY());
                            Point2D waypointPoint = new Point2D.Double(wpX, wpY);
                            
                            if (point.distance(waypointPoint) < 20) {
                                showWaypointInfo(wp);
                                break;
                            }
                        }
                    }
                }
            }
        });
        
        logger.info("Waypoints updated and painted on map");
    }

    /**
     * Public method to refresh legend - can be called after admin adds new markers
     */
    public void refreshLegendFromDatabase() {
        new SwingWorker<Void, Void>() {
            @Override  // ← POLYMORPHISM: Override doInBackground untuk memuat ulang data
            protected Void doInBackground() {
                waypoints.clear();
                loadBuildingsFromDatabase();
                loadMarkersFromDatabase();
                loadRoadsFromDatabase();
                return null;
            }
            
            @Override
            protected void done() {
                iconCache.clear();
                updateWaypoints();
                updateLocationComboBoxes();
                refreshLegend();
            }
        }.execute();
    }
    
    /**
     * Update layout based on screen width
     * Switch between desktop (sidebar left) and mobile (sidebar bottom) layout
     */
    private void updateLayoutForScreenSize() {
        int width = getWidth();
        boolean shouldBeMobile = width < MOBILE_BREAKPOINT;
        
        // Only update if layout mode changes
        if (shouldBeMobile != isMobileLayout) {
            isMobileLayout = shouldBeMobile;
            
            // Remove existing components
            mainPanel.remove(infoPanel);
            mainPanel.remove(centerContainer);
            
            if (isMobileLayout) {
                // Mobile layout: info panel at bottom
                mainPanel.add(centerContainer, BorderLayout.CENTER);
                
                // Make info panel scrollable for mobile
                JScrollPane infoScrollPane = new JScrollPane(infoPanel);
                infoScrollPane.setPreferredSize(new Dimension(0, 150));
                infoScrollPane.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.BORDER));
                infoScrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
                infoScrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);
                
                mainPanel.add(infoScrollPane, BorderLayout.SOUTH);
                
                // Update info panel width for mobile
                infoPanel.setPreferredSize(new Dimension(width - 20, 140));
            } else {
                // Desktop layout: info panel at left
                infoPanel.setPreferredSize(new Dimension(270, 0));
                mainPanel.add(infoPanel, BorderLayout.WEST);
                mainPanel.add(centerContainer, BorderLayout.CENTER);
            }
            
            // Refresh layout
            mainPanel.revalidate();
            mainPanel.repaint();
            
            logger.info("Layout switched to: " + (isMobileLayout ? "MOBILE" : "DESKTOP") + " (width: " + width + "px)");
        }
    }

    private void logout() {
        int confirm = JOptionPane.showConfirmDialog(this,
                "Apakah Anda yakin ingin kembali ke halaman utama?",
                "Konfirmasi",
                JOptionPane.YES_NO_OPTION);

        if (confirm == JOptionPane.YES_OPTION) {
            this.dispose();
            
            // Return to welcome screen (halaman hijau)
            PETA_USU.main(new String[]{});
        }
    }
    
    // === INHERITANCE: Inner Class extends DefaultWaypoint ===
    // CustomWaypoint MEWARISI semua method dari DefaultWaypoint
    // Tambahan: iconPath, buildingId, markerType (fitur baru)
    // Tujuan: Extend fungsionalitas DefaultWaypoint tanpa ubah class asli
    private static class CustomWaypoint extends DefaultWaypoint {
        private final String name;
        private final String type;
        private final String description;
        private final String icon;
        private final String iconPath;

        // Constructor dengan 5 parameters (dengan description)
        public CustomWaypoint(String name, GeoPosition coord, String type, String iconPath, String description) {
            super(coord);
            this.name = name;
            this.type = type;
            this.description = description != null ? description : "";
            this.icon = "";
            this.iconPath = iconPath;
        }

        // Constructor lengkap untuk GeoJSON dengan emoji icons (jika diperlukan)
        public CustomWaypoint(String name, String type, String description, String icon, GeoPosition coord, String iconPath) {
            super(coord);
            this.name = name;
            this.type = type;
            this.description = description != null ? description : "";
            this.icon = icon;
            this.iconPath = iconPath;
        }

        public String getName() { return name; }
        public String getType() { return type; }
        public String getDescription() { return description; }
        public String getIcon() { return icon; }
        public String getIconPath() { return iconPath; }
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
        java.awt.EventQueue.invokeLater(() -> new MapFrame("2205181001").setVisible(true));
    }
    
    /**
     * Show dialog for reporting road conditions
     */
    private void showReportDialog() {
        JDialog reportDialog = new JDialog(this, "Lapor Kondisi Jalan", true);
        reportDialog.setLayout(new BorderLayout(10, 10));
        
        // Main panel
        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        mainPanel.setBackground(Color.WHITE);
        
        // Title
        JLabel titleLabel = new JLabel("Laporan Kondisi Jalan");
        titleLabel.setFont(UiTheme.font(Font.BOLD, 18));
        titleLabel.setForeground(PRIMARY_GREEN);
        titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(titleLabel);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 5)));
        
        JLabel subtitleLabel = new JLabel("Bantu kami menjaga keamanan dan kenyamanan kampus");
        subtitleLabel.setFont(UiTheme.font(Font.PLAIN, 12));
        subtitleLabel.setForeground(Color.GRAY);
        subtitleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(subtitleLabel);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 20)));
        
        // Location field
        JLabel lblLocation = new JLabel("Lokasi:");
        lblLocation.setFont(MAIN_FONT);
        lblLocation.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(lblLocation);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 5)));
        
        JTextField txtLocation = new JTextField();
        txtLocation.setFont(MAIN_FONT);
        txtLocation.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        txtLocation.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(txtLocation);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 15)));
        
        // Coordinates (auto-filled from current map center)
        GeoPosition center = (mapViewer != null) ? mapViewer.getCenterPosition() 
            : new GeoPosition(3.5688, 98.6566); // Default USU coordinates
        JLabel lblCoords = new JLabel(String.format("Koordinat: %.6f, %.6f", 
            center.getLatitude(), center.getLongitude()));
        lblCoords.setFont(UiTheme.font(Font.ITALIC, 11));
        lblCoords.setForeground(Color.GRAY);
        lblCoords.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(lblCoords);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 15)));
        
        // Report type
        JLabel lblType = new JLabel("Tipe Laporan:");
        lblType.setFont(MAIN_FONT);
        lblType.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(lblType);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 5)));
        
        JComboBox<Report.ReportType> cboType = new JComboBox<>(Report.ReportType.values());
        cboType.setFont(MAIN_FONT);
        cboType.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        cboType.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(cboType);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 15)));
        
        // Description
        JLabel lblDesc = new JLabel("Deskripsi:");
        lblDesc.setFont(MAIN_FONT);
        lblDesc.setAlignmentX(Component.LEFT_ALIGNMENT);
        mainPanel.add(lblDesc);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 5)));
        
        JTextArea txtDescription = new JTextArea(5, 20);
        txtDescription.setFont(MAIN_FONT);
        txtDescription.setLineWrap(true);
        txtDescription.setWrapStyleWord(true);
        JScrollPane scrollDesc = new JScrollPane(txtDescription);
        scrollDesc.setAlignmentX(Component.LEFT_ALIGNMENT);
        scrollDesc.setMaximumSize(new Dimension(Integer.MAX_VALUE, 100));
        mainPanel.add(scrollDesc);
        mainPanel.add(Box.createRigidArea(new Dimension(0, 20)));
        
        // Buttons panel
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btnPanel.setBackground(Color.WHITE);
        btnPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        
        JButton btnCancel = new JButton("Batal");
        btnCancel.setFont(MAIN_FONT);
        btnCancel.addActionListener(e -> reportDialog.dispose());
        
        JButton btnSubmit = new JButton("Kirim Laporan");
        btnSubmit.setFont(MAIN_FONT);
        btnSubmit.setBackground(PRIMARY_GREEN);
        btnSubmit.setForeground(Color.WHITE);
        btnSubmit.setFocusPainted(false);
        btnSubmit.addActionListener(e -> {
            String location = txtLocation.getText().trim();
            String description = txtDescription.getText().trim();
            
            if (location.isEmpty()) {
                JOptionPane.showMessageDialog(reportDialog, 
                    "Lokasi tidak boleh kosong!", 
                    "Validasi", 
                    JOptionPane.WARNING_MESSAGE);
                return;
            }
            
            if (description.isEmpty()) {
                JOptionPane.showMessageDialog(reportDialog, 
                    "Deskripsi tidak boleh kosong!", 
                    "Validasi", 
                    JOptionPane.WARNING_MESSAGE);
                return;
            }
            
            // Create report object
            Report report = new Report();
            report.setUserNim("GUEST");
            report.setUserName("Guest User");
            report.setLocation(location);
            report.setLatitude(center.getLatitude());
            report.setLongitude(center.getLongitude());
            report.setDescription(description);
            report.setReportType((Report.ReportType) cboType.getSelectedItem());
            
            // Save to database
            ReportDAO reportDAO = new ReportDAO();
            boolean success = reportDAO.createReport(report);
            
            if (success) {
                JOptionPane.showMessageDialog(reportDialog,
                    "Terima kasih! Laporan Anda telah diterima dan akan segera ditindaklanjuti.",
                    "Laporan Terkirim",
                    JOptionPane.INFORMATION_MESSAGE);
                reportDialog.dispose();
            } else {
                JOptionPane.showMessageDialog(reportDialog,
                    "Gagal mengirim laporan. Silakan coba lagi.",
                    "Error",
                    JOptionPane.ERROR_MESSAGE);
            }
        });
        
        btnPanel.add(btnCancel);
        btnPanel.add(btnSubmit);
        mainPanel.add(btnPanel);
        
        reportDialog.add(mainPanel, BorderLayout.CENTER);
        reportDialog.pack();
        reportDialog.setSize(480, reportDialog.getHeight());
        reportDialog.setResizable(false);
        reportDialog.setLocationRelativeTo(this);
        reportDialog.setVisible(true);
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    // End of variables declaration//GEN-END:variables
}
