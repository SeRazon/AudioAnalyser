package dev.serazon.audioanalyser.dsp;

/**
 * Hand-written iterative radix-2 Cooley-Tukey FFT with precomputed bit-reversal
 * permutation and Hann window.
 */
public final class CooleyTukeyFft {

    private final int size;
    private final int logSize;
    private final int[] bitReversed;
    private final double[] hannWindow;
    private final double[] cosTable;
    private final double[] sinTable;

    public CooleyTukeyFft(int size) {
        if (size < 2 || (size & (size - 1)) != 0) {
            throw new IllegalArgumentException("FFT size must be a power of 2: " + size);
        }
        this.size = size;
        this.logSize = Integer.numberOfTrailingZeros(size);
        this.bitReversed = new int[size];
        this.hannWindow = new double[size];
        this.cosTable = new double[size / 2];
        this.sinTable = new double[size / 2];

        for (int i = 0; i < size; i++) {
            bitReversed[i] = Integer.reverse(i) >>> (32 - logSize);
            hannWindow[i] = 0.5 * (1.0 - Math.cos((2.0 * Math.PI * i) / (size - 1)));
        }
        for (int i = 0; i < size / 2; i++) {
            double angle = -2.0 * Math.PI * i / size;
            cosTable[i] = Math.cos(angle);
            sinTable[i] = Math.sin(angle);
        }
    }

    public int size() {
        return size;
    }

    public double hannWeight(int index) {
        return hannWindow[index];
    }

    /**
     * Applies the Hann window to {@code timeDomain}, computes the in-place
     * complex FFT in {@code real}/{@code imag}, and fills {@code magnitudes}
     * (length >= {@code size / 2 + 1}) with linear single-sided magnitudes
     * compensated for Hann coherent gain (0.5).
     */
    public void forwardWindowedMagnitude(double[] timeDomain, double[] real, double[] imag, double[] magnitudes) {
        if (timeDomain.length < size || real.length < size || imag.length < size
                || magnitudes.length < size / 2 + 1) {
            throw new IllegalArgumentException("Input/output buffer smaller than FFT size " + size);
        }

        for (int i = 0; i < size; i++) {
            int rev = bitReversed[i];
            real[rev] = timeDomain[i] * hannWindow[i];
            imag[rev] = 0.0;
        }

        computeInPlace(real, imag);

        // Coherent gain of Hann window is 0.5; single-sided scale factor is 2 / (0.5 * N) = 4 / N.
        double scale = 4.0 / size;
        double dcScale = 2.0 / size;
        magnitudes[0] = Math.hypot(real[0], imag[0]) * dcScale;
        int half = size / 2;
        for (int k = 1; k < half; k++) {
            magnitudes[k] = Math.hypot(real[k], imag[k]) * scale;
        }
        magnitudes[half] = Math.hypot(real[half], imag[half]) * dcScale;
    }

    /**
     * Computes raw in-place complex FFT on already bit-reversed {@code real} and {@code imag}.
     */
    void computeInPlace(double[] real, double[] imag) {
        for (int stage = 1; stage <= logSize; stage++) {
            int m = 1 << stage;
            int halfM = m >>> 1;
            int step = size >>> stage;
            for (int k = 0; k < size; k += m) {
                for (int j = 0; j < halfM; j++) {
                    int twiddleIdx = j * step;
                    double wr = cosTable[twiddleIdx];
                    double wi = sinTable[twiddleIdx];
                    int evenIdx = k + j;
                    int oddIdx = evenIdx + halfM;

                    double oddR = real[oddIdx];
                    double oddI = imag[oddIdx];
                    double tr = wr * oddR - wi * oddI;
                    double ti = wr * oddI + wi * oddR;

                    double er = real[evenIdx];
                    double ei = imag[evenIdx];
                    real[evenIdx] = er + tr;
                    imag[evenIdx] = ei + ti;
                    real[oddIdx] = er - tr;
                    imag[oddIdx] = ei - ti;
                }
            }
        }
    }
}
