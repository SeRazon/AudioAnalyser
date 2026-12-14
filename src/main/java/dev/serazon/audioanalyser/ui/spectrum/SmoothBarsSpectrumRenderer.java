package dev.serazon.audioanalyser.ui.spectrum;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

/**
 * Smooth vertical bar spectrum with cool gradient fill and gravity-falling peak caps.
 */
public final class SmoothBarsSpectrumRenderer implements SpectrumRenderer {

    private static final LinearGradient BAR_GRADIENT = new LinearGradient(
            0, 1, 0, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0.00, Color.web("#1E3A8A", 0.55)),
            new Stop(0.45, Color.web("#2563EB", 0.80)),
            new Stop(0.85, Color.web("#38BDF8", 0.92)),
            new Stop(1.00, Color.web("#BAE6FD", 0.96))
    );

    private static final Color PEAK_CAP_COLOR = Color.web("#F0F9FF", 0.92);

    @Override
    public String id() {
        return "bars";
    }

    @Override
    public String displayName() {
        return "平滑柱状";
    }

    @Override
    public void render(GraphicsContext gc, double inset, double width, double plotBottom,
                       float[] levels, float[] peaks) {
        int count = levels.length;
        if (count == 0) {
            return;
        }
        double plotWidth = Math.max(1.0, width - inset * 2.0);
        double usableHeight = Math.max(8.0, plotBottom - 8.0);
        double slotWidth = plotWidth / count;
        double gap = Math.max(1.5, Math.min(4.0, slotWidth * 0.24));
        double barWidth = Math.max(2.0, slotWidth - gap);
        double radius = Math.min(4.0, barWidth * 0.45);

        gc.setFill(BAR_GRADIENT);
        for (int i = 0; i < count; i++) {
            float level = Math.max(0f, Math.min(1f, levels[i]));
            double x = inset + i * slotWidth + gap * 0.5;
            double barH = level * usableHeight;
            if (barH >= 1.5) {
                double y = plotBottom - barH;
                double r = Math.min(radius, barH * 0.5);
                gc.fillRoundRect(x, y, barWidth, barH, r, r);
            }
        }

        gc.setFill(PEAK_CAP_COLOR);
        for (int i = 0; i < count; i++) {
            float peak = Math.max(0f, Math.min(1f, peaks[i]));
            if (peak < 0.01f) {
                continue;
            }
            double x = inset + i * slotWidth + gap * 0.5;
            double peakY = Math.max(2.0, plotBottom - peak * usableHeight - 2.0);
            gc.fillRoundRect(x, peakY, barWidth, 2.0, 1.0, 1.0);
        }
    }

    @Override
    public String toString() {
        return displayName();
    }
}
