package dev.serazon.audioanalyser.model;

/**
 * BPM beat grid model supporting beat interval calculation and grid snapping.
 */
public final class BeatGrid {

    public static final double MIN_BPM = 20.0;
    public static final double MAX_BPM = 320.0;

    private double bpm = 120.0;
    private double offsetSeconds = 0.0;
    private int subdivision = 1; // 1 = quarter-note beat, 2 = eighth, 4 = sixteenth
    private boolean snapEnabled = false;

    public double bpm() {
        return bpm;
    }

    public void setBpm(double bpm) {
        if (Double.isNaN(bpm) || Double.isInfinite(bpm)) {
            return;
        }
        this.bpm = Math.max(MIN_BPM, Math.min(MAX_BPM, bpm));
    }

    public double offsetSeconds() {
        return offsetSeconds;
    }

    public void setOffsetSeconds(double offsetSeconds) {
        this.offsetSeconds = Math.max(0.0, offsetSeconds);
    }

    public int subdivision() {
        return subdivision;
    }

    public void setSubdivision(int subdivision) {
        this.subdivision = Math.max(1, Math.min(4, subdivision));
    }

    public boolean isSnapEnabled() {
        return snapEnabled;
    }

    public void setSnapEnabled(boolean snapEnabled) {
        this.snapEnabled = snapEnabled;
    }

    public double beatIntervalSeconds() {
        return 60.0 / bpm;
    }

    public double gridStepSeconds() {
        return beatIntervalSeconds() / subdivision;
    }

    /**
     * Snaps {@code seconds} to the nearest grid line if snap is enabled,
     * clamped to {@code [0, maxDurationSeconds]}.
     */
    public double maybeSnap(double seconds, double maxDurationSeconds) {
        double clamped = clamp(seconds, 0.0, Math.max(0.0, maxDurationSeconds));
        if (!snapEnabled) {
            return clamped;
        }
        return snap(clamped, maxDurationSeconds);
    }

    public double snap(double seconds, double maxDurationSeconds) {
        double step = gridStepSeconds();
        double relative = seconds - offsetSeconds;
        long index = Math.round(relative / step);
        double snapped = offsetSeconds + index * step;
        return clamp(snapped, 0.0, Math.max(0.0, maxDurationSeconds));
    }

    public double beatNumberAt(double seconds) {
        return (seconds - offsetSeconds) / beatIntervalSeconds();
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
