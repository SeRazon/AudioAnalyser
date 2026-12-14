package dev.serazon.audioanalyser.ui;

import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/**
 * Minimal crisp vector icons built from SVGPath.
 */
final class Icons {

    private Icons() {
    }

    static Node stroke(String pathData, double scale, Color color) {
        SVGPath path = new SVGPath();
        path.setContent(pathData);
        path.setFill(Color.TRANSPARENT);
        path.setStroke(color);
        path.setStrokeWidth(1.65);
        path.setStrokeLineCap(StrokeLineCap.ROUND);
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        path.setScaleX(scale);
        path.setScaleY(scale);
        return path;
    }

    static SVGPath fill(String pathData, Color color) {
        SVGPath path = new SVGPath();
        path.setContent(pathData);
        path.setFill(color);
        path.setStroke(Color.TRANSPARENT);
        return path;
    }

    // 16x16 viewBox vector paths
    static final String FOLDER_OPEN = "M2 4.5 A1.5 1.5 0 0 1 3.5 3 H6.5 L8 4.8 H12.5 A1.5 1.5 0 0 1 14 6.3 V11.5 A1.5 1.5 0 0 1 12.5 13 H3.5 A1.5 1.5 0 0 1 2 11.5 Z";
    static final String PULSE_BPM = "M2 8.5 H4.5 L6.2 3.5 L8.8 12.5 L10.8 6.5 L12 8.5 H14";
    static final String MAGNET = "M4.5 3 V8 A3.5 3.5 0 0 0 11.5 8 V3 M4.5 5.5 H6.5 M9.5 5.5 H11.5";
    static final String CROSSHAIR = "M8 2.5 V5 M8 11 V13.5 M2.5 8 H5 M11 8 H13.5 M8 8 m-2.2 0 a2.2 2.2 0 1 0 4.4 0 a2.2 2.2 0 1 0 -4.4 0";
    static final String PIN_MARK = "M8 2.5 L11.5 6 L8 13.5 L4.5 6 Z";
    static final String SPARK_AUTO = "M8 2 L9.4 6.1 L13.5 7.5 L9.4 8.9 L8 13 L6.6 8.9 L2.5 7.5 L6.6 6.1 Z";
    static final String FIT_ZOOM = "M3 6 V3 H6 M10 3 H13 V6 M13 10 V13 H10 M6 13 H3 V10";
    static final String UNDO = "M5.5 5.5 L2.5 8.5 L5.5 11.5 M3 8.5 H10.2 A3.3 3.3 0 0 1 10.2 15";
    static final String UNDO_CLEAN = "M5.5 4.5 L2.5 7.5 L5.5 10.5 M3 7.5 H10 A3.5 3.5 0 0 1 10 14 H8";
    static final String REDO_CLEAN = "M10.5 4.5 L13.5 7.5 L10.5 10.5 M13 7.5 H6 A3.5 3.5 0 0 0 6 14 H8";
    static final String EXPORT = "M8 2.5 V10 M5 7.5 L8 10.5 L11 7.5 M3 12.5 H13";

    // Filled playback icons (centered around 14x14)
    static final String PLAY_TRIANGLE = "M3.5 2 L12.5 7 L3.5 12 Z";
    static final String PAUSE_BARS = "M3.2 2.2 H6 V11.8 H3.2 Z M8.5 2.2 H11.3 V11.8 H8.5 Z";
}
