package dev.serazon.audioanalyser;

import atlantafx.base.theme.PrimerDark;
import dev.serazon.audioanalyser.ui.MainView;
import dev.serazon.audioanalyser.ui.Palette;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class AudioAnalyserApp extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        Application.setUserAgentStylesheet(new PrimerDark().getUserAgentStylesheet());

        MainView root = new MainView();
        Scene scene = new Scene(root, 1320, 780);
        scene.setFill(Palette.BG_ROOT);
        var css = AudioAnalyserApp.class.getResource("ui/workstation.css");
        if (css == null) {
            throw new IllegalStateException("Missing workstation.css on the classpath");
        }
        scene.getStylesheets().add(css.toExternalForm());

        stage.setTitle("AudioAnalyser");
        stage.setMinWidth(1080);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> root.dispose());
        stage.show();
    }
}
