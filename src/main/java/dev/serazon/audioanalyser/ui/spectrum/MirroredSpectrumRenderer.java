package dev.serazon.audioanalyser.ui.spectrum;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

/**
 * Symmetrical mirrored spectrum expanding above and below a central axis.
 */
public final class MirroredSpectrumRenderer implements SpectrumRenderer {

    private static final LinearGradient UPPER_GRADIENT = new LinearGradient(
            0, 1, 0, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0.0, Color.web("#7DD3FC", 0.90)),
            new Stop(0.55, Color.web("#38BDF8", 0.78)),
            new Stop(1.0, Color.web("#2563EB", 0.55))
    );

    private static final LinearGradient LOWER_GRADIENT = new LinearGradient(
            0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0.0, Color.web("#7DD3FC", 0.78)),
            new Stop(0.55, Color.web("#38BDF8", 0.55)),
            new Stop(1.0, Color.web("#1E3A8A", 0.34))
    );

    private static final Color CENTER_AXIS = Color.rgb(255, 255, 255, 0.08);
    private static final Color PEAK_COLOR = Color.web("#F0F9FF", 0.86);

    @Override
    public String id() {
        return "mirrored";
    }

    @Override
    public String displayName() {
        return "对称镜像";
    }

    @Override
    public void render(GraphicsContext gc, double inset, double width, double plotBottom,
                       float[] levels, float[] peaks) {
        int count = levels.length;
        if (count == 0) {
            return;
        }
        double plotWidth = Math.max(1.0, width - inset * 2.0);
        double midY = plotBottom * 0.5;
        double maxHalfH = Math.max(6.0, midY - 8.0);
        double slotWidth = plotWidth / count;
        double gap = Math.max(1.5, Math.min(3.5, slotWidth * 0.25));
        double barWidth = Math.max(2.0, slotWidth - gap);
        double radius = Math.min(2.5, barWidth * 0.35);

        gc.setStroke(CENTER_AXIS);
        gc.setLineWidth(1.0);
        gc.strokeLine(inset, Math.floor(midY) + 0.5, width - inset, Math.floor(midY) + 0.5);

        gc.setFill(UPPER_GRADIENT);
        for (int i = 0; i < count; i++) {
            float level = Math.max(0f, Math.min(1f, levels[i]));
            double h = Math.max(1.0, level * maxHalfH);
            double x = inset + i * slotWidth + gap * 0.5;
            gc.fillRoundRect(x, midY - h, barWidth, h, radius, radius);
        }

        gc.setFill(LOWER_GRADIENT);
        for (int i = 0; i < count; i++) {
            float level = Math.max(0f, Math.min(1f, levels[i]));
            double h = Math.max(1.0, level * maxHalfH);
            double x = inset + i * slotWidth + gap * 0.5;
            gc.fillRoundRect(x, midY, barWidth, h, radius, radius);
        }

        gc.setFill(PEAK_COLOR);
        for (int i = 0; i < count; i++) {
            float peak = Math.max(0f, Math.min(1f, peaks[i]));
            if (peak < 0.01f) {
                continue;
            }
            double x = inset + i * slotWidth + gap * 0.5;
            double offset = peak * maxHalfH;
            gc.fillRect(x, midY - offset - 2.0, barWidth, 1.5);
            gc.fillRect(x, midY + offset + 0.5, barWidth, 1.5);
        }
    }

    @Override
    public String toString() {
        return displayName();
    }
}
