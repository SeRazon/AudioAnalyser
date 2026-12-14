package dev.serazon.audioanalyser.dsp;

import dev.serazon.audioanalyser.model.AudioData;

/**
 * Computes real-time 2048-point Hann-windowed spectrum mapped to 60 logarithmic
 * frequency bands (40 Hz .. 20 kHz) with smooth decay and gravity peak hold.
 */
public final class SpectrumAnalyzer {

    public static final int FFT_SIZE = 2048;
    public static final int BAND_COUNT = 60;
    public static final double MIN_FREQ = 40.0;
    public static final double MAX_FREQ = 20_000.0;
    private static final double MIN_DB = -74.0;
    private static final double MAX_DB = -2.0;

    private final CooleyTukeyFft fft = new CooleyTukeyFft(FFT_SIZE);
    private final double[] windowSamples = new double[FFT_SIZE];
    private final double[] real = new double[FFT_SIZE];
    private final double[] imag = new double[FFT_SIZE];
    private final double[] fftMag = new double[FFT_SIZE / 2 + 1];

    private final float[] rawTargets = new float[BAND_COUNT];
    private final float[] levels = new float[BAND_COUNT];
    private final float[] peaks = new float[BAND_COUNT];
    private final float[] peakHoldTimer = new float[BAND_COUNT];
    private final float[] peakVelocity = new float[BAND_COUNT];

    public int bandCount() {
        return BAND_COUNT;
    }

    public float[] levels() {
        return levels;
    }

    public float[] peaks() {
        return peaks;
    }

    public void reset() {
        for (int i = 0; i < BAND_COUNT; i++) {
            rawTargets[i] = 0f;
            levels[i] = 0f;
            peaks[i] = 0f;
            peakHoldTimer[i] = 0f;
            peakVelocity[i] = 0f;
        }
    }

    /**
     * Updates {@link #levels()} and {@link #peaks()} for the audio position {@code seconds}
     * over frame step {@code dtSeconds}.
     */
    public void update(AudioData audio, double seconds, boolean activePlayback, double dtSeconds) {
        double dt = Math.max(1e-4, Math.min(0.1, dtSeconds));
        if (audio == null) {
            decayAll(dt);
            return;
        }

        long frame = audio.secondsToFrame(seconds);
        audio.extractMonoWindow(frame, windowSamples);
        fft.forwardWindowedMagnitude(windowSamples, real, imag, fftMag);
        mapLogBands(audio.sampleRate(), fftMag, rawTargets);

        float attackRate = activePlayback ? 28.0f : 22.0f;
        float fallRate = activePlayback ? 4.8f : 3.2f;
        float attackAlpha = (float) (1.0 - Math.exp(-attackRate * dt));
        float fallStep = (float) (fallRate * dt);

        for (int i = 0; i < BAND_COUNT; i++) {
            float target = rawTargets[i];
            float current = levels[i];
            if (target >= current) {
                levels[i] = current + (target - current) * attackAlpha;
            } else {
                levels[i] = Math.max(target, current - fallStep);
            }

            if (levels[i] >= peaks[i]) {
                peaks[i] = levels[i];
                peakHoldTimer[i] = 0.14f;
                peakVelocity[i] = 0f;
            } else if (peakHoldTimer[i] > 0f) {
                peakHoldTimer[i] -= (float) dt;
            } else {
                // Gravity acceleration for peak dots
                peakVelocity[i] += 2.6f * (float) dt;
                peaks[i] = Math.max(levels[i], peaks[i] - peakVelocity[i] * (float) dt);
            }
        }
    }

    /**
     * Maps linear FFT magnitudes into {@code BAND_COUNT} logarithmic bands.
     * Package-private static helper so DSP unit tests can verify band mapping directly.
     */
    static void mapLogBands(float sampleRate, double[] magnitudes, float[] outBands) {
        int bandCount = outBands.length;
        double nyquist = sampleRate * 0.5;
        double binHz = sampleRate / (double) FFT_SIZE;
        double logMin = Math.log(MIN_FREQ);
        double logMax = Math.log(MAX_FREQ);
        int maxBin = magnitudes.length - 1;

        for (int b = 0; b < bandCount; b++) {
            double fLo = Math.exp(logMin + (logMax - logMin) * b / bandCount);
            double fHi = Math.exp(logMin + (logMax - logMin) * (b + 1) / bandCount);
            if (fLo >= nyquist) {
                outBands[b] = 0f;
                continue;
            }
            fHi = Math.min(fHi, nyquist);

            double exactLo = fLo / binHz;
            double exactHi = fHi / binHz;

            double energy;
            if (exactHi - exactLo < 1.0) {
                // Narrow low-frequency band: linearly interpolate adjacent FFT bins.
                double centerBin = Math.min(maxBin, Math.max(0.0, 0.5 * (exactLo + exactHi)));
                int k0 = (int) Math.floor(centerBin);
                int k1 = Math.min(maxBin, k0 + 1);
                double frac = centerBin - k0;
                energy = magnitudes[k0] * (1.0 - frac) + magnitudes[k1] * frac;
            } else {
                int kStart = Math.max(1, (int) Math.floor(exactLo));
                int kEnd = Math.min(maxBin, (int) Math.ceil(exactHi));
                double sumSq = 0.0;
                double peak = 0.0;
                int count = 0;
                for (int k = kStart; k <= kEnd; k++) {
                    double m = magnitudes[k];
                    sumSq += m * m;
                    if (m > peak) {
                        peak = m;
                    }
                    count++;
                }
                double rms = count > 0 ? Math.sqrt(sumSq / count) : 0.0;
                energy = 0.6 * peak + 0.4 * rms;
            }

            // Mild perceptual tilt (+3 dB/oct above 1 kHz) so highs stay crisp without clipping lows.
            double centerFreq = Math.sqrt(fLo * fHi);
            double tiltDb = 1.5 * (Math.log(centerFreq / 1000.0) / Math.log(2.0));
            double db = 20.0 * Math.log10(Math.max(1e-7, energy)) + tiltDb;
            double norm = (db - MIN_DB) / (MAX_DB - MIN_DB);
            outBands[b] = (float) Math.max(0.0, Math.min(1.0, norm));
        }
    }

    private void decayAll(double dt) {
        float step = (float) (3.0 * dt);
        for (int i = 0; i < BAND_COUNT; i++) {
            levels[i] = Math.max(0f, levels[i] - step);
            peakVelocity[i] += 2.6f * (float) dt;
            peaks[i] = Math.max(0f, peaks[i] - peakVelocity[i] * (float) dt);
        }
    }
}
