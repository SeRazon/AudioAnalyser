package dev.serazon.audioanalyser.dsp;

import dev.serazon.audioanalyser.model.AudioData;
import dev.serazon.audioanalyser.model.BeatGrid;
import dev.serazon.audioanalyser.model.Marker;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates timeline markers automatically either from the active BPM beat grid
 * or via full-track spectral-flux onset peak picking.
 */
public final class AutoMarker {

    private static final int FFT_SIZE = 1024;
    private static final int HOP_SIZE = 512;

    private AutoMarker() {
    }

    /**
     * Generates markers aligned to the BPM beat grid across the active audio span.
     *
     * @param everyNBeats step in beats (1 = every beat, 4 = every bar in 4/4)
     */
    public static List<Marker> generateBeatMarkers(AudioData audio, BeatGrid beatGrid, int everyNBeats) {
        List<Marker> result = new ArrayList<>();
        if (audio == null || audio.durationSeconds() <= 0.05) {
            return result;
        }
        int stepBeats = Math.max(1, everyNBeats);
        double beatSec = beatGrid.beatIntervalSeconds();
        double offset = beatGrid.offsetSeconds();
        double duration = audio.durationSeconds();

        double[] activeBounds = findActiveTimeBounds(audio);
        double activeStart = Math.max(0.0, activeBounds[0] - beatSec * 0.25);
        double activeEnd = Math.min(duration, activeBounds[1] + beatSec * 0.25);

        long firstBeatIndex = (long) Math.ceil((activeStart - offset) / beatSec - 1e-6);
        if (firstBeatIndex < 0) {
            firstBeatIndex = 0;
        }
        // Align start to stepBeats boundary for bar markers.
        if (stepBeats > 1 && firstBeatIndex % stepBeats != 0) {
            firstBeatIndex += stepBeats - (firstBeatIndex % stepBeats);
        }

        int count = 0;
        for (long idx = firstBeatIndex; ; idx += stepBeats) {
            double t = offset + idx * beatSec;
            if (t > activeEnd + 1e-6 || t > duration) {
                break;
            }
            if (t < 0.0) {
                continue;
            }
            count++;
            long bar = (idx / 4) + 1;
            long beatInBar = (idx % 4) + 1;
            String label = stepBeats >= 4 ? "Bar " + bar : "B" + bar + "." + beatInBar;
            result.add(new Marker(t, label));
            if (count >= 4000) {
                break;
            }
        }
        return result;
    }

    /**
     * Detects transient/onset peaks over the full track using log-compressed
     * spectral flux and adaptive local thresholding.
     */
    public static List<Marker> generateOnsetMarkers(AudioData audio, BeatGrid beatGrid, double minIntervalSec) {
        List<Marker> result = new ArrayList<>();
        if (audio == null || audio.frameCount() < FFT_SIZE * 2L) {
            return result;
        }

        float sampleRate = audio.sampleRate();
        long totalFrames = audio.frameCount();
        int envCount = (int) ((totalFrames - FFT_SIZE) / HOP_SIZE) + 1;
        if (envCount < 8) {
            return result;
        }

        CooleyTukeyFft fft = new CooleyTukeyFft(FFT_SIZE);
        double[] window = new double[FFT_SIZE];
        double[] real = new double[FFT_SIZE];
        double[] imag = new double[FFT_SIZE];
        double[] mag = new double[FFT_SIZE / 2 + 1];

        int maxBin = Math.min(mag.length - 1, (int) Math.ceil(6000.0 * FFT_SIZE / sampleRate));
        int bassEndBin = Math.max(2, Math.min(maxBin, (int) Math.ceil(250.0 * FFT_SIZE / sampleRate)));
        double[] prevLogMag = new double[maxBin + 1];
        double[] flux = new double[envCount];

        for (int t = 0; t < envCount; t++) {
            long frameStart = (long) t * HOP_SIZE;
            for (int i = 0; i < FFT_SIZE; i++) {
                window[i] = audio.monoSampleAtFrame(frameStart + i);
            }
            fft.forwardWindowedMagnitude(window, real, imag, mag);

            double sumFlux = 0.0;
            for (int k = 1; k <= maxBin; k++) {
                double logM = Math.log1p(12.0 * mag[k]);
                double diff = logM - prevLogMag[k];
                if (diff > 0.0) {
                    double weight = (k <= bassEndBin) ? 1.5 : 1.0;
                    sumFlux += weight * diff;
                }
                prevLogMag[k] = logM;
            }
            flux[t] = (t == 0) ? 0.0 : sumFlux;
        }

        double globalPeak = 0.0;
        for (double v : flux) {
            if (v > globalPeak) {
                globalPeak = v;
            }
        }
        if (globalPeak <= 1e-6) {
            return result;
        }

        double minPeakFloor = globalPeak * 0.14;
        int halfWin = 12;
        double envRate = sampleRate / (double) HOP_SIZE;
        double minGap = Math.max(0.08, minIntervalSec);
        double lastTime = -minGap;
        double duration = audio.durationSeconds();

        int seq = 1;
        for (int t = 1; t < envCount - 1; t++) {
            double v = flux[t];
            if (v < minPeakFloor || v < flux[t - 1] || v < flux[t + 1]) {
                continue;
            }

            int lo = Math.max(0, t - halfWin);
            int hi = Math.min(envCount, t + halfWin + 1);
            double sum = 0.0;
            for (int i = lo; i < hi; i++) {
                sum += flux[i];
            }
            double localMean = sum / (hi - lo);
            double var = 0.0;
            for (int i = lo; i < hi; i++) {
                double d = flux[i] - localMean;
                var += d * d;
            }
            double localStd = Math.sqrt(var / (hi - lo));
            double threshold = Math.max(minPeakFloor, localMean + 1.15 * localStd);

            if (v >= threshold) {
                double timeSec = (t * (double) HOP_SIZE + FFT_SIZE * 0.5) / sampleRate;
                if (beatGrid != null && beatGrid.isSnapEnabled()) {
                    timeSec = beatGrid.maybeSnap(timeSec, duration);
                }
                if (timeSec - lastTime >= minGap && timeSec <= duration) {
                    result.add(new Marker(timeSec, "P" + seq++));
                    lastTime = timeSec;
                }
            }
        }
        return result;
    }

    private static double[] findActiveTimeBounds(AudioData audio) {
        long total = audio.frameCount();
        float sr = audio.sampleRate();
        long first = 0;
        long last = Math.max(0, total - 1);
        int step = 256;

        for (long f = 0; f < total; f += step) {
            if (Math.abs(audio.monoSampleAtFrame(f)) > 0.005f) {
                first = f;
                break;
            }
        }
        for (long f = total - 1; f >= first; f -= step) {
            if (Math.abs(audio.monoSampleAtFrame(f)) > 0.005f) {
                last = f;
                break;
            }
        }
        return new double[] {first / (double) sr, last / (double) sr};
    }
}
