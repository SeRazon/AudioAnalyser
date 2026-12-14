package dev.serazon.audioanalyser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.serazon.audioanalyser.dsp.BpmDetector;
import dev.serazon.audioanalyser.model.AudioData;
import org.junit.jupiter.api.Test;

class BpmDetectorTest {

    @Test
    void detectsTempoAndPhaseOnSynthetic128BpmBeatTrack() {
        float sampleRate = 44100.0f;
        double targetBpm = 128.0;
        double beatSec = 60.0 / targetBpm;
        double offsetSec = 0.12;
        double durationSec = 12.0;

        int frames = (int) (sampleRate * durationSec);
        short[] pcm = new short[frames];

        for (double t = offsetSec; t < durationSec - 0.1; t += beatSec) {
            int start = (int) Math.round(t * sampleRate);
            int pulseLen = (int) (0.08 * sampleRate);
            for (int i = 0; i < pulseLen && start + i < frames; i++) {
                double env = Math.exp(-i / (0.018 * sampleRate));
                double kick = Math.sin(2.0 * Math.PI * (120.0 - 60.0 * i / pulseLen) * i / sampleRate);
                pcm[start + i] = (short) Math.round(env * kick * 28000.0);
            }
        }

        AudioData track = new AudioData("kick128.wav", "kick128.wav", sampleRate, 1, pcm);
        BpmDetector.Result result = BpmDetector.detect(track);

        assertTrue(result.detected());
        assertEquals(targetBpm, result.bpm(), 0.8);
        assertEquals(offsetSec, result.offsetSeconds(), 0.03);
    }

    @Test
    void detectsTempoOnSynthetic96BpmBeatTrack() {
        float sampleRate = 44100.0f;
        double targetBpm = 96.0;
        double beatSec = 60.0 / targetBpm;
        double durationSec = 14.0;

        int frames = (int) (sampleRate * durationSec);
        short[] pcm = new short[frames];

        for (double t = 0.05; t < durationSec - 0.1; t += beatSec) {
            int start = (int) Math.round(t * sampleRate);
            int pulseLen = (int) (0.07 * sampleRate);
            for (int i = 0; i < pulseLen && start + i < frames; i++) {
                double env = Math.exp(-i / (0.015 * sampleRate));
                double hit = Math.sin(2.0 * Math.PI * 100.0 * i / sampleRate);
                pcm[start + i] = (short) Math.round(env * hit * 27000.0);
            }
        }

        AudioData track = new AudioData("kick96.wav", "kick96.wav", sampleRate, 1, pcm);
        BpmDetector.Result result = BpmDetector.detect(track);

        assertTrue(result.detected());
        assertEquals(targetBpm, result.bpm(), 0.8);
    }
}
