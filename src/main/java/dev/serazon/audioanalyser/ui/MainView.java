package dev.serazon.audioanalyser.ui;

import dev.serazon.audioanalyser.audio.AudioDecoder;
import dev.serazon.audioanalyser.audio.AudioPlayer;
import dev.serazon.audioanalyser.command.CommandHistory;
import dev.serazon.audioanalyser.command.MarkerCommands;
import dev.serazon.audioanalyser.dsp.AutoMarker;
import dev.serazon.audioanalyser.dsp.BpmDetector;
import dev.serazon.audioanalyser.model.AudioData;
import dev.serazon.audioanalyser.model.BeatGrid;
import dev.serazon.audioanalyser.model.ExportService;
import dev.serazon.audioanalyser.model.Marker;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import javafx.animation.AnimationTimer;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.concurrent.Task;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.stage.FileChooser;
import javax.sound.sampled.LineUnavailableException;

/**
 * Top rail, instrument viewport, transport. Drives the UI every frame from
 * {@link AudioPlayer#getCurrentTimeSeconds()} via {@link AnimationTimer}.
 */
public final class MainView extends BorderPane {

    private final AudioPlayer player = new AudioPlayer();
    private final BeatGrid beatGrid = new BeatGrid();
    private final List<Marker> markers = new ArrayList<>();

    private final StringProperty fileName = new SimpleStringProperty("未打开文件");
    private final StringProperty notice = new SimpleStringProperty("");
    private final StringProperty laneMessage = new SimpleStringProperty("打开一个 WAV 或 MP3");

    private final ViewportView viewport;
    private final CommandHistory history;
    private final ToolbarView toolbar;
    private final TransportBar transport;

    private int markerSequence = 1;
    private long lastFrameNanos = -1L;

    private final AnimationTimer clockTimer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            double dt = lastFrameNanos < 0 ? 1.0 / 60.0 : (now - lastFrameNanos) / 1_000_000_000.0;
            lastFrameNanos = now;

            if (player.getAudio() == null) {
                return;
            }
            double currentSec = player.getCurrentTimeSeconds();
            boolean playing = player.isPlaying();
            transport.syncTime(currentSec);
            transport.setPlaying(playing);
            viewport.updateFrame(currentSec, playing, dt);
        }
    };

    public MainView() {
        getStyleClass().add("workbench");

        viewport = new ViewportView(laneMessage, beatGrid, markers);
        history = new CommandHistory(viewport::repaintAll);
        toolbar = new ToolbarView(
                fileName,
                beatGrid,
                history,
                this::loadAudioFile,
                bpm -> viewport.repaintAll(),
                this::detectCurrentTrackBpm,
                snap -> {
                    beatGrid.setSnapEnabled(snap);
                    notice.set(snap ? "已启用节拍网格吸附 (" + formatBpm(beatGrid.bpm()) + " BPM)" : "");
                },
                viewport::setClickToMarkMode,
                this::addMarkerAtPlayhead,
                () -> autoMarkByBeats(1, null),
                () -> autoMarkByBeats(4, null),
                this::autoMarkByOnsets,
                () -> autoMarkByBeats(1, () -> exportFile(true)),
                () -> autoMarkByBeats(1, () -> exportFile(false)),
                this::clearAllMarkers,
                viewport::resetZoom,
                viewport::setSpectrumRenderer,
                () -> exportFile(true),
                () -> exportFile(false)
        );
        transport = new TransportBar(notice, this::togglePlayPause, this::seekTo);

        viewport.setOnOpenRequested(toolbar::triggerOpenDialog);
        viewport.setOnSeekRequested(this::seekTo);
        viewport.setOnAddMarkerRequested(this::addMarkerAtTime);
        viewport.setOnRemoveMarkerRequested(this::removeMarker);
        viewport.setOnMoveMarkerCommitted((marker, oldSec, newSec) ->
                history.execute(new MarkerCommands.MoveMarkerCommand(
                        markers, marker, oldSec, newSec, viewport::setSelectedMarker)));
        viewport.setOnRenameMarkerCommitted((marker, newLabel) ->
                history.execute(new MarkerCommands.RenameMarkerCommand(
                        marker, marker.label(), newLabel, viewport::setSelectedMarker)));

        player.setOnPlaybackEnded(() -> {
            transport.setPlaying(false);
            if (player.getAudio() != null) {
                double endSec = player.getAudio().durationSeconds();
                transport.syncTime(endSec);
                viewport.updateFrame(endSec, false, 1.0 / 60.0);
            }
        });

        setTop(toolbar);
        setCenter(viewport);
        setBottom(transport);

        installDragAndDrop();
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);
        clockTimer.start();
    }

    private void installDragAndDrop() {
        setOnDragOver(event -> {
            Dragboard db = event.getDragboard();
            if (findSupportedAudioFile(db) != null) {
                event.acceptTransferModes(TransferMode.COPY);
                viewport.setDropHighlight(true);
            }
            event.consume();
        });
        setOnDragExited(event -> {
            viewport.setDropHighlight(false);
            event.consume();
        });
        setOnDragDropped(event -> {
            viewport.setDropHighlight(false);
            Dragboard db = event.getDragboard();
            File audioFile = findSupportedAudioFile(db);
            boolean success = false;
            if (audioFile != null) {
                loadAudioFile(audioFile);
                success = true;
            } else if (db.hasFiles()) {
                notice.set("仅支持拖入 WAV 或 MP3 音频文件");
            }
            event.setDropCompleted(success);
            event.consume();
        });
    }

    private static File findSupportedAudioFile(Dragboard db) {
        if (!db.hasFiles()) {
            return null;
        }
        for (File f : db.getFiles()) {
            if (f != null && f.isFile()) {
                String name = f.getName().toLowerCase();
                if (name.endsWith(".wav") || name.endsWith(".mp3")) {
                    return f;
                }
            }
        }
        return null;
    }

    public void dispose() {
        clockTimer.stop();
        player.close();
    }

    private void handleKeyPressed(KeyEvent event) {
        if (getScene() != null && getScene().getFocusOwner() instanceof TextInputControl) {
            return;
        }
        if (event.getCode() == KeyCode.SPACE) {
            event.consume();
            togglePlayPause();
        } else if (event.getCode() == KeyCode.M) {
            event.consume();
            addMarkerAtPlayhead();
        } else if (event.isControlDown() && event.getCode() == KeyCode.Z) {
            event.consume();
            if (event.isShiftDown()) {
                if (history.redo()) {
                    notice.set("已重做");
                }
            } else if (history.undo()) {
                notice.set("已撤销");
            }
        } else if (event.isControlDown() && event.getCode() == KeyCode.Y) {
            event.consume();
            if (history.redo()) {
                notice.set("已重做");
            }
        } else if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
            Marker selected = viewport.getSelectedMarker();
            if (selected != null) {
                event.consume();
                removeMarker(selected);
            }
        } else if (event.getCode() == KeyCode.F2) {
            if (viewport.getSelectedMarker() != null) {
                event.consume();
                viewport.beginInlineRenameSelected();
            }
        } else if (event.getCode() == KeyCode.LEFT && player.getAudio() != null) {
            event.consume();
            double step = event.isShiftDown() ? 0.1 : 1.0;
            seekTo(player.getCurrentTimeSeconds() - step);
        } else if (event.getCode() == KeyCode.RIGHT && player.getAudio() != null) {
            event.consume();
            double step = event.isShiftDown() ? 0.1 : 1.0;
            seekTo(player.getCurrentTimeSeconds() + step);
        }
    }

    private void addMarkerAtPlayhead() {
        AudioData audio = player.getAudio();
        if (audio == null) {
            notice.set("请先打开音频再添加标记点");
            return;
        }
        double raw = player.getCurrentTimeSeconds();
        double target = beatGrid.maybeSnap(raw, audio.durationSeconds());
        addMarkerAtTime(target);
    }

    private void addMarkerAtTime(double seconds) {
        AudioData audio = player.getAudio();
        if (audio == null) {
            return;
        }
        double clamped = Math.max(0.0, Math.min(audio.durationSeconds(), seconds));
        String label = "M" + markerSequence++;
        Marker marker = new Marker(clamped, label);
        history.execute(new MarkerCommands.AddMarkerCommand(markers, marker, viewport::setSelectedMarker));
        notice.set("已添加标记 " + label + " @ " + TransportBar.formatTimecode(clamped));
    }

    private void removeMarker(Marker marker) {
        if (marker == null) {
            return;
        }
        history.execute(new MarkerCommands.RemoveMarkerCommand(markers, marker, viewport::setSelectedMarker));
        notice.set("已删除标记 " + marker.label());
    }

    private void autoMarkByBeats(int everyNBeats, Runnable afterComplete) {
        AudioData audio = player.getAudio();
        if (audio == null) {
            notice.set("请先打开音频再自动打点");
            return;
        }
        List<Marker> generated = AutoMarker.generateBeatMarkers(audio, beatGrid, everyNBeats);
        if (generated.isEmpty()) {
            notice.set("未生成有效节拍标记");
            return;
        }
        String desc = everyNBeats >= 4 ? "自动小节打点" : "自动节拍打点";
        history.execute(new MarkerCommands.ReplaceMarkersCommand(
                markers, generated, viewport::setSelectedMarker, desc));
        notice.set(desc + "完成: 共 " + generated.size() + " 个标记 (" + formatBpm(beatGrid.bpm()) + " BPM)");
        if (afterComplete != null) {
            afterComplete.run();
        }
    }

    private void autoMarkByOnsets() {
        AudioData data = player.getAudio();
        if (data == null) {
            notice.set("请先打开音频再自动打点");
            return;
        }
        toolbar.setLoading(true);
        notice.set("正在分析音频重音峰值并自动打点 ...");
        Task<List<Marker>> task = new Task<>() {
            @Override
            protected List<Marker> call() {
                return AutoMarker.generateOnsetMarkers(data, beatGrid, 0.22);
            }
        };
        task.setOnSucceeded(e -> {
            toolbar.setLoading(false);
            List<Marker> generated = task.getValue();
            if (generated.isEmpty()) {
                notice.set("未检测到明显重音峰值");
                return;
            }
            history.execute(new MarkerCommands.ReplaceMarkersCommand(
                    markers, generated, viewport::setSelectedMarker, "自动重音峰值打点"));
            notice.set("重音峰值打点完成: 共 " + generated.size() + " 个标记");
        });
        task.setOnFailed(e -> {
            toolbar.setLoading(false);
            notice.set("自动重音打点失败");
        });
        Thread t = new Thread(task, "AutoOnsetMarkThread");
        t.setDaemon(true);
        t.start();
    }

    private void clearAllMarkers() {
        if (markers.isEmpty()) {
            return;
        }
        history.execute(new MarkerCommands.ReplaceMarkersCommand(
                markers, List.of(), viewport::setSelectedMarker, "清空全部标记"));
        notice.set("已清空全部标记点 (Ctrl+Z 可撤销)");
    }

    private void exportFile(boolean json) {
        AudioData audio = player.getAudio();
        if (audio == null && markers.isEmpty()) {
            notice.set("没有可导出的标记数据");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(json ? "导出 JSON 标记" : "导出 LRC 时间戳");
        String baseName = stripExtension(audio != null ? audio.fileName() : "markers");
        chooser.setInitialFileName(baseName + (json ? ".json" : ".lrc"));
        chooser.getExtensionFilters().add(json
                ? new FileChooser.ExtensionFilter("JSON 文件", "*.json")
                : new FileChooser.ExtensionFilter("LRC 歌词时间戳", "*.lrc"));

        if (audio != null) {
            File parent = new File(audio.filePath()).getParentFile();
            if (parent != null && parent.isDirectory()) {
                chooser.setInitialDirectory(parent);
            }
        }
        File outFile = chooser.showSaveDialog(getScene().getWindow());
        if (outFile == null) {
            return;
        }
        try {
            String content = json
                    ? ExportService.toJson(audio, beatGrid, markers)
                    : ExportService.toLrc(audio, markers);
            Files.writeString(outFile.toPath(), content, StandardCharsets.UTF_8);
            notice.set("已导出: " + outFile.getName());
        } catch (IOException ex) {
            notice.set("导出失败: " + ex.getMessage());
        }
    }

    private record LoadedTrack(AudioData audio, BpmDetector.Result bpm) {
    }

    private void loadAudioFile(File file) {
        player.pause();
        toolbar.setLoading(true);
        notice.set("正在解码并分析节拍 " + file.getName() + " ...");

        Task<LoadedTrack> task = new Task<>() {
            @Override
            protected LoadedTrack call() throws Exception {
                AudioData data = AudioDecoder.decode(file);
                BpmDetector.Result bpm = BpmDetector.detect(data);
                return new LoadedTrack(data, bpm);
            }
        };

        task.setOnSucceeded(e -> {
            LoadedTrack loaded = task.getValue();
            AudioData data = loaded.audio();
            BpmDetector.Result bpm = loaded.bpm();
            toolbar.setLoading(false);
            player.load(data);
            markers.clear();
            markerSequence = 1;
            history.clear();
            if (bpm.detected()) {
                beatGrid.setBpm(bpm.bpm());
                beatGrid.setOffsetSeconds(bpm.offsetSeconds());
                toolbar.setBpmText(beatGrid.bpm());
                notice.set("已自动识别 BPM: " + formatBpm(beatGrid.bpm()));
            } else {
                notice.set("");
            }
            fileName.set(data.fileName());
            laneMessage.set("");
            viewport.setAudio(data);
            transport.setTrackInfo(data.durationSeconds(), data.sampleRate(), data.channels());
            transport.setPlaying(false);
        });

        task.setOnFailed(e -> {
            toolbar.setLoading(false);
            Throwable ex = task.getException();
            String msg = ex != null && ex.getMessage() != null ? ex.getMessage() : "解码失败";
            notice.set("无法加载音频: " + msg);
        });

        Thread loader = new Thread(task, "AudioDecodeThread");
        loader.setDaemon(true);
        loader.start();
    }

    private void detectCurrentTrackBpm() {
        AudioData data = player.getAudio();
        if (data == null) {
            notice.set("请先打开音频再检测 BPM");
            return;
        }
        toolbar.setLoading(true);
        notice.set("正在自动分析 BPM ...");
        Task<BpmDetector.Result> task = new Task<>() {
            @Override
            protected BpmDetector.Result call() {
                return BpmDetector.detect(data);
            }
        };
        task.setOnSucceeded(e -> {
            toolbar.setLoading(false);
            BpmDetector.Result bpm = task.getValue();
            if (bpm.detected()) {
                beatGrid.setBpm(bpm.bpm());
                beatGrid.setOffsetSeconds(bpm.offsetSeconds());
                toolbar.setBpmText(beatGrid.bpm());
                viewport.repaintAll();
                notice.set("已自动识别 BPM: " + formatBpm(beatGrid.bpm()));
            } else {
                notice.set("未检测到明显节拍，保留当前 BPM: " + formatBpm(beatGrid.bpm()));
            }
        });
        task.setOnFailed(e -> {
            toolbar.setLoading(false);
            notice.set("BPM 分析失败");
        });
        Thread analyzer = new Thread(task, "BpmDetectThread");
        analyzer.setDaemon(true);
        analyzer.start();
    }

    private void togglePlayPause() {
        if (player.getAudio() == null) {
            notice.set("没有可播放的音频");
            return;
        }
        try {
            notice.set("");
            player.togglePlayPause();
            transport.setPlaying(player.isPlaying());
        } catch (LineUnavailableException ex) {
            notice.set("音频输出设备不可用: " + ex.getMessage());
        }
    }

    private void seekTo(double seconds) {
        if (player.getAudio() == null) {
            return;
        }
        try {
            player.seek(seconds);
            double actual = player.getCurrentTimeSeconds();
            transport.syncTime(actual);
            viewport.updateFrame(actual, player.isPlaying(), 1.0 / 60.0);
        } catch (LineUnavailableException ex) {
            notice.set("Seek 失败: " + ex.getMessage());
        }
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String formatBpm(double bpm) {
        if (Math.abs(bpm - Math.rint(bpm)) < 1e-4) {
            return Integer.toString((int) Math.rint(bpm));
        }
        return String.format("%.1f", bpm);
    }
}


