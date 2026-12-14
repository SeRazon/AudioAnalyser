package dev.serazon.audioanalyser.model;

import java.util.Objects;
import java.util.UUID;

/**
 * A timeline marker representing a timestamped annotation on an audio track.
 */
public final class Marker implements Comparable<Marker> {

    private final String id;
    private double timestampSeconds;
    private String label;

    public Marker(double timestampSeconds, String label) {
        this(UUID.randomUUID().toString(), timestampSeconds, label);
    }

    public Marker(String id, double timestampSeconds, String label) {
        this.id = Objects.requireNonNull(id, "id");
        this.timestampSeconds = Math.max(0.0, timestampSeconds);
        this.label = label == null ? "" : label;
    }

    public String id() {
        return id;
    }

    public double timestampSeconds() {
        return timestampSeconds;
    }

    public void setTimestampSeconds(double timestampSeconds) {
        this.timestampSeconds = Math.max(0.0, timestampSeconds);
    }

    public String label() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label == null ? "" : label;
    }

    @Override
    public int compareTo(Marker other) {
        int cmp = Double.compare(this.timestampSeconds, other.timestampSeconds);
        return cmp != 0 ? cmp : this.id.compareTo(other.id);
    }
}
