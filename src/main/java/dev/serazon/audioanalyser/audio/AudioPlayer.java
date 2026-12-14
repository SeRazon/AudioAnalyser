package dev.serazon.audioanalyser.audio;

import dev.serazon.audioanalyser.model.AudioData;
import javafx.application.Platform;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * Background PCM player whose sole authoritative clock is
 * {@link SourceDataLine#getMicrosecondPosition()} combined with the current
 * segment seek offset. No Timer or Thread.sleep clock accumulation is used.
 */
public final class AudioPlayer {

    private static final int WRITE_CHUNK_FRAMES = 1024;
    private static final int LINE_BUFFER_MS = 80;

    private final Object lock = new Object();

    private AudioData audio;
    private SourceDataLine line;
    private Thread playbackThread;

    private volatile boolean playing;
    private volatile long pausedMicros;
    private volatile long segmentStartMicros;
    private volatile long lineOriginMicros;
    private volatile long generation;
    private volatile Runnable onPlaybackEnded;

    public void setOnPlaybackEnded(Runnable onPlaybackEnded) {
        this.onPlaybackEnded = onPlaybackEnded;
    }

    public void load(AudioData newAudio) {
        synchronized (lock) {
            stopInternal();
            closeLine();
            this.audio = newAudio;
            this.pausedMicros = 0L;
            this.segmentStartMicros = 0L;
            this.lineOriginMicros = 0L;
        }
    }

    public AudioData getAudio() {
        return audio;
    }

    public boolean isPlaying() {
        return playing;
    }

    /**
     * Authoritative playback position in seconds, read every frame by JavaFX AnimationTimer.
     */
    public double getCurrentTimeSeconds() {
        return getCurrentMicros() / 1_000_000.0;
    }

    public long getCurrentMicros() {
        AudioData current = this.audio;
        if (current == null) {
            return 0L;
        }
        long maxMicros = current.durationMicros();
        if (!playing) {
            return clamp(pausedMicros, 0L, maxMicros);
        }
        SourceDataLine activeLine = this.line;
        if (activeLine == null) {
            return clamp(pausedMicros, 0L, maxMicros);
        }
        long elapsed = Math.max(0L, activeLine.getMicrosecondPosition() - lineOriginMicros);
        return clamp(segmentStartMicros + elapsed, 0L, maxMicros);
    }

    public void togglePlayPause() throws LineUnavailableException {
        if (playing) {
            pause();
        } else {
            play();
        }
    }

    public void play() throws LineUnavailableException {
        synchronized (lock) {
            if (audio == null || playing) {
                return;
            }
            if (pausedMicros >= audio.durationMicros()) {
                pausedMicros = 0L;
            }
            startFromMicros(pausedMicros);
        }
    }

    public void pause() {
        synchronized (lock) {
            if (!playing) {
                return;
            }
            long exactMicros = getCurrentMicros();
            stopInternal();
            pausedMicros = exactMicros;
        }
    }

    public void seek(double targetSeconds) throws LineUnavailableException {
        synchronized (lock) {
            if (audio == null) {
                return;
            }
            long targetMicros = Math.round(
                    Math.max(0.0, Math.min(audio.durationSeconds(), targetSeconds)) * 1_000_000.0);
            boolean wasPlaying = playing;
            stopInternal();
            pausedMicros = targetMicros;
            if (wasPlaying) {
                startFromMicros(targetMicros);
            }
        }
    }

    public void close() {
        synchronized (lock) {
            stopInternal();
            closeLine();
            audio = null;
            pausedMicros = 0L;
        }
    }

    private void startFromMicros(long startMicros) throws LineUnavailableException {
        AudioData current = this.audio;
        if (current == null) {
            return;
        }
        ensureLineOpen(current.playbackFormat());
        line.flush();

        long startFrame = Math.round((startMicros / 1_000_000.0) * current.sampleRate());
        startFrame = clamp(startFrame, 0L, Math.max(0L, current.frameCount() - 1));

        // Capture lineOriginMicros right when starting the segment so flush() driver
        // behavior (whether it resets to 0 or stays monotonic) never skews the clock.
        this.segmentStartMicros = Math.round((startFrame / (double) current.sampleRate()) * 1_000_000.0);
        this.lineOriginMicros = line.getMicrosecondPosition();
        this.pausedMicros = this.segmentStartMicros;
        this.playing = true;

        final long myGen = ++this.generation;
        final SourceDataLine activeLine = this.line;
        final long initialFrame = startFrame;

        activeLine.start();

        playbackThread = new Thread(() -> runWriterLoop(current, activeLine, initialFrame, myGen),
                "AudioPlaybackThread-" + myGen);
        playbackThread.setDaemon(true);
        playbackThread.start();
    }

    private void runWriterLoop(AudioData data, SourceDataLine activeLine, long startFrame, long myGen) {
        int channels = data.channels();
        int frameBytes = channels * 2;
        short[] samples = data.pcmSamples();
        long totalFrames = data.frameCount();
        byte[] byteBuffer = new byte[WRITE_CHUNK_FRAMES * frameBytes];

        long frame = startFrame;
        while (generation == myGen && frame < totalFrames) {
            int framesToWrite = (int) Math.min(WRITE_CHUNK_FRAMES, totalFrames - frame);
            int sampleOffset = (int) (frame * channels);
            int sampleCount = framesToWrite * channels;
            for (int i = 0; i < sampleCount; i++) {
                short s = samples[sampleOffset + i];
                byteBuffer[i * 2] = (byte) (s & 0xFF);
                byteBuffer[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
            }
            int bytesToWrite = framesToWrite * frameBytes;
            int written = 0;
            while (written < bytesToWrite && generation == myGen) {
                int n = activeLine.write(byteBuffer, written, bytesToWrite - written);
                if (n <= 0) {
                    break;
                }
                written += n;
            }
            frame += framesToWrite;
        }

        if (generation == myGen) {
            activeLine.drain();
            if (generation == myGen) {
                playing = false;
                pausedMicros = data.durationMicros();
                activeLine.stop();
                final long completedGen = myGen;
                Platform.runLater(() -> {
                    synchronized (lock) {
                        if (generation != completedGen) {
                            return;
                        }
                    }
                    Runnable cb = this.onPlaybackEnded;
                    if (cb != null) {
                        cb.run();
                    }
                });
            }
        }
    }

    private void stopInternal() {
        generation++;
        playing = false;
        if (line != null) {
            line.stop();
            line.flush();
        }
        Thread t = playbackThread;
        playbackThread = null;
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(250);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void ensureLineOpen(AudioFormat format) throws LineUnavailableException {
        if (line != null && line.isOpen() && line.getFormat().matches(format)) {
            return;
        }
        closeLine();
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
        SourceDataLine newLine = (SourceDataLine) AudioSystem.getLine(info);
        int bufferFrames = Math.max(2048, Math.round(format.getSampleRate() * LINE_BUFFER_MS / 1000.0f));
        int bufferBytes = bufferFrames * format.getFrameSize();
        newLine.open(format, bufferBytes);
        this.line = newLine;
    }

    private void closeLine() {
        if (line != null) {
            try {
                line.stop();
                line.flush();
                line.close();
            } catch (Exception ignored) {
            }
            line = null;
        }
    }

    private static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }
}
