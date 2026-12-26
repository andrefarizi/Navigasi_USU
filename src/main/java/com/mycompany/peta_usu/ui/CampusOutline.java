package com.mycompany.peta_usu.ui;

import com.mycompany.peta_usu.services.CampusArea;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import org.jxmapviewer.JXMapViewer;
import org.jxmapviewer.painter.Painter;
import org.jxmapviewer.viewer.GeoPosition;

/**
 * CampusOutline - Garis batas kampus USU untuk peta di panel admin.
 *
 * POLYMORPHISM: membungkus Painter lain; keduanya dipanggil lewat interface yang sama.
 *
 * @author PETA_USU Team
 */
final class CampusOutline implements Painter<JXMapViewer> {

    private final Painter<? super JXMapViewer> content;

    private CampusOutline(Painter<? super JXMapViewer> content) {
        this.content = content;
    }

    /** Gambar batas kampus di bawah isi peta yang sudah ada. */
    static Painter<JXMapViewer> under(Painter<? super JXMapViewer> content) {
        return new CampusOutline(content);
    }

    @Override
    public void paint(Graphics2D graphics, JXMapViewer map, int width, int height) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Rectangle viewport = map.getViewportBounds();
        Path2D outline = new Path2D.Double();
        for (GeoPosition position : CampusArea.getInstance().getBoundary()) {
            Point2D pixel = map.getTileFactory().geoToPixel(position, map.getZoom());
            double x = pixel.getX() - viewport.x;
            double y = pixel.getY() - viewport.y;
            if (outline.getCurrentPoint() == null) {
                outline.moveTo(x, y);
            } else {
                outline.lineTo(x, y);
            }
        }
        outline.closePath();
        g.setColor(UiTheme.GREEN_DARK);
        g.setStroke(new BasicStroke(2.5f));
        g.draw(outline);
        g.dispose();

        content.paint(graphics, map, width, height);
    }
}
