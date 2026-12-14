package dev.serazon.audioanalyser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.serazon.audioanalyser.command.CommandHistory;
import dev.serazon.audioanalyser.command.MarkerCommands;
import dev.serazon.audioanalyser.dsp.AutoMarker;
import dev.serazon.audioanalyser.model.AudioData;
import dev.serazon.audioanalyser.model.BeatGrid;
import dev.serazon.audioanalyser.model.Marker;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AutoMarkerTest {

    @Test
    void generatesBeatBarAndOnsetMarkersWithUndoSupport() {
        float sampleRate = 44100.0f;
        double durationSec = 4.0;
        int frames = (int) (sampleRate * durationSec);
        short[] pcm = new short[frames];

        // 120 BPM hits at 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5s
        for (double t = 0.5; t < 3.6; t += 0.5) {
            int start = (int) Math.round(t * sampleRate);
            int len = (int) (0.06 * sampleRate);
            for (int i = 0; i < len && start + i < frames; i++) {
                double env = Math.exp(-i / (0.015 * sampleRate));
                pcm[start + i] = (short) Math.round(env * Math.sin(2.0 * Math.PI * 110.0 * i / sampleRate) * 28000.0);
            }
        }

        AudioData track = new AudioData("beats.wav", "beats.wav", sampleRate, 1, pcm);
        BeatGrid grid = new BeatGrid();
        grid.setBpm(120.0);
        grid.setOffsetSeconds(0.0);

        List<Marker> beatMarkers = AutoMarker.generateBeatMarkers(track, grid, 1);
        assertTrue(beatMarkers.size() >= 6 && beatMarkers.size() <= 8);
        assertEquals("B1.2", beatMarkers.get(0).label());

        List<Marker> barMarkers = AutoMarker.generateBeatMarkers(track, grid, 4);
        assertFalse(barMarkers.isEmpty());
        assertTrue(barMarkers.get(0).label().startsWith("Bar "));

        List<Marker> onsetMarkers = AutoMarker.generateOnsetMarkers(track, grid, 0.22);
        assertTrue(onsetMarkers.size() >= 5, "Expected onset peaks near each hit, got " + onsetMarkers.size());

        List<Marker> active = new ArrayList<>();
        active.add(new Marker(0.1, "Manual"));
        CommandHistory history = new CommandHistory(() -> {});
        history.execute(new MarkerCommands.ReplaceMarkersCommand(active, beatMarkers, null, "自动打点"));
        assertEquals(beatMarkers.size(), active.size());

        history.undo();
        assertEquals(1, active.size());
        assertEquals("Manual", active.get(0).label());
    }
}
