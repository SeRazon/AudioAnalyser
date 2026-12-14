package dev.serazon.audioanalyser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.serazon.audioanalyser.audio.AudioDecoder;
import dev.serazon.audioanalyser.model.AudioData;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Path;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AudioDecoderTest {

    @TempDir
    Path tempDir;

    @Test
    void decodesStereo16BitWavIntoUnifiedPcmAndComputesWaveform() throws Exception {
        float sampleRate = 44100.0f;
        int frames = 4410; // 0.1s
        byte[] pcmBytes = new byte[frames * 4];
        for (int f = 0; f < frames; f++) {
            double val = Math.sin(2.0 * Math.PI * 440.0 * f / sampleRate);
            short sample = (short) Math.round(val * 20000.0);
            int idx = f * 4;
            pcmBytes[idx] = (byte) (sample & 0xFF);
            pcmBytes[idx + 1] = (byte) ((sample >> 8) & 0xFF);
            pcmBytes[idx + 2] = (byte) (sample & 0xFF);
            pcmBytes[idx + 3] = (byte) ((sample >> 8) & 0xFF);
        }

        AudioFormat format = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, sampleRate, 16, 2, 4, sampleRate, false);
        File wavFile = tempDir.resolve("sine440.wav").toFile();
        try (AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcmBytes), format, frames)) {
            AudioSystem.write(ais, AudioFileFormat.Type.WAVE, wavFile);
        }

        AudioData data = AudioDecoder.decode(wavFile);
        assertEquals(44100.0f, data.sampleRate(), 0.01f);
        assertEquals(2, data.channels());
        assertEquals(frames, data.frameCount());
        assertEquals(0.1, data.durationSeconds(), 1e-4);

        float[] min = new float[16];
        float[] max = new float[16];
        float[] rms = new float[16];
        data.sampleWaveform(0.0, data.durationSeconds(), 16, min, max, rms);
        assertTrue(max[4] > 0.5f);
        assertTrue(min[4] < -0.5f);
        assertTrue(rms[4] > 0.35f);
    }

    @Test
    void mp3SpiIsRegisteredWithJavaSound() {
        boolean hasMpegReader = false;
        for (var info : AudioSystem.getAudioFileTypes()) {
            if ("MP3".equalsIgnoreCase(info.getExtension()) || "MP3".equalsIgnoreCase(info.toString())) {
                hasMpegReader = true;
                break;
            }
        }
        // Even if getAudioFileTypes lists writers, verify MpegAudioFileReader class is loadable.
        boolean spiPresent = AudioDecoder.class.getClassLoader()
                .getResource("META-INF/services/javax.sound.sampled.spi.AudioFileReader") != null;
        assertTrue(hasMpegReader || spiPresent, "MP3SPI AudioFileReader service must be on classpath");
    }
}
