package dev.serazon.audioanalyser.ui.spectrum;

import javafx.scene.canvas.GraphicsContext;

/**
 * Strategy interface for rendering logarithmic FFT spectrum bands and peak caps.
 */
public interface SpectrumRenderer {

    String id();

    String displayName();

    void render(GraphicsContext gc, double inset, double width, double plotBottom,
                float[] levels, float[] peaks);
}
