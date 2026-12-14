package dev.serazon.audioanalyser.ui.spectrum;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

/**
 * Smooth filled area curve with an analytical peak-envelope trace.
 */
public final class CurveSpectrumRenderer implements SpectrumRenderer {

    private static final LinearGradient AREA_FILL = new LinearGradient(
            0, 1, 0, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0.0, Color.web("#1E3A8A", 0.14)),
            new Stop(0.5, Color.web("#2563EB", 0.32)),
            new Stop(1.0, Color.web("#38BDF8", 0.56))
    );

    private static final Color CURVE_STROKE = Color.web("#7DD3FC", 0.95);
    private static final Color PEAK_TRACE = Color.web("#E0F2FE", 0.48);

    private double[] xs = new double[0];
    private double[] ys = new double[0];
    private double[] peakYs = new double[0];

    @Override
    public String id() {
        return "curve";
    }

    @Override
    public String displayName() {
        return "平滑曲线";
    }

    @Override
    public void render(GraphicsContext gc, double inset, double width, double plotBottom,
                       float[] levels, float[] peaks) {
        int count = levels.length;
        if (count < 2) {
            return;
        }
        if (xs.length < count) {
            xs = new double[count];
            ys = new double[count];
            peakYs = new double[count];
        }

        double plotWidth = Math.max(1.0, width - inset * 2.0);
        double usableHeight = Math.max(8.0, plotBottom - 8.0);
        for (int i = 0; i < count; i++) {
            xs[i] = inset + (i * plotWidth) / (count - 1);
            ys[i] = plotBottom - Math.max(0f, Math.min(1f, levels[i])) * usableHeight;
            peakYs[i] = plotBottom - Math.max(0f, Math.min(1f, peaks[i])) * usableHeight;
        }

        // Filled smooth quadratic curve
        gc.beginPath();
        gc.moveTo(xs[0], plotBottom);
        gc.lineTo(xs[0], ys[0]);
        for (int i = 0; i < count - 1; i++) {
            double midX = 0.5 * (xs[i] + xs[i + 1]);
            double midY = 0.5 * (ys[i] + ys[i + 1]);
            gc.quadraticCurveTo(xs[i], ys[i], midX, midY);
        }
        gc.lineTo(xs[count - 1], ys[count - 1]);
        gc.lineTo(xs[count - 1], plotBottom);
        gc.closePath();
        gc.setFill(AREA_FILL);
        gc.fill();

        // Foreground bright stroke
        gc.beginPath();
        gc.moveTo(xs[0], ys[0]);
        for (int i = 0; i < count - 1; i++) {
            double midX = 0.5 * (xs[i] + xs[i + 1]);
            double midY = 0.5 * (ys[i] + ys[i + 1]);
            gc.quadraticCurveTo(xs[i], ys[i], midX, midY);
        }
        gc.lineTo(xs[count - 1], ys[count - 1]);
        gc.setStroke(CURVE_STROKE);
        gc.setLineWidth(1.8);
        gc.stroke();

        // Peak envelope trace
        gc.beginPath();
        gc.moveTo(xs[0], peakYs[0]);
        for (int i = 0; i < count - 1; i++) {
            double midX = 0.5 * (xs[i] + xs[i + 1]);
            double midY = 0.5 * (peakYs[i] + peakYs[i + 1]);
            gc.quadraticCurveTo(xs[i], peakYs[i], midX, midY);
        }
        gc.lineTo(xs[count - 1], peakYs[count - 1]);
        gc.setStroke(PEAK_TRACE);
        gc.setLineWidth(1.0);
        gc.stroke();
    }

    @Override
    public String toString() {
        return displayName();
    }
}
