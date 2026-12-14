package dev.serazon.audioanalyser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.serazon.audioanalyser.dsp.CooleyTukeyFft;
import dev.serazon.audioanalyser.dsp.SpectrumAnalyzer;
import dev.serazon.audioanalyser.model.AudioData;
import org.junit.jupiter.api.Test;

class SpectrumFftTest {

    @Test
    void cooleyTukeyFftWithHannWindowLocatesSinePeakAccurately() {
        int n = 2048;
        float sampleRate = 44100.0f;
        double targetFreq = 1000.0;
        CooleyTukeyFft fft = new CooleyTukeyFft(n);

        double[] time = new double[n];
        for (int i = 0; i < n; i++) {
            time[i] = Math.sin(2.0 * Math.PI * targetFreq * i / sampleRate);
        }

        double[] real = new double[n];
        double[] imag = new double[n];
        double[] mag = new double[n / 2 + 1];
        fft.forwardWindowedMagnitude(time, real, imag, mag);

        int peakBin = 0;
        double peakVal = -1.0;
        for (int k = 0; k < mag.length; k++) {
            if (mag[k] > peakVal) {
                peakVal = mag[k];
                peakBin = k;
            }
        }

        int expectedBin = (int) Math.round(targetFreq * n / sampleRate);
        assertEquals(expectedBin, peakBin);
        assertTrue(peakVal > 0.75 && peakVal <= 1.05, "Expected compensated peak near 1.0, got " + peakVal);
        assertTrue(mag[peakBin + 10] < 0.01, "Hann window should suppress distant sidelobes");
    }

    @Test
    void spectrumAnalyzerMapsLogBandsAndAppliesGravityPeakHold() {
        float sampleRate = 44100.0f;
        int frames = 8192;
        short[] pcm = new short[frames];
        for (int i = 0; i < frames; i++) {
            pcm[i] = (short) Math.round(Math.sin(2.0 * Math.PI * 1000.0 * i / sampleRate) * 26000.0);
        }
        AudioData tone = new AudioData("tone.wav", "tone.wav", sampleRate, 1, pcm);

        SpectrumAnalyzer analyzer = new SpectrumAnalyzer();
        for (int step = 0; step < 10; step++) {
            analyzer.update(tone, 0.08, true, 0.016);
        }

        float[] levels = analyzer.levels();
        int maxBand = 0;
        for (int i = 1; i < levels.length; i++) {
            if (levels[i] > levels[maxBand]) {
                maxBand = i;
            }
        }

        // 1000 Hz in log[40..20000] across 60 bands lies around band 30..33.
        assertTrue(maxBand >= 28 && maxBand <= 34, "Expected 1kHz peak band near 31, got " + maxBand);
        float peakBeforeSilence = analyzer.peaks()[maxBand];
        assertTrue(peakBeforeSilence > 0.7f);

        // Simulate silence frames: peak hold should wait briefly then fall under gravity.
        for (int step = 0; step < 30; step++) {
            analyzer.update(null, 0.0, true, 0.02);
        }
        assertTrue(analyzer.peaks()[maxBand] < peakBeforeSilence);
        assertTrue(analyzer.peaks()[maxBand] >= analyzer.levels()[maxBand]);
    }
}
