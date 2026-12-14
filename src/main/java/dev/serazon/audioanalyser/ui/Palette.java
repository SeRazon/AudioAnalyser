package dev.serazon.audioanalyser.ui;

import javafx.scene.paint.Color;

/**
 * Canvas tokens. Chrome colors live in {@code workstation.css}; these stay in
 * lockstep with that stylesheet.
 */
public final class Palette {

    public static final Color BG_ROOT = Color.web("#090C10");
    public static final Color PANEL_BG = Color.web("#0E131B");
    public static final Color CHROME_BG = Color.web("#11161F");

    public static final Color HAIRLINE = Color.rgb(255, 255, 255, 0.07);
    public static final Color GRID = Color.rgb(255, 255, 255, 0.025);
    public static final Color GRID_STRONG = Color.rgb(255, 255, 255, 0.07);
    public static final Color BEAT_GRID = Color.rgb(56, 189, 248, 0.035);
    public static final Color BEAT_BAR = Color.rgb(56, 189, 248, 0.09);

    public static final Color MUTE = Color.web("#6E7B8B");
    public static final Color TEXT = Color.web("#E2E8F0");
    public static final Color ACCENT = Color.web("#3B82F6");
    public static final Color COLD = Color.web("#7DD3FC");
    public static final Color PLAYHEAD_CORE = Color.web("#E0F2FE");
    public static final Color PLAYHEAD_GLOW = Color.rgb(125, 211, 252, 0.16);

    public static final Color MARKER = Color.web("#F59E0B");
    public static final Color MARKER_SELECTED = Color.web("#FCD34D");
    public static final Color MARKER_BG = Color.web("#18202C");
    public static final Color WELL = Color.web("#0B111A");

    private Palette() {
    }
}

