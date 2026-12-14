package dev.serazon.audioanalyser.ui;

import java.util.function.Consumer;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;

/**
 * A card-clipped canvas surface that tracks its parent bounds and repaints on resize.
 */
final class CanvasSurface extends Pane {

    private final Canvas canvas = new Canvas();
    private final Consumer<CanvasSurface> painter;

    CanvasSurface(Consumer<CanvasSurface> painter) {
        this.painter = painter;
        getStyleClass().add("panel-card");
        setMinSize(0, 0);
        getChildren().add(canvas);

        Rectangle clip = new Rectangle();
        clip.setArcWidth(16);
        clip.setArcHeight(16);
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        canvas.setClip(clip);

        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());
        canvas.widthProperty().addListener(o -> repaint());
        canvas.heightProperty().addListener(o -> repaint());
    }

    void repaint() {
        if (canvas.getWidth() < 2 || canvas.getHeight() < 2) {
            return;
        }
        painter.accept(this);
    }

    GraphicsContext gc() {
        return canvas.getGraphicsContext2D();
    }

    double width() {
        return canvas.getWidth();
    }

    double height() {
        return canvas.getHeight();
    }
}

