package dev.serazon.audioanalyser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.serazon.audioanalyser.command.CommandHistory;
import dev.serazon.audioanalyser.command.MarkerCommands;
import dev.serazon.audioanalyser.model.AudioData;
import dev.serazon.audioanalyser.model.BeatGrid;
import dev.serazon.audioanalyser.model.ExportService;
import dev.serazon.audioanalyser.model.Marker;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarkerCommandAndExportTest {

    @Test
    void commandHistoryUndoRedoWorksForAddMoveRenameAndRemove() {
        List<Marker> markers = new ArrayList<>();
        CommandHistory history = new CommandHistory(() -> {});

        Marker m1 = new Marker("id-1", 1.250, "Verse 1");
        history.execute(new MarkerCommands.AddMarkerCommand(markers, m1, null));
        assertEquals(1, markers.size());
        assertTrue(history.canUndo());
        assertFalse(history.canRedo());

        history.execute(new MarkerCommands.MoveMarkerCommand(markers, m1, 1.250, 2.500, null));
        assertEquals(2.500, m1.timestampSeconds(), 1e-6);

        history.execute(new MarkerCommands.RenameMarkerCommand(m1, "Verse 1", "Chorus \"A\"", null));
        assertEquals("Chorus \"A\"", m1.label());

        history.undo();
        assertEquals("Verse 1", m1.label());

        history.undo();
        assertEquals(1.250, m1.timestampSeconds(), 1e-6);

        history.undo();
        assertTrue(markers.isEmpty());
        assertFalse(history.canUndo());
        assertTrue(history.canRedo());

        history.redo();
        history.redo();
        history.redo();
        assertEquals(1, markers.size());
        assertEquals(2.500, m1.timestampSeconds(), 1e-6);
        assertEquals("Chorus \"A\"", m1.label());

        history.execute(new MarkerCommands.RemoveMarkerCommand(markers, m1, null));
        assertTrue(markers.isEmpty());
        history.undo();
        assertEquals(1, markers.size());
    }

    @Test
    void beatGridSnappingAndJsonLrcExportFormatCorrectly() {
        BeatGrid grid = new BeatGrid();
        grid.setBpm(120.0);
        grid.setSnapEnabled(true);

        assertEquals(0.5, grid.beatIntervalSeconds(), 1e-6);
        assertEquals(1.5, grid.maybeSnap(1.42, 10.0), 1e-6);
        assertEquals(2.0, grid.maybeSnap(1.88, 10.0), 1e-6);

        AudioData audio = new AudioData("demo \"track\".mp3", "demo.mp3", 44100f, 1, new short[44100 * 5]);
        List<Marker> markers = List.of(
                new Marker("m2", 3.25, "Drop"),
                new Marker("m1", 1.50, "Intro \"1\"")
        );

        String json = ExportService.toJson(audio, grid, markers);
        assertTrue(json.contains("\"fileName\": \"demo \\\"track\\\".mp3\""));
        assertTrue(json.contains("\"bpm\": 120.00"));
        assertTrue(json.indexOf("\"Intro \\\"1\\\"\"") < json.indexOf("\"Drop\""));

        String lrc = ExportService.toLrc(audio, markers);
        assertTrue(lrc.contains("[ti:demo \"track\"]"));
        assertTrue(lrc.contains("[00:01.50]Intro \"1\""));
        assertTrue(lrc.contains("[00:03.25]Drop"));
    }
}
