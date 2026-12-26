package com.mycompany.peta_usu.ui;

import com.mycompany.peta_usu.dao.RoadClosureDAO;
import com.mycompany.peta_usu.dao.RoadDAO;
import com.mycompany.peta_usu.models.RoadClosure;
import com.mycompany.peta_usu.models.Road;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.time.LocalDate;
import com.mycompany.peta_usu.utils.MapRefreshUtil;
import java.awt.*;
import java.awt.geom.*;
import java.sql.Date;
import java.util.List;
import java.util.ArrayList;
import java.util.ArrayList;
import org.jxmapviewer.JXMapViewer;
import org.jxmapviewer.input.PanMouseInputListener;
import org.jxmapviewer.input.ZoomMouseWheelListenerCursor;
import org.jxmapviewer.painter.Painter;
import org.jxmapviewer.viewer.*;

/**
 * RoadClosurePanel - Panel untuk admin manage road closures
 * 
 * === 4 PILAR OOP ===
 * 1. ENCAPSULATION: Field closureDAO, mapViewer, allRoads PRIVATE
 * 2. INHERITANCE: Extends JPanel (parent: javax.swing.JPanel)
 *    Mewarisi method dari JPanel:
 *    • setLayout() - set layout manager
 *    • add() - tambah component
 *    • setBackground() - set background color
 *    • setBorder() - set border
 *    • revalidate(), repaint() - refresh UI
 *    - Implements Painter<JXMapViewer> untuk custom map rendering
 * 3. POLYMORPHISM: Override paint() untuk custom road rendering
 * 4. ABSTRACTION: Method decodePolyline() sembunyikan algoritma Google
 * 
 * @author PETA_USU Team
 */
public class RoadClosurePanel extends JPanel {  // ← INHERITANCE dari javax.swing.JPanel
    private static final Color CLOSED_COLOR = new Color(0xD32F2F);
    private static final Color TEMPORARY_COLOR = new Color(0xFB8C00);
    private static final Color ONE_WAY_COLOR = new Color(0x3949AB);
    
    // ========== ENCAPSULATION: Field PRIVATE ==========
    private RoadClosureDAO closureDAO;  // ← PRIVATE: Database access
    private RoadDAO roadDAO;            // ← PRIVATE: Database access
    private int currentUserId;          // ← PRIVATE: Session user ID
    
    private JTable closuresTable;       // ← PRIVATE: UI table
    private DefaultTableModel tableModel;  // ← PRIVATE: Table data
    private JButton btnAddClosure;
    private JButton btnEditClosure;
    private JButton btnDeleteClosure;
    private JButton btnRefresh;
    private JComboBox<String> cboClosureType;
    
    // Map components
    private JXMapViewer mapViewer;
    private List<Road> allRoads;
    private List<RoadClosure> currentClosures;
    
    public RoadClosurePanel(int userId) {
        this.currentUserId = userId;
        this.closureDAO = new RoadClosureDAO();
        this.roadDAO = new RoadDAO();
        this.allRoads = roadDAO.getAllRoads();
        this.currentClosures = closureDAO.getActiveClosures();
        
        initComponents();
        loadClosures();
        // Data bisa berubah dari menu lain, jadi muat ulang setiap panel dibuka
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentShown(java.awt.event.ComponentEvent e) {
                loadClosures();
            }
        });
    }
    
    private void initComponents() {
        setLayout(new BorderLayout(0, 16));
        setBackground(UiTheme.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(24, 26, 20, 26));
        
        add(UiTheme.pageHeader("Penutupan Jalan",
            "Rute pengguna otomatis menghindari jalan yang berstatus Berlaku."), BorderLayout.NORTH);
        
        // Split pane: Map on left, Table on right
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setDividerLocation(440);
        splitPane.setResizeWeight(0.5);
        splitPane.setBorder(null);
        splitPane.setLeftComponent(createMapPanel());
        splitPane.setRightComponent(createTablePanel());
        
        add(splitPane, BorderLayout.CENTER);
        
        // Bottom - Legenda
        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 0));
        bottomPanel.setOpaque(false);
        bottomPanel.add(legendItem("Ditutup permanen", CLOSED_COLOR));
        bottomPanel.add(legendItem("Ditutup sementara", TEMPORARY_COLOR));
        bottomPanel.add(legendItem("Satu arah", ONE_WAY_COLOR));
        bottomPanel.add(legendItem("Normal", Color.BLACK));
        add(bottomPanel, BorderLayout.SOUTH);
    }
    
    private static JLabel legendItem(String text, Color color) {
        JLabel label = new JLabel("\u25CF " + text);
        label.setForeground(color);
        return label;
    }
    
    private JPanel createMapPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 8));
        
        // Create map viewer with Google Maps
        // ========== POLYMORPHISM: Anonymous TileFactoryInfo ==========
        TileFactoryInfo info = new TileFactoryInfo(0, 19, 19, 256, true, true,
                "http://mt0.google.com/vt/lyrs=m", "x", "y", "z") {
            @Override  // ← POLYMORPHISM: Override getTileUrl untuk Google Maps
            public String getTileUrl(int x, int y, int zoom) {
                zoom = this.getTotalMapZoom() - zoom;
                return String.format("https://mt0.google.com/vt/lyrs=m&x=%d&y=%d&z=%d", x, y, zoom);
            }
        };
        DefaultTileFactory tileFactory = new DefaultTileFactory(info);
        tileFactory.setThreadPoolSize(8);
        
        mapViewer = new JXMapViewer();
        mapViewer.setTileFactory(tileFactory);
        
        // Set center to USU Campus (Medan)
        GeoPosition centerUSU = com.mycompany.peta_usu.services.CampusArea.getInstance().getCenter();
        mapViewer.setAddressLocation(centerUSU);
        mapViewer.setZoom(3);
        
        // Mouse listeners for pan and zoom
        PanMouseInputListener panListener = new PanMouseInputListener(mapViewer);
        mapViewer.addMouseListener(panListener);
        mapViewer.addMouseMotionListener(panListener);
        mapViewer.addMouseWheelListener(new ZoomMouseWheelListenerCursor(mapViewer));
        
        // Add road painter to show roads with closure status
        mapViewer.setOverlayPainter(CampusOutline.under(createRoadPainter()));
        
        mapViewer.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        panel.add(mapViewer, BorderLayout.CENTER);
        
        return panel;
    }
    
    private Painter<JXMapViewer> createRoadPainter() {
        // ========== POLYMORPHISM: Anonymous Painter<JXMapViewer> ==========
        return new Painter<JXMapViewer>() {
            @Override  // ← POLYMORPHISM: Override paint untuk custom road rendering
            public void paint(Graphics2D g, JXMapViewer map, int width, int height) {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                
                // Draw all roads with closure status colors
                for (Road road : allRoads) {
                    // Determine color based on closure status and road type
                    Color roadColor = getRoadColor(road);
                    g.setColor(roadColor);
                    g.setStroke(new BasicStroke(4.0f));
                    
                    // Check if road has polyline data
                    if (road.getPolylinePoints() != null && !road.getPolylinePoints().isEmpty()) {
                        // Draw using polyline (following actual road)
                        drawPolyline(g, map, road.getPolylinePoints());
                    } else {
                        // Fallback: Draw straight line
                        GeoPosition start = new GeoPosition(road.getStartLat(), road.getStartLng());
                        GeoPosition end = new GeoPosition(road.getEndLat(), road.getEndLng());
                        
                        Point2D startPoint = map.getTileFactory().geoToPixel(start, map.getZoom());
                        Point2D endPoint = map.getTileFactory().geoToPixel(end, map.getZoom());
                        
                        Rectangle viewportBounds = map.getViewportBounds();
                        
                        int x1 = (int) (startPoint.getX() - viewportBounds.getX());
                        int y1 = (int) (startPoint.getY() - viewportBounds.getY());
                        int x2 = (int) (endPoint.getX() - viewportBounds.getX());
                        int y2 = (int) (endPoint.getY() - viewportBounds.getY());
                        
                        g.drawLine(x1, y1, x2, y2);
                        
                        // Draw arrow for one-way streets
                        if (isOneWay(road)) {
                            drawArrow(g, x1, y1, x2, y2);
                        }
                    }
                }
            }
        };
    }
    
    /**
     * Draw polyline on map using encoded polyline string
     */
    private void drawPolyline(Graphics2D g, JXMapViewer map, String encodedPolyline) {
        try {
            List<GeoPosition> points = decodePolyline(encodedPolyline);
            if (points.size() < 2) return;
            
            Rectangle viewportBounds = map.getViewportBounds();
            
            for (int i = 0; i < points.size() - 1; i++) {
                GeoPosition p1 = points.get(i);
                GeoPosition p2 = points.get(i + 1);
                
                Point2D point1 = map.getTileFactory().geoToPixel(p1, map.getZoom());
                Point2D point2 = map.getTileFactory().geoToPixel(p2, map.getZoom());
                
                int x1 = (int) (point1.getX() - viewportBounds.getX());
                int y1 = (int) (point1.getY() - viewportBounds.getY());
                int x2 = (int) (point2.getX() - viewportBounds.getX());
                int y2 = (int) (point2.getY() - viewportBounds.getY());
                
                g.drawLine(x1, y1, x2, y2);
            }
        } catch (Exception e) {
            System.err.println("Error drawing polyline: " + e.getMessage());
        }
    }
    
    /**
     * Decode Google Maps encoded polyline
     */
    private List<GeoPosition> decodePolyline(String encoded) {
        return com.mycompany.peta_usu.services.GeoUtils.decodePolyline(encoded);
    }
    
    private Color getRoadColor(Road road) {
        // Check road type first (CLOSED type = always red)
        if (road.getRoadType() == Road.RoadType.CLOSED) {
            return CLOSED_COLOR; // Red - CLOSED type
        }
        
        // Check if road has active closure
        for (RoadClosure closure : currentClosures) {
            if (closure.getRoadId() == road.getRoadId() && closure.isCurrentlyActive()) {
                switch (closure.getClosureType()) {
                    case PERMANENT:
                        return CLOSED_COLOR; // Red
                    case TEMPORARY:
                        return TEMPORARY_COLOR; // Orange
                    case ONE_WAY:
                        return ONE_WAY_COLOR; // Blue
                }
            }
        }
        
        // Check road type for ONE_WAY
        if (road.getRoadType() == Road.RoadType.ONE_WAY) {
            return ONE_WAY_COLOR; // Blue - ONE_WAY type
        }
        
        // Default: normal road (black)
        return Color.BLACK;
    }
    
    private boolean isOneWay(Road road) {
        for (RoadClosure closure : currentClosures) {
            if (closure.getRoadId() == road.getRoadId() && 
                closure.getClosureType() == RoadClosure.ClosureType.ONE_WAY &&
                closure.isCurrentlyActive()) {
                return true;
            }
        }
        return false;
    }
    
    private void drawArrow(Graphics2D g, int x1, int y1, int x2, int y2) {
        double angle = Math.atan2(y2 - y1, x2 - x1);
        
        int arrowSize = 10;
        int midX = (x1 + x2) / 2;
        int midY = (y1 + y2) / 2;
        
        int[] xPoints = new int[3];
        int[] yPoints = new int[3];
        
        xPoints[0] = midX;
        yPoints[0] = midY;
        xPoints[1] = (int) (midX - arrowSize * Math.cos(angle - Math.PI / 6));
        yPoints[1] = (int) (midY - arrowSize * Math.sin(angle - Math.PI / 6));
        xPoints[2] = (int) (midX - arrowSize * Math.cos(angle + Math.PI / 6));
        yPoints[2] = (int) (midY - arrowSize * Math.sin(angle + Math.PI / 6));
        
        g.fillPolygon(xPoints, yPoints, 3);
    }
    
    private JPanel createTablePanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        
        // Filter panel
        JPanel filterPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        filterPanel.add(new JLabel("Filter Tipe:"));
        
        cboClosureType = new JComboBox<>(new String[]{
            "Semua", "Sementara", "Permanen", "Satu Arah"
        });
        cboClosureType.addActionListener(e -> filterClosures());
        filterPanel.add(cboClosureType);
        
        btnRefresh = new JButton("Muat Ulang");
        btnRefresh.addActionListener(e -> loadClosures());
        filterPanel.add(btnRefresh);
        
        panel.add(filterPanel, BorderLayout.NORTH);
        
        // Table
        String[] columns = {"ID", "Nama Jalan", "Tipe", "Alasan", "Mulai", "Selesai", "Status"};
        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        
        closuresTable = new JTable(tableModel);
        closuresTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        
        int[] widths = {35, 110, 80, 110, 80, 80, 70};
        for (int i = 0; i < widths.length; i++) {
            closuresTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        
        JScrollPane scrollPane = new JScrollPane(closuresTable);
        panel.add(scrollPane, BorderLayout.CENTER);
        
        // Buttons
        JPanel buttonsPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        
        btnAddClosure = new JButton("Tambah Penutupan");
        btnAddClosure.setBackground(UiTheme.GREEN);
        btnAddClosure.setForeground(Color.WHITE);
        btnAddClosure.addActionListener(e -> showAddClosureDialog());
        
        btnEditClosure = new JButton("Edit");
        btnEditClosure.addActionListener(e -> editSelectedClosure());
        
        btnDeleteClosure = new JButton("Hapus");
        btnDeleteClosure.setBackground(UiTheme.DANGER);
        btnDeleteClosure.setForeground(Color.WHITE);
        btnDeleteClosure.addActionListener(e -> deleteSelectedClosure());
        
        buttonsPanel.add(btnAddClosure);
        buttonsPanel.add(btnEditClosure);
        buttonsPanel.add(btnDeleteClosure);
        
        panel.add(buttonsPanel, BorderLayout.SOUTH);
        
        return panel;
    }
    
    private void loadClosures() {
        tableModel.setRowCount(0);
        allRoads = roadDAO.getAllRoads(); // Jalan bisa baru ditambah dari Peta Jalan
        currentClosures = closureDAO.getActiveClosures();
        
        for (RoadClosure closure : currentClosures) {
            if (!matchesFilter(closure)) {
                continue;
            }
            tableModel.addRow(new Object[]{
                closure.getClosureId(),
                closure.getRoadName(),
                typeLabel(closure.getClosureType()),
                closure.getReason(),
                closure.getStartDate(),
                closure.getEndDate(),
                statusOf(closure)
            });
        }
        
        // Refresh map to show updated closure status
        if (mapViewer != null) {
            mapViewer.repaint();
        }
    }
    
    private void filterClosures() {
        loadClosures();
    }
    
    /** Sesuai pilihan "Filter Tipe"; peta tetap menampilkan semua penutupan. */
    private boolean matchesFilter(RoadClosure closure) {
        Object selected = cboClosureType.getSelectedItem();
        return "Semua".equals(selected) || typeLabel(closure.getClosureType()).equals(selected);
    }
    
    /** Nama tipe seperti yang tampil di pilihan dialog. */
    private static String typeLabel(RoadClosure.ClosureType type) {
        return switch (type) {
            case TEMPORARY -> "Sementara";
            case PERMANENT -> "Permanen";
            case ONE_WAY -> "Satu Arah";
        };
    }
    
    /** Isi tanggal penutupan; tanggal selesai kosong berarti tanpa batas waktu. */
    private static void applyDates(RoadClosure closure, String start, String end) {
        Date startDate;
        Date endDate;
        try {
            startDate = start.isEmpty() ? null : Date.valueOf(start);
            endDate = end.isEmpty() ? null : Date.valueOf(end);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("tanggal harus berformat YYYY-MM-DD, contoh " + LocalDate.now());
        }
        if (startDate != null && endDate != null && endDate.before(startDate)) {
            throw new IllegalArgumentException("tanggal selesai lebih awal dari tanggal mulai");
        }
        closure.setStartDate(startDate);
        closure.setEndDate(endDate);
    }
    
    /** Status penutupan hari ini, supaya admin tahu mana yang sedang berlaku. */
    private static String statusOf(RoadClosure closure) {
        if (closure.isCurrentlyActive()) return "Berlaku";
        return closure.isActive() ? "Terjadwal" : "Tidak";
    }
    
    private void showAddClosureDialog() {
        JDialog dialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), 
            "Tambah Penutupan Jalan", true);
        dialog.setSize(450, 400);
        dialog.setLocationRelativeTo(this);
        
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 5, 5, 5);
        
        // Nama Jalan (dropdown)
        gbc.gridx = 0; gbc.gridy = 0;
        panel.add(new JLabel("Nama Jalan:"), gbc);
        
        gbc.gridx = 1;
        List<Road> roads = roadDAO.getAllRoads();
        JComboBox<Road> cboRoad = new JComboBox<>();
        for (Road road : roads) {
            cboRoad.addItem(road);
        }
        panel.add(cboRoad, gbc);
        
        // Closure Type
        gbc.gridx = 0; gbc.gridy = 1;
        panel.add(new JLabel("Tipe:"), gbc);
        
        gbc.gridx = 1;
        JComboBox<String> cboType = new JComboBox<>(new String[]{
            "Sementara", "Permanen", "Satu Arah"
        });
        panel.add(cboType, gbc);
        
        // Reason
        gbc.gridx = 0; gbc.gridy = 2;
        panel.add(new JLabel("Alasan:"), gbc);
        
        gbc.gridx = 1;
        JTextArea txtReason = new JTextArea(3, 20);
        txtReason.setLineWrap(true);
        panel.add(new JScrollPane(txtReason), gbc);
        
        // Start Date
        gbc.gridx = 0; gbc.gridy = 3;
        panel.add(new JLabel("Mulai (YYYY-MM-DD):"), gbc);
        
        gbc.gridx = 1;
        JTextField txtStartDate = new JTextField(LocalDate.now().toString());
        panel.add(txtStartDate, gbc);
        
        // End Date
        gbc.gridx = 0; gbc.gridy = 4;
        panel.add(new JLabel("Selesai (kosong = seterusnya):"), gbc);
        
        gbc.gridx = 1;
        JTextField txtEndDate = new JTextField(LocalDate.now().plusDays(7).toString());
        panel.add(txtEndDate, gbc);
        
        // Buttons
        gbc.gridx = 0; gbc.gridy = 5;
        gbc.gridwidth = 2;
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        
        JButton btnSave = new JButton("Simpan");
        btnSave.setBackground(UiTheme.GREEN);
        btnSave.setForeground(Color.WHITE);
        btnSave.addActionListener(e -> {
            try {
                Road selectedRoad = (Road) cboRoad.getSelectedItem();
                if (selectedRoad == null) {
                    JOptionPane.showMessageDialog(dialog, "Pilih jalan terlebih dahulu!");
                    return;
                }
                
                RoadClosure closure = new RoadClosure();
                closure.setRoadId(selectedRoad.getRoadId());
                
                String type = (String) cboType.getSelectedItem();
                RoadClosure.ClosureType closureType;
                switch (type) {
                    case "Sementara":
                        closureType = RoadClosure.ClosureType.TEMPORARY;
                        break;
                    case "Permanen":
                        closureType = RoadClosure.ClosureType.PERMANENT;
                        break;
                    case "Satu Arah":
                        closureType = RoadClosure.ClosureType.ONE_WAY;
                        break;
                    default:
                        closureType = RoadClosure.ClosureType.TEMPORARY;
                }
                closure.setClosureType(closureType);
                
                closure.setReason(txtReason.getText());
                applyDates(closure, txtStartDate.getText().trim(), txtEndDate.getText().trim());
                closure.setCreatedBy(currentUserId);
                
                if (closureDAO.insertClosure(closure)) {
                    JOptionPane.showMessageDialog(dialog, 
                        "Penutupan jalan berhasil ditambahkan!", 
                        "Sukses", 
                        JOptionPane.INFORMATION_MESSAGE);
                    dialog.dispose();
                    loadClosures();
                    MapRefreshUtil.refreshRoads();
                } else {
                    JOptionPane.showMessageDialog(dialog, 
                        "Gagal menambahkan penutupan jalan", 
                        "Error", 
                        JOptionPane.ERROR_MESSAGE);
                }
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(dialog, 
                    "Input tidak valid: " + ex.getMessage(), 
                    "Error", 
                    JOptionPane.ERROR_MESSAGE);
            }
        });
        
        JButton btnCancel = new JButton("Batal");
        btnCancel.addActionListener(e -> dialog.dispose());
        
        btnPanel.add(btnSave);
        btnPanel.add(btnCancel);
        panel.add(btnPanel, gbc);
        
        dialog.add(panel);
        dialog.setVisible(true);
    }
    
    private void editSelectedClosure() {
        int selectedRow = closuresTable.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, 
                "Pilih penutupan jalan yang akan diedit", 
                "Info", 
                JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        
        // Get closure data from table
        int closureId = (int) tableModel.getValueAt(selectedRow, 0);
        String roadName = (String) tableModel.getValueAt(selectedRow, 1);
        String type = (String) tableModel.getValueAt(selectedRow, 2);
        String reason = (String) tableModel.getValueAt(selectedRow, 3);
        String startDate = java.util.Objects.toString(tableModel.getValueAt(selectedRow, 4), "");
        String endDate = java.util.Objects.toString(tableModel.getValueAt(selectedRow, 5), "");
        
        // Create edit dialog
        JDialog dialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), 
            "Edit Penutupan Jalan", true);
        dialog.setSize(450, 400);
        dialog.setLocationRelativeTo(this);
        
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 5, 5, 5);
        
        // Nama Jalan (readonly display)
        gbc.gridx = 0; gbc.gridy = 0;
        panel.add(new JLabel("Nama Jalan:"), gbc);
        gbc.gridx = 1;
        JTextField txtRoadName = new JTextField(roadName);
        txtRoadName.setEditable(false);
        txtRoadName.setBackground(Color.LIGHT_GRAY);
        panel.add(txtRoadName, gbc);
        
        // Closure Type
        gbc.gridx = 0; gbc.gridy = 1;
        panel.add(new JLabel("Tipe:"), gbc);
        gbc.gridx = 1;
        JComboBox<String> cboType = new JComboBox<>(new String[]{
            "Sementara", "Permanen", "Satu Arah"
        });
        cboType.setSelectedItem(type);
        panel.add(cboType, gbc);
        
        // Reason
        gbc.gridx = 0; gbc.gridy = 2;
        panel.add(new JLabel("Alasan:"), gbc);
        gbc.gridx = 1;
        JTextArea txtReason = new JTextArea(reason, 3, 20);
        txtReason.setLineWrap(true);
        panel.add(new JScrollPane(txtReason), gbc);
        
        // Start Date
        gbc.gridx = 0; gbc.gridy = 3;
        panel.add(new JLabel("Mulai (YYYY-MM-DD):"), gbc);
        gbc.gridx = 1;
        JTextField txtStartDate = new JTextField(startDate);
        panel.add(txtStartDate, gbc);
        
        // End Date
        gbc.gridx = 0; gbc.gridy = 4;
        panel.add(new JLabel("Selesai (kosong = seterusnya):"), gbc);
        gbc.gridx = 1;
        JTextField txtEndDate = new JTextField(endDate);
        panel.add(txtEndDate, gbc);
        
        // Buttons
        gbc.gridx = 0; gbc.gridy = 5;
        gbc.gridwidth = 2;
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        
        JButton btnSave = new JButton("Simpan");
        btnSave.setBackground(UiTheme.GREEN);
        btnSave.setForeground(Color.WHITE);
        btnSave.addActionListener(e -> {
            try {
                RoadClosure closure = closureDAO.getClosureById(closureId);
                if (closure == null) {
                    JOptionPane.showMessageDialog(dialog, "Data penutupan tidak ditemukan!");
                    return;
                }
                
                String selectedType = (String) cboType.getSelectedItem();
                RoadClosure.ClosureType closureType;
                switch (selectedType) {
                    case "Sementara":
                        closureType = RoadClosure.ClosureType.TEMPORARY;
                        break;
                    case "Permanen":
                        closureType = RoadClosure.ClosureType.PERMANENT;
                        break;
                    case "Satu Arah":
                        closureType = RoadClosure.ClosureType.ONE_WAY;
                        break;
                    default:
                        closureType = RoadClosure.ClosureType.TEMPORARY;
                }
                closure.setClosureType(closureType);
                closure.setReason(txtReason.getText());
                applyDates(closure, txtStartDate.getText().trim(), txtEndDate.getText().trim());
                
                if (closureDAO.updateClosure(closure)) {
                    JOptionPane.showMessageDialog(dialog, 
                        "Penutupan jalan berhasil diupdate!", 
                        "Sukses", 
                        JOptionPane.INFORMATION_MESSAGE);
                    dialog.dispose();
                    loadClosures();
                    MapRefreshUtil.refreshRoads();
                } else {
                    JOptionPane.showMessageDialog(dialog, 
                        "Gagal mengupdate penutupan jalan", 
                        "Error", 
                        JOptionPane.ERROR_MESSAGE);
                }
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(dialog, 
                    "Input tidak valid: " + ex.getMessage(), 
                    "Error", 
                    JOptionPane.ERROR_MESSAGE);
            }
        });
        
        JButton btnCancel = new JButton("Batal");
        btnCancel.addActionListener(e -> dialog.dispose());
        
        btnPanel.add(btnSave);
        btnPanel.add(btnCancel);
        panel.add(btnPanel, gbc);
        
        dialog.add(panel);
        dialog.setVisible(true);
    }
    
    private void deleteSelectedClosure() {
        int selectedRow = closuresTable.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, 
                "Pilih penutupan jalan yang akan dihapus", 
                "Info", 
                JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        
        int confirm = JOptionPane.showConfirmDialog(this, 
            "Apakah Anda yakin ingin menghapus penutupan jalan ini?", 
            "Konfirmasi Hapus", 
            JOptionPane.YES_NO_OPTION);
        
        if (confirm == JOptionPane.YES_OPTION) {
            int closureId = (int) tableModel.getValueAt(selectedRow, 0);
            
            if (closureDAO.deleteClosure(closureId)) {
                JOptionPane.showMessageDialog(this, 
                    "Penutupan jalan berhasil dihapus!", 
                    "Sukses", 
                    JOptionPane.INFORMATION_MESSAGE);
                loadClosures();
                MapRefreshUtil.refreshRoads();
            } else {
                JOptionPane.showMessageDialog(this, 
                    "Gagal menghapus penutupan jalan", 
                    "Error", 
                    JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}
