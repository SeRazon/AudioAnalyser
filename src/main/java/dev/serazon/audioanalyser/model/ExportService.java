package dev.serazon.audioanalyser.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Serializes markers and project timing metadata into structured JSON or standard LRC files.
 */
public final class ExportService {

    private ExportService() {
    }

    public static String toJson(AudioData audio, BeatGrid beatGrid, List<Marker> markers) {
        List<Marker> sorted = new ArrayList<>(markers);
        sorted.sort(Comparator.naturalOrder());

        StringBuilder sb = new StringBuilder(512);
        sb.append("{\n");
        sb.append("  \"fileName\": ").append(jsonString(audio != null ? audio.fileName() : "")).append(",\n");
        sb.append("  \"durationSeconds\": ").append(formatDouble(audio != null ? audio.durationSeconds() : 0.0, 6)).append(",\n");
        sb.append("  \"sampleRate\": ").append(formatDouble(audio != null ? audio.sampleRate() : 0.0, 1)).append(",\n");
        sb.append("  \"channels\": ").append(audio != null ? audio.channels() : 0).append(",\n");
        sb.append("  \"bpm\": ").append(formatDouble(beatGrid.bpm(), 2)).append(",\n");
        sb.append("  \"beatOffsetSeconds\": ").append(formatDouble(beatGrid.offsetSeconds(), 4)).append(",\n");
        sb.append("  \"snapEnabled\": ").append(beatGrid.isSnapEnabled()).append(",\n");
        sb.append("  \"markers\": [");
        if (!sorted.isEmpty()) {
            sb.append('\n');
            for (int i = 0; i < sorted.size(); i++) {
                Marker m = sorted.get(i);
                sb.append("    {\n");
                sb.append("      \"id\": ").append(jsonString(m.id())).append(",\n");
                sb.append("      \"timeSeconds\": ").append(formatDouble(m.timestampSeconds(), 4)).append(",\n");
                sb.append("      \"timecode\": ").append(jsonString(formatJsonTimecode(m.timestampSeconds()))).append(",\n");
                sb.append("      \"beat\": ").append(formatDouble(beatGrid.beatNumberAt(m.timestampSeconds()), 3)).append(",\n");
                sb.append("      \"label\": ").append(jsonString(m.label())).append("\n");
                sb.append("    }");
                if (i + 1 < sorted.size()) {
                    sb.append(',');
                }
                sb.append('\n');
            }
            sb.append("  ");
        }
        sb.append("]\n");
        sb.append("}\n");
        return sb.toString();
    }

    public static String toLrc(AudioData audio, List<Marker> markers) {
        List<Marker> sorted = new ArrayList<>(markers);
        sorted.sort(Comparator.naturalOrder());

        StringBuilder sb = new StringBuilder(256);
        if (audio != null) {
            sb.append("[ti:").append(stripExtension(audio.fileName())).append("]\n");
        }
        sb.append("[by:AudioAnalyser]\n");
        for (Marker m : sorted) {
            sb.append('[').append(formatLrcTimestamp(m.timestampSeconds())).append(']')
              .append(sanitizeLrcText(m.label())).append('\n');
        }
        return sb.toString();
    }

    public static String formatLrcTimestamp(double seconds) {
        long centis = Math.max(0L, Math.round(seconds * 100.0));
        long mins = centis / 6000;
        long secs = (centis / 100) % 60;
        long cs = centis % 100;
        return String.format(Locale.ROOT, "%02d:%02d.%02d", mins, secs, cs);
    }

    private static String formatJsonTimecode(double seconds) {
        long millis = Math.max(0L, Math.round(seconds * 1000.0));
        long mins = millis / 60_000;
        long secs = (millis / 1000) % 60;
        long ms = millis % 1000;
        return String.format(Locale.ROOT, "%02d:%02d.%03d", mins, secs, ms);
    }

    private static String formatDouble(double value, int decimals) {
        return String.format(Locale.ROOT, "%." + decimals + "f", value);
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String sanitizeLrcText(String label) {
        if (label == null) {
            return "";
        }
        return label.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private static String jsonString(String value) {
        if (value == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(value.length() + 4);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }
}
