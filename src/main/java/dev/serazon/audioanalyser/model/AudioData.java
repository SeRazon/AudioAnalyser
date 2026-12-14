package dev.serazon.audioanalyser.model;

import javax.sound.sampled.AudioFormat;

/**
 * Unified in-memory 16-bit signed PCM audio representation shared by playback,
 * waveform rendering, and FFT spectrum analysis.
 */
public final class AudioData {

    private static final int OVERVIEW_BLOCK_FRAMES = 256;

    private final String fileName;
    private final String filePath;
    private final float sampleRate;
    private final int channels;
    private final short[] pcmSamples;
    private final long frameCount;
    private final double durationSeconds;

    // Precomputed min/max/rms summary over 256-frame blocks for fast zoomed-out rendering.
    private final float[] blockMin;
    private final float[] blockMax;
    private final float[] blockRms;

    public AudioData(String fileName, String filePath, float sampleRate, int channels, short[] pcmSamples) {
        if (sampleRate <= 0) {
            throw new IllegalArgumentException("sampleRate must be positive: " + sampleRate);
        }
        if (channels < 1 || channels > 2) {
            throw new IllegalArgumentException("channels must be 1 or 2: " + channels);
        }
        if (pcmSamples == null || pcmSamples.length < channels || pcmSamples.length % channels != 0) {
            throw new IllegalArgumentException("Invalid PCM sample buffer length");
        }
        this.fileName = fileName;
        this.filePath = filePath;
        this.sampleRate = sampleRate;
        this.channels = channels;
        this.pcmSamples = pcmSamples;
        this.frameCount = pcmSamples.length / (long) channels;
        this.durationSeconds = frameCount / (double) sampleRate;

        int blockCount = (int) ((frameCount + OVERVIEW_BLOCK_FRAMES - 1) / OVERVIEW_BLOCK_FRAMES);
        this.blockMin = new float[blockCount];
        this.blockMax = new float[blockCount];
        this.blockRms = new float[blockCount];
        buildOverviewPyramid();
    }

    private void buildOverviewPyramid() {
        int blockCount = blockMin.length;
        for (int b = 0; b < blockCount; b++) {
            long startFrame = (long) b * OVERVIEW_BLOCK_FRAMES;
            long endFrame = Math.min(frameCount, startFrame + OVERVIEW_BLOCK_FRAMES);
            float min = 1.0f;
            float max = -1.0f;
            double sumSq = 0.0;
            int count = (int) (endFrame - startFrame);
            for (long f = startFrame; f < endFrame; f++) {
                float s = monoSampleAtFrame(f);
                if (s < min) min = s;
                if (s > max) max = s;
                sumSq += s * s;
            }
            blockMin[b] = min;
            blockMax[b] = max;
            blockRms[b] = (float) Math.sqrt(sumSq / Math.max(1, count));
        }
    }

    public String fileName() {
        return fileName;
    }

    public String filePath() {
        return filePath;
    }

    public float sampleRate() {
        return sampleRate;
    }

    public int channels() {
        return channels;
    }

    public short[] pcmSamples() {
        return pcmSamples;
    }

    public long frameCount() {
        return frameCount;
    }

    public double durationSeconds() {
        return durationSeconds;
    }

    public long durationMicros() {
        return Math.round(durationSeconds * 1_000_000.0);
    }

    public AudioFormat playbackFormat() {
        return new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                sampleRate,
                16,
                channels,
                channels * 2,
                sampleRate,
                false
        );
    }

    public long secondsToFrame(double seconds) {
        long frame = Math.round(seconds * sampleRate);
        if (frame < 0) return 0;
        if (frame >= frameCount) return frameCount - 1;
        return frame;
    }

    public double frameToSeconds(long frame) {
        return frame / (double) sampleRate;
    }

    public float monoSampleAtFrame(long frameIndex) {
        if (frameIndex < 0 || frameIndex >= frameCount) {
            return 0.0f;
        }
        int idx = (int) (frameIndex * channels);
        if (channels == 1) {
            return pcmSamples[idx] / 32768.0f;
        }
        return (pcmSamples[idx] + pcmSamples[idx + 1]) * (0.5f / 32768.0f);
    }

    /**
     * Extracts a centered mono window around {@code centerFrame} for FFT analysis.
     */
    public void extractMonoWindow(long centerFrame, double[] dest) {
        int n = dest.length;
        long start = centerFrame - (n / 2L);
        for (int i = 0; i < n; i++) {
            long frame = start + i;
            if (frame < 0 || frame >= frameCount) {
                dest[i] = 0.0;
            } else {
                dest[i] = monoSampleAtFrame(frame);
            }
        }
    }

    /**
     * Computes min, max, and RMS amplitude envelopes across {@code bucketCount} evenly
     * spaced buckets within {@code [startSec, endSec]}.
     */
    public void sampleWaveform(double startSec, double endSec, int bucketCount,
                               float[] outMin, float[] outMax, float[] outRms) {
        if (bucketCount <= 0) {
            return;
        }
        double span = Math.max(1e-6, endSec - startSec);
        double framesPerBucket = (span * sampleRate) / bucketCount;

        for (int i = 0; i < bucketCount; i++) {
            double t0 = startSec + (i * span) / bucketCount;
            double t1 = startSec + ((i + 1) * span) / bucketCount;
            long f0 = (long) Math.floor(t0 * sampleRate);
            long f1 = (long) Math.ceil(t1 * sampleRate);
            if (f1 <= f0) {
                f1 = f0 + 1;
            }
            if (f1 <= 0 || f0 >= frameCount) {
                outMin[i] = 0.0f;
                outMax[i] = 0.0f;
                outRms[i] = 0.0f;
                continue;
            }
            f0 = Math.max(0, f0);
            f1 = Math.min(frameCount, f1);

            if (framesPerBucket >= OVERVIEW_BLOCK_FRAMES * 2.0) {
                int b0 = (int) (f0 / OVERVIEW_BLOCK_FRAMES);
                int b1 = Math.min(blockMin.length, (int) ((f1 + OVERVIEW_BLOCK_FRAMES - 1) / OVERVIEW_BLOCK_FRAMES));
                float min = 1.0f;
                float max = -1.0f;
                double sumRmsSq = 0.0;
                int blocks = Math.max(1, b1 - b0);
                for (int b = b0; b < b1; b++) {
                    if (blockMin[b] < min) min = blockMin[b];
                    if (blockMax[b] > max) max = blockMax[b];
                    double r = blockRms[b];
                    sumRmsSq += r * r;
                }
                outMin[i] = min;
                outMax[i] = max;
                outRms[i] = (float) Math.sqrt(sumRmsSq / blocks);
            } else {
                float min = 1.0f;
                float max = -1.0f;
                double sumSq = 0.0;
                int count = (int) (f1 - f0);
                for (long f = f0; f < f1; f++) {
                    float s = monoSampleAtFrame(f);
                    if (s < min) min = s;
                    if (s > max) max = s;
                    sumSq += s * s;
                }
                outMin[i] = min;
                outMax[i] = max;
                outRms[i] = (float) Math.sqrt(sumSq / Math.max(1, count));
            }
        }
    }
}
