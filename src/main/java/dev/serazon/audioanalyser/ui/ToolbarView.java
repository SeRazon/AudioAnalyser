package dev.serazon.audioanalyser.ui;

import dev.serazon.audioanalyser.command.CommandHistory;
import dev.serazon.audioanalyser.model.BeatGrid;
import dev.serazon.audioanalyser.ui.spectrum.CurveSpectrumRenderer;
import dev.serazon.audioanalyser.ui.spectrum.MirroredSpectrumRenderer;
import dev.serazon.audioanalyser.ui.spectrum.SmoothBarsSpectrumRenderer;
import dev.serazon.audioanalyser.ui.spectrum.SpectrumRenderer;
import java.io.File;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;

final class ToolbarView extends HBox {

    private static final Color ICON_LIGHT = Color.web("#CBD5E1");
    private static final Color ICON_ACCENT = Color.web("#93C5FD");

    private final Button openButton = new Button("打开");
    private final TextField bpmField = new TextField("120");
    private final Button autoBpmButton = new Button("测速");
    private final ToggleButton snapToggle = new ToggleButton("吸附");
    private final ToggleButton markModeToggle = new ToggleButton("打点");
    private final MenuButton autoMarkMenu = new MenuButton("自动打点");
    private final Button undoButton = new Button("撤销");
    private final Button redoButton = new Button("重做");
    private final ComboBox<SpectrumRenderer> spectrumStyleBox = new ComboBox<>();
    private final MenuButton exportMenu = new MenuButton("导出");

    private final Consumer<File> onFileSelected;
    private File lastDirectory;

    ToolbarView(StringProperty fileName,
                BeatGrid beatGrid,
                CommandHistory history,
                Consumer<File> onFileSelected,
                DoubleConsumer onBpmChanged,
                Runnable onAutoDetectBpm,
                Consumer<Boolean> onSnapChanged,
                Consumer<Boolean> onMarkModeChanged,
                Runnable onAddMarkerAtPlayhead,
                Runnable onAutoMarkBeats,
                Runnable onAutoMarkBars,
                Runnable onAutoMarkOnsets,
                Runnable onAutoMarkAndExportJson,
                Runnable onAutoMarkAndExportLrc,
                Runnable onClearMarkers,
                Runnable onResetZoom,
                Consumer<SpectrumRenderer> onSpectrumStyleChanged,
                Runnable onExportJson,
                Runnable onExportLrc) {
        this.onFileSelected = onFileSelected;

        getStyleClass().add("toolbar");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(8);

        Label title = new Label("AudioAnalyser");
        title.getStyleClass().add("app-title");
        keepFullText(title);

        openButton.getStyleClass().add("open-btn");
        openButton.setGraphic(Icons.stroke(Icons.FOLDER_OPEN, 0.85, ICON_ACCENT));
        openButton.setGraphicTextGap(6);
        keepFullText(openButton);
        openButton.setOnAction(e -> triggerOpenDialog());

        Label file = new Label();
        file.getStyleClass().add("file-name");
        file.textProperty().bind(fileName);
        file.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        file.setMinWidth(48);
        file.setMaxWidth(210);
        HBox.setHgrow(file, Priority.SOMETIMES);

        Region spacer = new Region();
        spacer.setMinWidth(6);
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Beat / BPM group
        Label bpmLabel = new Label("BPM");
        bpmLabel.getStyleClass().add("toolbar-label");
        keepFullText(bpmLabel);

        bpmField.setMinWidth(50);
        bpmField.setPrefWidth(50);
        bpmField.setMaxWidth(50);
        bpmField.setTooltip(new Tooltip("节拍速度 (20 - 320 BPM，导入音频时自动识别，可手动微调)"));
        bpmField.setOnAction(e -> {
            applyBpm(beatGrid, onBpmChanged);
            requestFocus();
        });
        bpmField.focusedProperty().addListener((obs, oldV, newV) -> {
            if (!newV) {
                applyBpm(beatGrid, onBpmChanged);
            }
        });

        autoBpmButton.setGraphic(Icons.stroke(Icons.PULSE_BPM, 0.85, ICON_LIGHT));
        autoBpmButton.setGraphicTextGap(5);
        keepFullText(autoBpmButton);
        autoBpmButton.setTooltip(new Tooltip("重新自动识别当前音频 BPM 与节拍起点"));
        autoBpmButton.setOnAction(e -> onAutoDetectBpm.run());

        snapToggle.getStyleClass().add("tool-toggle");
        snapToggle.setGraphic(Icons.stroke(Icons.MAGNET, 0.82, ICON_LIGHT));
        snapToggle.setGraphicTextGap(5);
        keepFullText(snapToggle);
        snapToggle.setTooltip(new Tooltip("开启后标记点自动吸附到节拍网格 (拖拽时按住 Alt 可临时忽略)"));
        snapToggle.selectedProperty().addListener((obs, o, n) -> {
            snapToggle.setGraphic(Icons.stroke(Icons.MAGNET, 0.82, n ? ICON_ACCENT : ICON_LIGHT));
            onSnapChanged.accept(n);
        });

        HBox beatGroup = group(bpmLabel, bpmField, autoBpmButton, snapToggle);

        // Marker / Navigation group
        markModeToggle.getStyleClass().add("tool-toggle");
        markModeToggle.setGraphic(Icons.stroke(Icons.CROSSHAIR, 0.82, ICON_LIGHT));
        markModeToggle.setGraphicTextGap(5);
        keepFullText(markModeToggle);
        markModeToggle.setTooltip(new Tooltip("开启后点击波形直接添加标记点 (快捷键 M 在当前游标打点)"));
        markModeToggle.selectedProperty().addListener((obs, o, n) -> {
            markModeToggle.setGraphic(Icons.stroke(Icons.CROSSHAIR, 0.82, n ? ICON_ACCENT : ICON_LIGHT));
            onMarkModeChanged.accept(n);
        });

        Button markHere = new Button("+标记");
        markHere.setGraphic(Icons.stroke(Icons.PIN_MARK, 0.82, ICON_LIGHT));
        markHere.setGraphicTextGap(4);
        keepFullText(markHere);
        markHere.setTooltip(new Tooltip("在当前播放游标处打点 (M)"));
        markHere.setOnAction(e -> onAddMarkerAtPlayhead.run());

        autoMarkMenu.setGraphic(Icons.stroke(Icons.SPARK_AUTO, 0.82, ICON_ACCENT));
        autoMarkMenu.setGraphicTextGap(4);
        keepFullText(autoMarkMenu);
        autoMarkMenu.setTooltip(new Tooltip("按 BPM 节拍或音频起音自动生成全曲标记点（支持 Ctrl+Z 撤销）"));
        MenuItem beatMarkItem = new MenuItem("按 BPM 节拍自动打点 (每拍)");
        beatMarkItem.setOnAction(e -> onAutoMarkBeats.run());
        MenuItem barMarkItem = new MenuItem("按 BPM 小节自动打点 (每 4 拍)");
        barMarkItem.setOnAction(e -> onAutoMarkBars.run());
        MenuItem onsetMarkItem = new MenuItem("按音频重音峰值自动打点");
        onsetMarkItem.setOnAction(e -> onAutoMarkOnsets.run());
        MenuItem autoJsonItem = new MenuItem("一键节拍打点并导出 JSON");
        autoJsonItem.setOnAction(e -> onAutoMarkAndExportJson.run());
        MenuItem autoLrcItem = new MenuItem("一键节拍打点并导出 LRC");
        autoLrcItem.setOnAction(e -> onAutoMarkAndExportLrc.run());
        MenuItem clearMarksItem = new MenuItem("清空全部标记点");
        clearMarksItem.setOnAction(e -> onClearMarkers.run());
        autoMarkMenu.getItems().addAll(
                beatMarkItem,
                barMarkItem,
                onsetMarkItem,
                new javafx.scene.control.SeparatorMenuItem(),
                autoJsonItem,
                autoLrcItem,
                new javafx.scene.control.SeparatorMenuItem(),
                clearMarksItem
        );

        Button resetZoom = new Button("全览");
        resetZoom.setGraphic(Icons.stroke(Icons.FIT_ZOOM, 0.80, ICON_LIGHT));
        resetZoom.setGraphicTextGap(4);
        keepFullText(resetZoom);
        resetZoom.setTooltip(new Tooltip("重置时间轴缩放至全曲"));
        resetZoom.setOnAction(e -> onResetZoom.run());

        HBox editGroup = group(markModeToggle, markHere, autoMarkMenu, resetZoom);

        // Undo / Redo group
        undoButton.setGraphic(Icons.stroke(Icons.UNDO_CLEAN, 0.82, ICON_LIGHT));
        undoButton.setGraphicTextGap(4);
        keepFullText(undoButton);
        undoButton.setTooltip(new Tooltip("撤销 (Ctrl+Z)"));
        undoButton.disableProperty().bind(history.canUndoProperty().not());
        undoButton.setOnAction(e -> history.undo());

        redoButton.setGraphic(Icons.stroke(Icons.REDO_CLEAN, 0.82, ICON_LIGHT));
        redoButton.setGraphicTextGap(4);
        keepFullText(redoButton);
        redoButton.setTooltip(new Tooltip("重做 (Ctrl+Y)"));
        redoButton.disableProperty().bind(history.canRedoProperty().not());
        redoButton.setOnAction(e -> history.redo());

        HBox historyGroup = group(undoButton, redoButton);

        // Spectrum & Export group
        List<SpectrumRenderer> renderers = List.of(
                new SmoothBarsSpectrumRenderer(),
                new MirroredSpectrumRenderer(),
                new CurveSpectrumRenderer()
        );
        spectrumStyleBox.getItems().addAll(renderers);
        spectrumStyleBox.getSelectionModel().selectFirst();
        spectrumStyleBox.setMinWidth(104);
        spectrumStyleBox.setPrefWidth(104);
        spectrumStyleBox.setTooltip(new Tooltip("频谱可视化风格"));
        spectrumStyleBox.valueProperty().addListener((obs, oldR, newR) -> {
            if (newR != null) {
                onSpectrumStyleChanged.accept(newR);
            }
        });

        exportMenu.setGraphic(Icons.stroke(Icons.EXPORT, 0.82, ICON_LIGHT));
        exportMenu.setGraphicTextGap(5);
        keepFullText(exportMenu);
        MenuItem jsonItem = new MenuItem("导出 JSON (.json)");
        jsonItem.setOnAction(e -> onExportJson.run());
        MenuItem lrcItem = new MenuItem("导出 LRC 歌词时间戳 (.lrc)");
        lrcItem.setOnAction(e -> onExportLrc.run());
        exportMenu.getItems().addAll(jsonItem, lrcItem);

        HBox outputGroup = group(spectrumStyleBox, exportMenu);

        getChildren().addAll(
                mark(), title, openButton, file, spacer,
                beatGroup, editGroup, historyGroup, outputGroup
        );
    }

    void triggerOpenDialog() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("打开音频");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("音频文件 (WAV / MP3)", "*.wav", "*.mp3"));
        if (lastDirectory != null && lastDirectory.isDirectory()) {
            chooser.setInitialDirectory(lastDirectory);
        } else {
            String home = System.getProperty("user.home");
            if (home != null) {
                File dir = new File(home);
                if (dir.isDirectory()) {
                    chooser.setInitialDirectory(dir);
                }
            }
        }
        File file = chooser.showOpenDialog(openButton.getScene().getWindow());
        if (file == null) {
            return;
        }
        if (file.getParentFile() != null) {
            lastDirectory = file.getParentFile();
        }
        onFileSelected.accept(file);
    }

    void setLoading(boolean loading) {
        openButton.setDisable(loading);
        autoBpmButton.setDisable(loading);
        autoMarkMenu.setDisable(loading);
    }

    void setBpmText(double bpm) {
        if (Math.abs(bpm - Math.rint(bpm)) < 1e-4) {
            bpmField.setText(Integer.toString((int) Math.rint(bpm)));
        } else {
            bpmField.setText(String.format("%.1f", bpm));
        }
    }

    private void applyBpm(BeatGrid beatGrid, DoubleConsumer onBpmChanged) {
        try {
            double parsed = Double.parseDouble(bpmField.getText().trim());
            beatGrid.setBpm(parsed);
            onBpmChanged.accept(beatGrid.bpm());
        } catch (NumberFormatException ignored) {
        }
        setBpmText(beatGrid.bpm());
    }

    private static HBox group(Node... nodes) {
        HBox box = new HBox(3, nodes);
        box.getStyleClass().add("toolbar-group");
        box.setAlignment(Pos.CENTER_LEFT);
        box.setMinWidth(Region.USE_PREF_SIZE);
        return box;
    }

    private static void keepFullText(Control control) {
        control.setMinWidth(Region.USE_PREF_SIZE);
    }

    /** Three clean vertical accent bars serving as the minimal brand mark. */
    private static Region mark() {
        HBox bars = new HBox(2);
        bars.setAlignment(Pos.CENTER);
        bars.setMinWidth(16);
        bars.setPrefWidth(16);
        double[] heights = {7, 13, 9};
        for (double height : heights) {
            Region bar = new Region();
            bar.setMinSize(2, height);
            bar.setPrefSize(2, height);
            bar.setMaxSize(2, height);
            bar.setBackground(javafx.scene.layout.Background.fill(Palette.ACCENT));
            bars.getChildren().add(bar);
        }
        return bars;
    }
}




