package dev.serazon.audioanalyser.ui;

import dev.serazon.audioanalyser.dsp.SpectrumAnalyzer;
import dev.serazon.audioanalyser.model.AudioData;
import dev.serazon.audioanalyser.model.BeatGrid;
import dev.serazon.audioanalyser.model.Marker;
import dev.serazon.audioanalyser.ui.spectrum.SmoothBarsSpectrumRenderer;
import dev.serazon.audioanalyser.ui.spectrum.SpectrumRenderer;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

/**
 * Multi-card canvas viewport: overview strip, zoomed timeline with beat grid
 * and marker lane, and real-time FFT spectrum analyzer.
 */
final class ViewportView extends VBox {

    static final double INSET = 14;
    static final double EMPTY_SPAN_SEC = 32;
    static final double RULER_H = 24;
    static final double MARKER_LANE_H = 22;
    static final double HEADER_H = RULER_H + MARKER_LANE_H;
    static final double FREQ_MIN = 40;
    static final double FREQ_MAX = 20_000;
    private static final double MIN_ZOOM_SPAN_SEC = 0.25;

    private static final double[] FREQ_MAJOR = {50, 100, 200, 500, 1_000, 2_000, 5_000, 10_000, 20_000};
    private static final double[] FREQ_MINOR = {
            60, 70, 80, 90, 150, 300, 400, 600, 700, 800, 900,
            1_500, 3_000, 4_000, 6_000, 7_000, 8_000, 9_000, 15_000
    };

    private static final Color VIEWPORT_SHADE = Color.rgb(59, 130, 246, 0.11);
    private static final Color VIEWPORT_BORDER = Color.rgb(96, 165, 250, 0.45);
    private static final Color MARKER_LANE_BG = Color.rgb(255, 255, 255, 0.018);
    private static final Color MARKER_GUIDE = Color.web("#F59E0B", 0.36);
    private static final Color MARKER_GUIDE_SELECTED = Color.web("#FCD34D", 0.85);

    private static final Color EMPTY_CARD_FILL = Color.rgb(255, 255, 255, 0.018);
    private static final Color EMPTY_CARD_DROP_FILL = Color.rgb(59, 130, 246, 0.09);
    private static final Color EMPTY_CARD_STROKE = Color.rgb(110, 123, 139, 0.34);
    private static final Color EMPTY_CARD_DROP_STROKE = Color.web("#3B82F6", 0.88);

    private static final Font RULER_FONT = Font.font("Cascadia Mono", 10.5);
    private static final Font MARKER_FONT = Font.font("Microsoft YaHei UI", 11);
    private static final Font EMPTY_TITLE_FONT = Font.font("Microsoft YaHei UI", FontWeight.BOLD, 14.5);
    private static final Font EMPTY_SUB_FONT = Font.font("Microsoft YaHei UI", 12);

    private final StringProperty laneMessage;
    private final CanvasSurface overview = new CanvasSurface(this::paintOverview);
    private final CanvasSurface timeline = new CanvasSurface(this::paintTimeline);
    private final CanvasSurface spectrum = new CanvasSurface(this::paintSpectrum);

    private final SpectrumAnalyzer spectrumAnalyzer = new SpectrumAnalyzer();
    private SpectrumRenderer spectrumRenderer = new SmoothBarsSpectrumRenderer();

    private final BeatGrid beatGrid;
    private final List<Marker> markers;

    private AudioData audio;
    private double playheadSeconds;
    private double viewStartSeconds;
    private double viewSpanSeconds = EMPTY_SPAN_SEC;
    private boolean clickToMarkMode;
    private boolean dropHighlight;
    private Marker selectedMarker;

    private Runnable onOpenRequested;
    private DoubleConsumer onSeekRequested;
    private DoubleConsumer onAddMarkerRequested;
    private Consumer<Marker> onRemoveMarkerRequested;
    private MarkerMoveHandler onMoveMarkerCommitted;
    private BiConsumer<Marker, String> onRenameMarkerCommitted;

    private enum DragMode { NONE, SEEK_TIMELINE, PAN_TIMELINE, MOVE_MARKER }

    private DragMode dragMode = DragMode.NONE;
    private Marker draggingMarker;
    private double dragMarkerInitialTime;
    private double panAnchorMouseX;
    private double panAnchorViewStart;
    private TextField inlineRenameField;

    // Reusable buffers to keep per-frame painting GC-free.
    private float[] ovMin = new float[0];
    private float[] ovMax = new float[0];
    private float[] ovRms = new float[0];
    private int cachedOvWidth = -1;
    private AudioData cachedOvAudio;

    private float[] tlMin = new float[0];
    private float[] tlMax = new float[0];
    private float[] tlRms = new float[0];

    private double[] polyX = new double[0];
    private double[] polyY = new double[0];
    private double[] rmsPolyY = new double[0];

    @FunctionalInterface
    interface MarkerMoveHandler {
        void onMove(Marker marker, double oldSeconds, double newSeconds);
    }

    ViewportView(StringProperty laneMessage, BeatGrid beatGrid, List<Marker> markers) {
        this.laneMessage = laneMessage;
        this.beatGrid = beatGrid;
        this.markers = markers;
        setFillWidth(true);
        setSpacing(9);
        setPadding(new Insets(10));
        setStyle("-fx-background-color: #090C10;");

        overview.setAccessibleText("总览波形");
        timeline.setAccessibleText("时间轴");
        spectrum.setAccessibleText("频谱");

        overview.setMinHeight(60);
        overview.setPrefHeight(60);
        overview.setMaxHeight(60);
        spectrum.setMinHeight(186);
        spectrum.setPrefHeight(186);
        spectrum.setMaxHeight(186);
        timeline.setMinHeight(190);
        VBox.setVgrow(timeline, Priority.ALWAYS);

        installInteractions();

        getChildren().addAll(overview, timeline, spectrum);
        laneMessage.addListener((o, a, b) -> timeline.repaint());
    }

    void setOnOpenRequested(Runnable onOpenRequested) {
        this.onOpenRequested = onOpenRequested;
    }

    void setOnSeekRequested(DoubleConsumer onSeekRequested) {
        this.onSeekRequested = onSeekRequested;
    }

    void setOnAddMarkerRequested(DoubleConsumer onAddMarkerRequested) {
        this.onAddMarkerRequested = onAddMarkerRequested;
    }

    void setOnRemoveMarkerRequested(Consumer<Marker> onRemoveMarkerRequested) {
        this.onRemoveMarkerRequested = onRemoveMarkerRequested;
    }

    void setOnMoveMarkerCommitted(MarkerMoveHandler onMoveMarkerCommitted) {
        this.onMoveMarkerCommitted = onMoveMarkerCommitted;
    }

    void setOnRenameMarkerCommitted(BiConsumer<Marker, String> onRenameMarkerCommitted) {
        this.onRenameMarkerCommitted = onRenameMarkerCommitted;
    }

    void setDropHighlight(boolean active) {
        if (this.dropHighlight != active) {
            this.dropHighlight = active;
            timeline.repaint();
        }
    }

    void setSpectrumRenderer(SpectrumRenderer renderer) {
        if (renderer != null) {
            this.spectrumRenderer = renderer;
            spectrum.repaint();
        }
    }

    void setClickToMarkMode(boolean enabled) {
        this.clickToMarkMode = enabled;
        updateTimelineIdleCursor();
    }

    Marker getSelectedMarker() {
        return selectedMarker;
    }

    void setSelectedMarker(Marker marker) {
        this.selectedMarker = marker;
        repaintAll();
    }

    void setAudio(AudioData audio) {
        cancelInlineRename();
        this.audio = audio;
        this.cachedOvAudio = null;
        this.cachedOvWidth = -1;
        this.selectedMarker = null;
        this.playheadSeconds = 0.0;
        this.viewStartSeconds = 0.0;
        this.viewSpanSeconds = audio != null ? Math.max(MIN_ZOOM_SPAN_SEC, audio.durationSeconds()) : EMPTY_SPAN_SEC;
        this.spectrumAnalyzer.reset();
        if (audio != null) {
            this.spectrumAnalyzer.update(audio, 0.0, false, 0.05);
        }
        updateTimelineIdleCursor();
        repaintAll();
    }

    void updateFrame(double seconds, boolean activePlayback, double dtSeconds) {
        this.playheadSeconds = seconds;
        if (audio != null && activePlayback && viewSpanSeconds < audio.durationSeconds() - 1e-4) {
            double margin = viewSpanSeconds * 0.10;
            if (seconds < viewStartSeconds || seconds > viewStartSeconds + viewSpanSeconds) {
                viewStartSeconds = clampViewStart(seconds - margin);
            }
        }
        spectrumAnalyzer.update(audio, seconds, activePlayback, dtSeconds);
        overview.repaint();
        timeline.repaint();
        spectrum.repaint();
    }

    void resetZoom() {
        if (audio == null) {
            return;
        }
        viewStartSeconds = 0.0;
        viewSpanSeconds = Math.max(MIN_ZOOM_SPAN_SEC, audio.durationSeconds());
        repaintAll();
    }

    void repaintAll() {
        overview.repaint();
        timeline.repaint();
        spectrum.repaint();
    }

    void beginInlineRenameSelected() {
        if (selectedMarker == null || audio == null) {
            return;
        }
        openInlineRename(selectedMarker);
    }

    private void updateTimelineIdleCursor() {
        if (audio == null) {
            timeline.setCursor(Cursor.HAND);
        } else {
            timeline.setCursor(clickToMarkMode ? Cursor.CROSSHAIR : Cursor.DEFAULT);
        }
    }

    private void installInteractions() {
        overview.setOnMousePressed(e -> {
            if (e.getButton() == MouseButton.PRIMARY && audio != null) {
                seekAtOverviewX(e.getX());
            }
        });
        overview.setOnMouseDragged(e -> {
            if (e.isPrimaryButtonDown() && audio != null) {
                seekAtOverviewX(e.getX());
            }
        });

        timeline.setOnScroll(this::handleTimelineScroll);
        timeline.setOnMousePressed(this::handleTimelineMousePressed);
        timeline.setOnMouseDragged(this::handleTimelineMouseDragged);
        timeline.setOnMouseReleased(this::handleTimelineMouseReleased);
    }

    private void handleTimelineScroll(ScrollEvent event) {
        if (audio == null) {
            return;
        }
        double delta = event.getDeltaY();
        if (Math.abs(delta) < 1e-3) {
            return;
        }
        event.consume();

        double totalSec = Math.max(MIN_ZOOM_SPAN_SEC, audio.durationSeconds());
        double oldSpan = viewSpanSeconds;
        double factor = delta > 0 ? 0.82 : 1.0 / 0.82;
        double newSpan = Math.max(MIN_ZOOM_SPAN_SEC, Math.min(totalSec, oldSpan * factor));

        double plotW = Math.max(1.0, timeline.width() - INSET * 2.0);
        double anchorRatio = Math.max(0.0, Math.min(1.0, (event.getX() - INSET) / plotW));
        double anchorTime = viewStartSeconds + anchorRatio * oldSpan;

        viewSpanSeconds = newSpan;
        viewStartSeconds = clampViewStart(anchorTime - anchorRatio * newSpan);
        repaintAll();
    }

    private void handleTimelineMousePressed(MouseEvent event) {
        if (audio == null) {
            if (event.getButton() == MouseButton.PRIMARY && onOpenRequested != null) {
                onOpenRequested.run();
            }
            return;
        }
        cancelInlineRename();

        if (event.getButton() == MouseButton.MIDDLE
                || (event.getButton() == MouseButton.PRIMARY && event.isShiftDown())) {
            dragMode = DragMode.PAN_TIMELINE;
            panAnchorMouseX = event.getX();
            panAnchorViewStart = viewStartSeconds;
            timeline.setCursor(Cursor.CLOSED_HAND);
            return;
        }

        Marker hit = hitTestMarker(event.getX(), event.getY());
        if (event.getButton() == MouseButton.SECONDARY) {
            if (hit != null && onRemoveMarkerRequested != null) {
                onRemoveMarkerRequested.accept(hit);
            }
            return;
        }

        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }

        if (hit != null) {
            selectedMarker = hit;
            if (event.getClickCount() >= 2) {
                openInlineRename(hit);
                dragMode = DragMode.NONE;
            } else {
                dragMode = DragMode.MOVE_MARKER;
                draggingMarker = hit;
                dragMarkerInitialTime = hit.timestampSeconds();
                timeline.setCursor(Cursor.H_RESIZE);
            }
            repaintAll();
            return;
        }

        selectedMarker = null;
        double clickSec = clampTrackTime(timelineXToSeconds(event.getX(), timeline.width()));
        boolean inMarkerLane = event.getY() >= RULER_H && event.getY() < HEADER_H;
        boolean inWaveformLane = event.getY() >= HEADER_H;
        boolean shouldAddMarker = inMarkerLane
                || (inWaveformLane && (clickToMarkMode || event.isControlDown()));

        if (shouldAddMarker) {
            if (onAddMarkerRequested != null) {
                double finalSec = event.isAltDown()
                        ? clickSec
                        : beatGrid.maybeSnap(clickSec, audio.durationSeconds());
                onAddMarkerRequested.accept(finalSec);
            }
            dragMode = DragMode.NONE;
        } else {
            dragMode = DragMode.SEEK_TIMELINE;
            if (onSeekRequested != null) {
                onSeekRequested.accept(clickSec);
            }
        }
        repaintAll();
    }

    private void handleTimelineMouseDragged(MouseEvent event) {
        if (audio == null) {
            return;
        }
        switch (dragMode) {
            case PAN_TIMELINE -> {
                double plotW = Math.max(1.0, timeline.width() - INSET * 2.0);
                double dx = event.getX() - panAnchorMouseX;
                double deltaSec = (dx / plotW) * viewSpanSeconds;
                viewStartSeconds = clampViewStart(panAnchorViewStart - deltaSec);
                repaintAll();
            }
            case MOVE_MARKER -> {
                if (draggingMarker != null) {
                    double sec = clampTrackTime(timelineXToSeconds(event.getX(), timeline.width()));
                    double target = event.isAltDown()
                            ? sec
                            : beatGrid.maybeSnap(sec, audio.durationSeconds());
                    draggingMarker.setTimestampSeconds(target);
                    repaintAll();
                }
            }
            case SEEK_TIMELINE -> {
                if (onSeekRequested != null) {
                    double sec = clampTrackTime(timelineXToSeconds(event.getX(), timeline.width()));
                    onSeekRequested.accept(sec);
                }
            }
            case NONE -> {
            }
        }
    }

    private void handleTimelineMouseReleased(MouseEvent event) {
        if (dragMode == DragMode.MOVE_MARKER && draggingMarker != null) {
            double finalTime = draggingMarker.timestampSeconds();
            if (Math.abs(finalTime - dragMarkerInitialTime) > 1e-5 && onMoveMarkerCommitted != null) {
                onMoveMarkerCommitted.onMove(draggingMarker, dragMarkerInitialTime, finalTime);
            }
        }
        dragMode = DragMode.NONE;
        draggingMarker = null;
        updateTimelineIdleCursor();
    }

    private Marker hitTestMarker(double x, double y) {
        double w = timeline.width();
        double bestDist = 7.0;
        Marker best = null;
        for (Marker m : markers) {
            double mx = secondsToTimelineX(m.timestampSeconds(), w);
            if (mx < INSET - 12 || mx > w - INSET + 12) {
                continue;
            }
            if (y >= RULER_H && y <= HEADER_H) {
                double badgeW = Math.max(26.0, textWidth(m.label(), MARKER_FONT) + 12.0);
                if (x >= mx - 3 && x <= mx + badgeW) {
                    return m;
                }
            }
            double dist = Math.abs(x - mx);
            if (dist <= bestDist) {
                bestDist = dist;
                best = m;
            }
        }
        return best;
    }

    private void openInlineRename(Marker marker) {
        cancelInlineRename();
        double w = timeline.width();
        double mx = secondsToTimelineX(marker.timestampSeconds(), w);
        double fieldW = 128;
        double x = Math.max(INSET, Math.min(w - INSET - fieldW, mx));
        double y = RULER_H + 1;

        TextField field = new TextField(marker.label());
        field.getStyleClass().add("marker-inline-editor");
        field.setManaged(false);
        field.resizeRelocate(x, y, fieldW, MARKER_LANE_H - 2);

        field.setOnAction(e -> commitInlineRename(marker, field));
        field.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                cancelInlineRename();
            }
        });
        field.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (!isFocused && inlineRenameField == field) {
                commitInlineRename(marker, field);
            }
        });

        inlineRenameField = field;
        timeline.getChildren().add(field);
        field.requestFocus();
        field.selectAll();
    }

    private void commitInlineRename(Marker marker, TextField field) {
        if (inlineRenameField != field) {
            return;
        }
        String newText = field.getText() == null ? "" : field.getText().trim();
        cancelInlineRename();
        if (!newText.isEmpty() && !newText.equals(marker.label()) && onRenameMarkerCommitted != null) {
            onRenameMarkerCommitted.accept(marker, newText);
        }
    }

    private void cancelInlineRename() {
        if (inlineRenameField != null) {
            timeline.getChildren().remove(inlineRenameField);
            inlineRenameField = null;
        }
    }

    private void seekAtOverviewX(double x) {
        if (audio == null || onSeekRequested == null) {
            return;
        }
        double span = Math.max(1, overview.width() - INSET * 2);
        double t = Math.max(0.0, Math.min(1.0, (x - INSET) / span));
        onSeekRequested.accept(t * audio.durationSeconds());
    }

    private void paintOverview(CanvasSurface surface) {
        double w = surface.width();
        double h = surface.height();
        GraphicsContext gc = begin(surface);

        double mid = h / 2.0;
        double amp = h * 0.36;
        double totalSec = audio != null ? Math.max(0.01, audio.durationSeconds()) : EMPTY_SPAN_SEC;

        gc.setStroke(Palette.GRID);
        gc.strokeLine(INSET, snap(mid - amp), w - INSET, snap(mid - amp));
        gc.strokeLine(INSET, snap(mid + amp), w - INSET, snap(mid + amp));
        gc.setStroke(Palette.GRID_STRONG);
        gc.strokeLine(INSET, snap(mid), w - INSET, snap(mid));

        double cursorX = overviewXOf(playheadSeconds, w, totalSec);

        if (audio != null) {
            int plotW = Math.max(1, (int) Math.floor(w - INSET * 2));
            if (cachedOvAudio != audio || cachedOvWidth != plotW) {
                if (ovMin.length < plotW) {
                    ovMin = new float[plotW];
                    ovMax = new float[plotW];
                    ovRms = new float[plotW];
                }
                audio.sampleWaveform(0.0, audio.durationSeconds(), plotW, ovMin, ovMax, ovRms);
                cachedOvAudio = audio;
                cachedOvWidth = plotW;
            }
            drawSymmetricWaveform(gc, INSET, w, h, plotW, mid, amp, ovMin, ovMax, ovRms, cursorX);

            for (Marker m : markers) {
                double mx = snap(overviewXOf(m.timestampSeconds(), w, totalSec));
                gc.setStroke(m == selectedMarker ? Palette.MARKER_SELECTED : Palette.MARKER);
                gc.strokeLine(mx, 2, mx, 10);
            }

            if (viewSpanSeconds < totalSec - 1e-4) {
                double x0 = overviewXOf(viewStartSeconds, w, totalSec);
                double x1 = overviewXOf(Math.min(totalSec, viewStartSeconds + viewSpanSeconds), w, totalSec);
                gc.setFill(VIEWPORT_SHADE);
                gc.fillRoundRect(x0, 2, Math.max(4, x1 - x0), h - 4, 4, 4);
                gc.setStroke(VIEWPORT_BORDER);
                gc.strokeRoundRect(snap(x0), 2.5, Math.max(4, x1 - x0), h - 5, 4, 4);
            }
        }

        double majorStep = pickMajorTickStep(totalSec, w);
        gc.setStroke(Palette.GRID_STRONG);
        for (double sec = 0; sec <= totalSec + 1e-6; sec += majorStep) {
            double x = snap(overviewXOf(sec, w, totalSec));
            gc.strokeLine(x, 0, x, 5);
        }

        if (audio != null) {
            strokePlayhead(gc, cursorX, 0, h, false);
        }
    }

    private void paintTimeline(CanvasSurface surface) {
        double w = surface.width();
        double h = surface.height();
        GraphicsContext gc = begin(surface);

        double startSec = audio != null ? viewStartSeconds : 0.0;
        double spanSec = audio != null ? Math.max(0.05, viewSpanSeconds) : EMPTY_SPAN_SEC;
        double endSec = startSec + spanSec;

        // Marker lane subtle backdrop
        gc.setFill(MARKER_LANE_BG);
        gc.fillRect(0, RULER_H, w, MARKER_LANE_H);

        // Minimal low-presence grid lines
        double majorStep = pickMajorTickStep(spanSec, w);
        double minorStep = majorStep / 4.0;

        double firstMinor = Math.floor(startSec / minorStep) * minorStep;
        gc.setStroke(Palette.GRID);
        gc.setLineWidth(1);
        for (double sec = firstMinor; sec <= endSec + 1e-6; sec += minorStep) {
            if (sec < startSec - 1e-6) {
                continue;
            }
            double x = snap(secondsToTimelineX(sec, w));
            if (x < INSET - 1 || x > w - INSET + 1) {
                continue;
            }
            gc.strokeLine(x, HEADER_H, x, h);
        }

        double firstMajor = Math.floor(startSec / majorStep) * majorStep;
        gc.setStroke(Palette.GRID_STRONG);
        for (double sec = firstMajor; sec <= endSec + 1e-6; sec += majorStep) {
            if (sec < startSec - 1e-6) {
                continue;
            }
            double x = snap(secondsToTimelineX(sec, w));
            if (x < INSET - 1 || x > w - INSET + 1) {
                continue;
            }
            gc.strokeLine(x, HEADER_H, x, h);
            gc.strokeLine(x, 16, x, RULER_H);
        }

        if (audio != null) {
            paintBeatGrid(gc, w, h, startSec, endSec, spanSec);
        }

        gc.setStroke(Palette.HAIRLINE);
        gc.strokeLine(0, snap(RULER_H), w, snap(RULER_H));
        gc.strokeLine(0, snap(HEADER_H), w, snap(HEADER_H));

        double waveHeight = Math.max(10, h - HEADER_H);
        double mid = HEADER_H + waveHeight / 2.0;
        double amp = waveHeight * 0.42;

        gc.setStroke(Palette.GRID_STRONG);
        gc.strokeLine(INSET, snap(mid), w - INSET, snap(mid));

        double cursorX = secondsToTimelineX(playheadSeconds, w);

        if (audio != null) {
            int plotW = Math.max(1, (int) Math.floor(w - INSET * 2));
            if (tlMin.length < plotW) {
                tlMin = new float[plotW];
                tlMax = new float[plotW];
                tlRms = new float[plotW];
            }
            audio.sampleWaveform(startSec, endSec, plotW, tlMin, tlMax, tlRms);
            drawSymmetricWaveform(gc, INSET, w, h, plotW, mid, amp, tlMin, tlMax, tlRms, cursorX);
        }

        // Ruler timecodes
        gc.setFont(RULER_FONT);
        gc.setFill(Palette.MUTE);
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);
        for (double sec = firstMajor; sec <= endSec + 1e-6; sec += majorStep) {
            if (sec < startSec - 1e-6) {
                continue;
            }
            String label = formatRulerTime(sec, majorStep);
            double x = secondsToTimelineX(sec, w);
            double half = textWidth(label, RULER_FONT) / 2.0;
            if (x - half < 2 || x + half > w - 2) {
                continue;
            }
            gc.fillText(label, x, 9);
        }

        paintMarkers(gc, w, h, startSec, endSec);

        if (audio == null) {
            paintEmptyStateCard(gc, w, h);
        } else if (markers.isEmpty()) {
            gc.setFont(MARKER_FONT);
            gc.setFill(Color.web("#5B6777"));
            gc.setTextAlign(TextAlignment.LEFT);
            gc.setTextBaseline(VPos.CENTER);
            gc.fillText("标记轨: 点击此处或按 M 添加标记点 · 滚轮缩放时间轴", INSET + 4, RULER_H + MARKER_LANE_H / 2.0);
        }

        if (audio != null && playheadSeconds >= startSec - 1e-6 && playheadSeconds <= endSec + 1e-6) {
            strokePlayhead(gc, cursorX, 0, h, true);
        }
    }

    private void paintEmptyStateCard(GraphicsContext gc, double w, double h) {
        double bodyTop = HEADER_H;
        double bodyH = Math.max(80, h - bodyTop);
        double cardW = Math.min(390, Math.max(260, w - 80));
        double cardH = Math.min(156, Math.max(118, bodyH - 28));
        double cx = (w - cardW) * 0.5;
        double cy = bodyTop + (bodyH - cardH) * 0.5;

        gc.save();
        gc.setFill(dropHighlight ? EMPTY_CARD_DROP_FILL : EMPTY_CARD_FILL);
        gc.fillRoundRect(cx, cy, cardW, cardH, 12, 12);

        gc.setStroke(dropHighlight ? EMPTY_CARD_DROP_STROKE : EMPTY_CARD_STROKE);
        gc.setLineWidth(dropHighlight ? 1.5 : 1.15);
        gc.setLineDashes(6, 5);
        gc.strokeRoundRect(cx + 0.5, cy + 0.5, cardW - 1, cardH - 1, 12, 12);
        gc.setLineDashes();

        // Vector mini waveform + subtle accent glyph
        double iconCenterX = w * 0.5;
        double iconCenterY = cy + cardH * 0.31;
        double[] barHeights = {10, 20, 30, 18, 26, 14, 9};
        double barW = 3.0;
        double gap = 4.0;
        double totalIconW = barHeights.length * barW + (barHeights.length - 1) * gap;
        double startBarX = iconCenterX - totalIconW * 0.5;

        for (int i = 0; i < barHeights.length; i++) {
            double bh = barHeights[i];
            double bx = startBarX + i * (barW + gap);
            double by = iconCenterY - bh * 0.5;
            gc.setFill(i == 2 || i == 4 ? Palette.ACCENT : Color.web("#64748B", 0.72));
            gc.fillRoundRect(bx, by, barW, bh, 2, 2);
        }

        gc.setFont(EMPTY_TITLE_FONT);
        gc.setFill(dropHighlight ? Color.web("#93C5FD") : Palette.TEXT);
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);
        String title = dropHighlight ? "松开以加载音频文件" : "拖入音频文件或点击打开";
        gc.fillText(title, iconCenterX, cy + cardH * 0.62);

        gc.setFont(EMPTY_SUB_FONT);
        gc.setFill(Palette.MUTE);
        gc.fillText("支持 WAV / MP3 · 空格播放 · M 键打点", iconCenterX, cy + cardH * 0.80);
        gc.restore();
    }

    private void paintBeatGrid(GraphicsContext gc, double w, double h,
                               double startSec, double endSec, double spanSec) {
        double stepSec = beatGrid.gridStepSeconds();
        double plotW = Math.max(1.0, w - INSET * 2.0);
        double pxPerStep = (stepSec / spanSec) * plotW;

        int multiplier = 1;
        while (pxPerStep * multiplier < 18.0 && multiplier < 32) {
            multiplier *= 2;
        }
        double drawStep = stepSec * multiplier;
        long firstIdx = (long) Math.floor((startSec - beatGrid.offsetSeconds()) / drawStep);
        long lastIdx = (long) Math.ceil((endSec - beatGrid.offsetSeconds()) / drawStep);

        for (long idx = firstIdx; idx <= lastIdx; idx++) {
            double t = beatGrid.offsetSeconds() + idx * drawStep;
            if (t < startSec - 1e-6 || t > endSec + 1e-6 || t < 0) {
                continue;
            }
            double x = snap(secondsToTimelineX(t, w));
            if (x < INSET || x > w - INSET) {
                continue;
            }
            boolean isMeasure = ((idx * multiplier) % (4L * beatGrid.subdivision())) == 0;
            gc.setStroke(isMeasure ? Palette.BEAT_BAR : Palette.BEAT_GRID);
            gc.setLineWidth(1.0);
            gc.strokeLine(x, HEADER_H, x, h);
        }
    }

    private void paintMarkers(GraphicsContext gc, double w, double h, double startSec, double endSec) {
        gc.setFont(MARKER_FONT);
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setTextBaseline(VPos.CENTER);

        double lastBadgeRight = -1e9;
        for (Marker m : markers) {
            double t = m.timestampSeconds();
            if (t < startSec - 1e-4 || t > endSec + 1e-4) {
                continue;
            }
            boolean selected = (m == selectedMarker);
            double rawX = secondsToTimelineX(t, w);
            double x = snap(rawX);

            gc.setStroke(selected ? MARKER_GUIDE_SELECTED : MARKER_GUIDE);
            gc.setLineWidth(selected ? 1.5 : 1.0);
            gc.strokeLine(x, RULER_H, x, h);

            String text = m.label().isBlank() ? "M" : m.label();
            double badgeW = Math.min(124.0, Math.max(24.0, textWidth(text, MARKER_FONT) + 12.0));
            double badgeH = MARKER_LANE_H - 4.0;
            double badgeY = RULER_H + 2.0;
            double badgeX = Math.min(w - INSET - badgeW, x);

            if (!selected && badgeX < lastBadgeRight + 3.0) {
                continue;
            }
            lastBadgeRight = badgeX + badgeW;

            gc.setFill(selected ? Color.web("#2B2110") : Palette.MARKER_BG);
            gc.fillRoundRect(badgeX, badgeY, badgeW, badgeH, 4, 4);
            gc.setStroke(selected ? Palette.MARKER_SELECTED : Palette.MARKER);
            gc.setLineWidth(1.0);
            gc.strokeRoundRect(badgeX + 0.5, badgeY + 0.5, badgeW - 1.0, badgeH - 1.0, 4, 4);

            gc.setFill(selected ? Palette.MARKER_SELECTED : Palette.TEXT);
            gc.fillText(text, badgeX + 6.0, badgeY + badgeH * 0.5, badgeW - 10.0);
        }
        gc.setLineWidth(1.0);
    }

    private void paintSpectrum(CanvasSurface surface) {
        double w = surface.width();
        double h = surface.height();
        GraphicsContext gc = begin(surface);

        double plotBottom = h - 20;
        gc.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Palette.PANEL_BG),
                new Stop(1, Palette.WELL)));
        gc.fillRect(0, 0, w, h);

        gc.setStroke(Palette.GRID);
        gc.setLineWidth(1);
        for (int i = 1; i <= 3; i++) {
            double y = snap(plotBottom * i / 4.0);
            gc.strokeLine(INSET, y, w - INSET, y);
        }
        for (double freq : FREQ_MINOR) {
            double x = snap(freqToX(freq, w));
            gc.strokeLine(x, 0, x, plotBottom);
        }
        gc.setStroke(Palette.GRID_STRONG);
        for (double freq : FREQ_MAJOR) {
            double x = snap(freqToX(freq, w));
            gc.strokeLine(x, 0, x, plotBottom);
        }

        spectrumRenderer.render(gc, INSET, w, plotBottom, spectrumAnalyzer.levels(), spectrumAnalyzer.peaks());

        gc.setStroke(Palette.HAIRLINE);
        gc.setLineWidth(1);
        gc.strokeLine(INSET, snap(plotBottom), w - INSET, snap(plotBottom));

        gc.setFont(RULER_FONT);
        gc.setFill(Palette.MUTE);
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);
        double lastRight = -1;
        for (double freq : FREQ_MAJOR) {
            String label = freqLabel(freq);
            double x = freqToX(freq, w);
            double half = textWidth(label, RULER_FONT) / 2.0;
            if (x - half < lastRight + 6) {
                continue;
            }
            if (x + half > w - 2) {
                gc.setTextAlign(TextAlignment.RIGHT);
                gc.fillText(label, w - 4, plotBottom + 10);
                gc.setTextAlign(TextAlignment.CENTER);
                lastRight = w;
                continue;
            }
            gc.fillText(label, x, plotBottom + 10);
            lastRight = x + half;
        }
    }

    /**
     * Renders a symmetrical filled waveform envelope with vertical cyan-to-blue
     * gradient and distinct played vs unplayed brightness regions.
     */
    private void drawSymmetricWaveform(GraphicsContext gc, double startX, double totalW, double totalH,
                                       int plotW, double midY, double maxAmpPx,
                                       float[] min, float[] max, float[] rms, double playheadX) {
        if (plotW < 2) {
            return;
        }
        int vertCount = plotW * 2;
        if (polyX.length < vertCount) {
            polyX = new double[vertCount];
            polyY = new double[vertCount];
            rmsPolyY = new double[vertCount];
        }

        for (int i = 0; i < plotW; i++) {
            double x = startX + i + 0.5;
            double peak = Math.min(1.0, Math.max(Math.abs(max[i]), Math.abs(min[i])));
            double peakPx = Math.max(0.8, peak * maxAmpPx);
            double rmsPx = Math.max(0.5, Math.min(peak, rms[i]) * maxAmpPx);

            polyX[i] = x;
            polyY[i] = midY - peakPx;
            rmsPolyY[i] = midY - rmsPx;

            int back = vertCount - 1 - i;
            polyX[back] = x;
            polyY[back] = midY + peakPx;
            rmsPolyY[back] = midY + rmsPx;
        }

        double yTop = midY - maxAmpPx;
        double yBot = midY + maxAmpPx;

        LinearGradient playedOuter = new LinearGradient(0, yTop, 0, yBot, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#7DD3FC", 0.72)),
                new Stop(0.5, Color.web("#38BDF8", 0.88)),
                new Stop(1.0, Color.web("#2563EB", 0.72)));
        LinearGradient playedInner = new LinearGradient(0, yTop, 0, yBot, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#BAE6FD", 0.90)),
                new Stop(0.5, Color.web("#38BDF8", 0.95)),
                new Stop(1.0, Color.web("#2563EB", 0.90)));

        LinearGradient unplayedOuter = new LinearGradient(0, yTop, 0, yBot, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#38BDF8", 0.22)),
                new Stop(0.5, Color.web("#2563EB", 0.28)),
                new Stop(1.0, Color.web("#1D4ED8", 0.20)));
        LinearGradient unplayedInner = new LinearGradient(0, yTop, 0, yBot, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#7DD3FC", 0.32)),
                new Stop(0.5, Color.web("#38BDF8", 0.36)),
                new Stop(1.0, Color.web("#2563EB", 0.28)));

        double splitX = Math.max(0, Math.min(totalW, playheadX));

        // Unplayed region
        if (splitX < totalW) {
            gc.save();
            gc.beginPath();
            gc.rect(splitX, 0, totalW - splitX, totalH);
            gc.clip();
            gc.setFill(unplayedOuter);
            gc.fillPolygon(polyX, polyY, vertCount);
            gc.setFill(unplayedInner);
            gc.fillPolygon(polyX, rmsPolyY, vertCount);
            gc.restore();
        }

        // Played region
        if (splitX > 0) {
            gc.save();
            gc.beginPath();
            gc.rect(0, 0, splitX, totalH);
            gc.clip();
            gc.setFill(playedOuter);
            gc.fillPolygon(polyX, polyY, vertCount);
            gc.setFill(playedInner);
            gc.fillPolygon(polyX, rmsPolyY, vertCount);
            gc.restore();
        }
    }

    private double clampTrackTime(double sec) {
        if (audio == null) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(audio.durationSeconds(), sec));
    }

    private double clampViewStart(double candidate) {
        if (audio == null) {
            return 0.0;
        }
        double maxStart = Math.max(0.0, audio.durationSeconds() - viewSpanSeconds);
        return Math.max(0.0, Math.min(maxStart, candidate));
    }

    private double secondsToTimelineX(double seconds, double width) {
        double spanPx = Math.max(1, width - INSET * 2);
        double spanSec = audio != null ? Math.max(0.05, viewSpanSeconds) : EMPTY_SPAN_SEC;
        double startSec = audio != null ? viewStartSeconds : 0.0;
        return INSET + ((seconds - startSec) / spanSec) * spanPx;
    }

    private double timelineXToSeconds(double x, double width) {
        double spanPx = Math.max(1, width - INSET * 2);
        double spanSec = audio != null ? Math.max(0.05, viewSpanSeconds) : EMPTY_SPAN_SEC;
        double startSec = audio != null ? viewStartSeconds : 0.0;
        return startSec + ((x - INSET) / spanPx) * spanSec;
    }

    private static double overviewXOf(double seconds, double width, double totalSec) {
        double span = Math.max(1, width - INSET * 2);
        return INSET + (seconds / totalSec) * span;
    }

    private static double pickMajorTickStep(double spanSec, double width) {
        double plotW = Math.max(120.0, width - INSET * 2);
        double targetTicks = Math.max(3.0, plotW / 95.0);
        double rawStep = spanSec / targetTicks;
        double[] niceSteps = {0.1, 0.2, 0.5, 1, 2, 4, 5, 10, 15, 30, 60, 120, 300};
        for (double step : niceSteps) {
            if (step >= rawStep) {
                return step;
            }
        }
        return 600;
    }

    private static String formatRulerTime(double sec, double majorStep) {
        int totalMs = (int) Math.round(sec * 1000.0);
        int mins = totalMs / 60_000;
        int secs = (totalMs / 1000) % 60;
        int tenths = (totalMs % 1000) / 100;
        if (majorStep < 1.0) {
            return String.format("%d:%02d.%d", mins, secs, tenths);
        }
        return String.format("%d:%02d", mins, secs);
    }

    private static GraphicsContext begin(CanvasSurface surface) {
        GraphicsContext gc = surface.gc();
        gc.setImageSmoothing(true);
        gc.setFill(Palette.PANEL_BG);
        gc.fillRect(0, 0, surface.width(), surface.height());
        gc.setLineWidth(1);
        return gc;
    }

    private static void strokePlayhead(GraphicsContext gc, double rawX, double y0, double y1, boolean cap) {
        double x = snap(rawX);
        // Soft ambient glow around playhead
        gc.setStroke(Palette.PLAYHEAD_GLOW);
        gc.setLineWidth(5.0);
        gc.strokeLine(x, y0, x, y1);

        // Crisp foreground cursor
        gc.setStroke(Palette.PLAYHEAD_CORE);
        gc.setLineWidth(1.5);
        gc.strokeLine(x, y0, x, y1);
        gc.setLineWidth(1);

        if (cap) {
            gc.setFill(Palette.COLD);
            gc.fillPolygon(
                    new double[] {x - 5, x + 5, x + 5, x, x - 5},
                    new double[] {y0, y0, y0 + 5, y0 + 10, y0 + 5},
                    5
            );
            gc.setStroke(Palette.PLAYHEAD_CORE);
            gc.strokeLine(x - 3, y0 + 2.5, x + 3, y0 + 2.5);
        }
    }

    static double freqToX(double freq, double width) {
        double t = (Math.log(freq) - Math.log(FREQ_MIN)) / (Math.log(FREQ_MAX) - Math.log(FREQ_MIN));
        return INSET + t * Math.max(1, width - INSET * 2);
    }

    private static double snap(double v) {
        return Math.floor(v) + 0.5;
    }

    private static String freqLabel(double hz) {
        if (hz >= 1000) {
            return (int) (hz / 1000) + "k";
        }
        return Integer.toString((int) hz);
    }

    private static double textWidth(String value, Font font) {
        Text probe = new Text(value);
        probe.setFont(font);
        return probe.getLayoutBounds().getWidth();
    }
}



