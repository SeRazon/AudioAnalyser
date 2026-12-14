package dev.serazon.audioanalyser.dsp;

import dev.serazon.audioanalyser.model.AudioData;

/**
 * Automatic tempo (BPM) and beat-phase detector using log-compressed spectral
 * flux onset detection and harmonic-comb autocorrelation.
 */
public final class BpmDetector {

    public record Result(double bpm, double offsetSeconds, boolean detected) {
    }

    private static final int FFT_SIZE = 1024;
    private static final int HOP_SIZE = 512;
    private static final double MIN_BPM = 65.0;
    private static final double MAX_BPM = 185.0;
    private static final double MAX_ANALYSIS_SECONDS = 75.0;

    private BpmDetector() {
    }

    public static Result detect(AudioData audio) {
        if (audio == null || audio.durationSeconds() < 1.5) {
            return new Result(120.0, 0.0, false);
        }

        float sampleRate = audio.sampleRate();
        long totalFrames = audio.frameCount();
        long firstActiveFrame = findFirstActiveFrame(audio, totalFrames);
        long maxAnalyzeFrames = Math.round(MAX_ANALYSIS_SECONDS * sampleRate);
        long endFrame = Math.min(totalFrames, firstActiveFrame + maxAnalyzeFrames);
        if (endFrame - firstActiveFrame < FFT_SIZE * 8L) {
            return new Result(120.0, 0.0, false);
        }

        int envCount = (int) ((endFrame - firstActiveFrame - FFT_SIZE) / HOP_SIZE) + 1;
        if (envCount < 32) {
            return new Result(120.0, 0.0, false);
        }

        CooleyTukeyFft fft = new CooleyTukeyFft(FFT_SIZE);
        double[] window = new double[FFT_SIZE];
        double[] real = new double[FFT_SIZE];
        double[] imag = new double[FFT_SIZE];
        double[] mag = new double[FFT_SIZE / 2 + 1];

        int maxBin = Math.min(mag.length - 1, (int) Math.ceil(5000.0 * FFT_SIZE / sampleRate));
        int bassEndBin = Math.max(2, Math.min(maxBin, (int) Math.ceil(250.0 * FFT_SIZE / sampleRate)));
        double[] prevLogMag = new double[maxBin + 1];
        double[] flux = new double[envCount];

        for (int t = 0; t < envCount; t++) {
            long frameStart = firstActiveFrame + (long) t * HOP_SIZE;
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

        double[] onset = subtractMovingAverage(flux, 10);
        double energySum = 0.0;
        for (double v : onset) {
            energySum += v;
        }
        if (energySum <= 1e-6) {
            return new Result(120.0, 0.0, false);
        }

        double envRate = sampleRate / (double) HOP_SIZE;
        int minLag = Math.max(2, (int) Math.floor((60.0 / 260.0) * envRate));
        int maxLag = Math.min(envCount / 2, (int) Math.ceil((60.0 / 32.0) * envRate));
        if (maxLag <= minLag + 2) {
            return new Result(120.0, 0.0, false);
        }

        double[] acf = computeAutocorrelation(onset, maxLag);

        double bestBpm = 120.0;
        double bestScore = -1.0;
        for (double bpm = MIN_BPM; bpm <= MAX_BPM + 1e-6; bpm += 0.5) {
            double score = scoreBpmCandidate(acf, maxLag, envRate, bpm);
            if (score > bestScore) {
                bestScore = score;
                bestBpm = bpm;
            }
        }

        // Fine refinement in 0.1 BPM steps around the winning tempo peak.
        double coarseBest = bestBpm;
        for (double bpm = Math.max(MIN_BPM, coarseBest - 1.5);
             bpm <= Math.min(MAX_BPM, coarseBest + 1.5);
             bpm += 0.1) {
            double score = scoreBpmCandidate(acf, maxLag, envRate, bpm);
            if (score > bestScore) {
                bestScore = score;
                bestBpm = bpm;
            }
        }

        double roundedBpm = Math.round(bestBpm * 10.0) / 10.0;
        double startTimeSec = (firstActiveFrame + FFT_SIZE * 0.5) / sampleRate;
        double offsetSeconds = estimatePhaseOffset(onset, envRate, startTimeSec, roundedBpm);
        return new Result(roundedBpm, offsetSeconds, bestScore > 0.02);
    }

    private static long findFirstActiveFrame(AudioData audio, long totalFrames) {
        long limit = Math.min(totalFrames, Math.round(audio.sampleRate() * 15.0));
        for (long f = 0; f < limit; f += 256) {
            if (Math.abs(audio.monoSampleAtFrame(f)) > 0.005f) {
                return Math.max(0L, f - 256);
            }
        }
        return 0L;
    }

    private static double[] subtractMovingAverage(double[] input, int halfWin) {
        int n = input.length;
        double[] out = new double[n];
        double[] prefix = new double[n + 1];
        for (int i = 0; i < n; i++) {
            prefix[i + 1] = prefix[i] + input[i];
        }
        for (int i = 0; i < n; i++) {
            int lo = Math.max(0, i - halfWin);
            int hi = Math.min(n, i + halfWin + 1);
            double mean = (prefix[hi] - prefix[lo]) / (hi - lo);
            out[i] = Math.max(0.0, input[i] - mean);
        }
        return out;
    }

    private static double[] computeAutocorrelation(double[] x, int maxLag) {
        int n = x.length;
        double[] acf = new double[maxLag + 1];
        double norm0 = 0.0;
        for (double v : x) {
            norm0 += v * v;
        }
        if (norm0 <= 1e-9) {
            return acf;
        }
        acf[0] = 1.0;
        for (int lag = 1; lag <= maxLag; lag++) {
            double sum = 0.0;
            int count = n - lag;
            for (int i = 0; i < count; i++) {
                sum += x[i] * x[i + lag];
            }
            // Mild lag normalization compensates for shorter overlap at larger lags.
            acf[lag] = (sum / norm0) * ((double) n / count);
        }
        return acf;
    }

    private static double scoreBpmCandidate(double[] acf, int maxLag, double envRate, double bpm) {
        double lag = (60.0 / bpm) * envRate;
        double s1 = interpolateAcf(acf, maxLag, lag);
        double s2 = interpolateAcf(acf, maxLag, lag * 2.0);
        double sHalf = interpolateAcf(acf, maxLag, lag * 0.5);
        double comb = s1 + 0.45 * s2 + 0.25 * sHalf;

        double logRatio = Math.log(bpm / 120.0) / Math.log(2.0);
        double prior = Math.exp(-0.5 * (logRatio / 0.70) * (logRatio / 0.70));
        return comb * prior;
    }

    private static double interpolateAcf(double[] acf, int maxLag, double exactLag) {
        if (exactLag < 1.0 || exactLag >= maxLag) {
            return 0.0;
        }
        int k0 = (int) Math.floor(exactLag);
        int k1 = Math.min(maxLag, k0 + 1);
        double frac = exactLag - k0;
        return acf[k0] * (1.0 - frac) + acf[k1] * frac;
    }

    private static double estimatePhaseOffset(double[] onset, double envRate, double startTimeSec, double bpm) {
        double beatSec = 60.0 / bpm;
        int bins = 64;
        double[] phaseEnergy = new double[bins];

        for (int t = 0; t < onset.length; t++) {
            double w = onset[t];
            if (w <= 0.0) {
                continue;
            }
            double timeSec = startTimeSec + (t / envRate);
            double phase = (timeSec % beatSec) / beatSec;
            if (phase < 0.0) {
                phase += 1.0;
            }
            int centerBin = ((int) Math.round(phase * bins)) % bins;
            phaseEnergy[centerBin] += w;
            phaseEnergy[(centerBin + 1) % bins] += w * 0.5;
            phaseEnergy[(centerBin - 1 + bins) % bins] += w * 0.5;
        }

        int bestBin = 0;
        for (int b = 1; b < bins; b++) {
            if (phaseEnergy[b] > phaseEnergy[bestBin]) {
                bestBin = b;
            }
        }
        double offset = (bestBin / (double) bins) * beatSec;
        return Math.round(offset * 1000.0) / 1000.0;
    }
}
