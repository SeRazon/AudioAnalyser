package dev.serazon.audioanalyser.ui;

import java.util.function.DoubleConsumer;
import javafx.beans.binding.Bindings;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;

final class TransportBar extends HBox {

    private final Button playButton = new Button();
    private final SVGPath playIcon = Icons.fill(Icons.PLAY_TRIANGLE, Color.WHITE);
    private final SVGPath pauseIcon = Icons.fill(Icons.PAUSE_BARS, Color.WHITE);

    private final Label currentTimeLabel = new Label("00:00.000");
    private final Label totalTimeLabel = new Label("/ 00:00.000");
    private final Slider seekSlider = new Slider(0, 1, 0);
    private final Label formatLabel = new Label("16-bit PCM");

    private double durationSeconds;
    private boolean userScrubbing;
    private DoubleConsumer onSeek;

    TransportBar(StringProperty notice, Runnable onTogglePlay, DoubleConsumer onSeek) {
        this.onSeek = onSeek;

        getStyleClass().add("transport");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(14);

        playIcon.setTranslateX(1.0);
        playButton.getStyleClass().add("play-circle-btn");
        playButton.setGraphic(playIcon);
        playButton.setTooltip(new Tooltip("播放 / 暂停 (Space)"));
        playButton.setMinWidth(Region.USE_PREF_SIZE);
        playButton.setOnAction(e -> onTogglePlay.run());

        currentTimeLabel.getStyleClass().add("timecode-current");
        currentTimeLabel.setMinWidth(Region.USE_PREF_SIZE);
        totalTimeLabel.getStyleClass().add("timecode-total");
        totalTimeLabel.setMinWidth(Region.USE_PREF_SIZE);

        HBox timecodeBox = new HBox(5, currentTimeLabel, totalTimeLabel);
        timecodeBox.getStyleClass().add("timecode-box");
        timecodeBox.setMinWidth(Region.USE_PREF_SIZE);

        seekSlider.setDisable(true);
        seekSlider.setMinWidth(80);
        HBox.setHgrow(seekSlider, Priority.ALWAYS);

        seekSlider.setOnMousePressed(e -> {
            if (!seekSlider.isDisabled()) {
                userScrubbing = true;
            }
        });
        seekSlider.setOnMouseDragged(e -> {
            if (!seekSlider.isDisabled() && userScrubbing) {
                updateTimeDisplay(seekSlider.getValue());
                if (this.onSeek != null) {
                    this.onSeek.accept(seekSlider.getValue());
                }
            }
        });
        seekSlider.setOnMouseReleased(e -> {
            if (!seekSlider.isDisabled()) {
                if (this.onSeek != null) {
                    this.onSeek.accept(seekSlider.getValue());
                }
                userScrubbing = false;
            }
        });

        Label noticeLabel = new Label();
        noticeLabel.getStyleClass().add("transport-notice");
        noticeLabel.setMinWidth(Region.USE_PREF_SIZE);
        noticeLabel.textProperty().bind(notice);
        noticeLabel.visibleProperty().bind(notice.isNotEmpty());
        noticeLabel.managedProperty().bind(noticeLabel.visibleProperty());

        formatLabel.getStyleClass().add("pill-badge");
        formatLabel.setMinWidth(Region.USE_PREF_SIZE);
        formatLabel.visibleProperty().bind(Bindings.isEmpty(notice));
        formatLabel.managedProperty().bind(formatLabel.visibleProperty());

        getChildren().addAll(playButton, timecodeBox, seekSlider, noticeLabel, formatLabel);
    }

    void setTrackInfo(double durationSeconds, float sampleRate, int channels) {
        this.durationSeconds = Math.max(0.0, durationSeconds);
        seekSlider.setDisable(durationSeconds <= 0.0);
        seekSlider.setMin(0.0);
        seekSlider.setMax(Math.max(0.001, durationSeconds));
        seekSlider.setValue(0.0);
        String khz = formatSampleRateKhz(sampleRate);
        String ch = channels == 1 ? "Mono · " : "";
        formatLabel.setText(khz + " · " + ch + "16-bit");
        updateTimeDisplay(0.0);
    }

    void setPlaying(boolean playing) {
        playButton.setGraphic(playing ? pauseIcon : playIcon);
    }

    void syncTime(double currentSeconds) {
        if (!userScrubbing) {
            seekSlider.setValue(Math.max(0.0, Math.min(seekSlider.getMax(), currentSeconds)));
            updateTimeDisplay(currentSeconds);
        }
    }

    private void updateTimeDisplay(double currentSeconds) {
        currentTimeLabel.setText(formatTimecode(currentSeconds));
        totalTimeLabel.setText("/ " + formatTimecode(durationSeconds));
    }

    private static String formatSampleRateKhz(float sampleRate) {
        double khz = sampleRate / 1000.0;
        if (Math.abs(khz - Math.rint(khz)) < 1e-3) {
            return Integer.toString((int) Math.rint(khz)) + "kHz";
        }
        return String.format("%.1fkHz", khz);
    }

    static String formatTimecode(double seconds) {
        long totalMs = Math.max(0L, Math.round(seconds * 1000.0));
        long mins = totalMs / 60_000;
        long secs = (totalMs / 1000) % 60;
        long ms = totalMs % 1000;
        return String.format("%02d:%02d.%03d", mins, secs, ms);
    }
}


