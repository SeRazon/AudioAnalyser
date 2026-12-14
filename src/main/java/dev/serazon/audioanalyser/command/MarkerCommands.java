package dev.serazon.audioanalyser.command;

import dev.serazon.audioanalyser.model.Marker;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Concrete Command implementations for marker creation, removal, movement, and renaming.
 */
public final class MarkerCommands {

    private MarkerCommands() {
    }

    public static final class AddMarkerCommand implements Command {

        private final List<Marker> markers;
        private final Marker marker;
        private final Consumer<Marker> selectionConsumer;

        public AddMarkerCommand(List<Marker> markers, Marker marker, Consumer<Marker> selectionConsumer) {
            this.markers = markers;
            this.marker = marker;
            this.selectionConsumer = selectionConsumer;
        }

        @Override
        public void execute() {
            if (!markers.contains(marker)) {
                markers.add(marker);
                markers.sort(Comparator.naturalOrder());
            }
            if (selectionConsumer != null) {
                selectionConsumer.accept(marker);
            }
        }

        @Override
        public void undo() {
            markers.remove(marker);
            if (selectionConsumer != null) {
                selectionConsumer.accept(null);
            }
        }

        @Override
        public String description() {
            return "添加标记点";
        }
    }

    public static final class RemoveMarkerCommand implements Command {

        private final List<Marker> markers;
        private final Marker marker;
        private final Consumer<Marker> selectionConsumer;

        public RemoveMarkerCommand(List<Marker> markers, Marker marker, Consumer<Marker> selectionConsumer) {
            this.markers = markers;
            this.marker = marker;
            this.selectionConsumer = selectionConsumer;
        }

        @Override
        public void execute() {
            markers.remove(marker);
            if (selectionConsumer != null) {
                selectionConsumer.accept(null);
            }
        }

        @Override
        public void undo() {
            if (!markers.contains(marker)) {
                markers.add(marker);
                markers.sort(Comparator.naturalOrder());
            }
            if (selectionConsumer != null) {
                selectionConsumer.accept(marker);
            }
        }

        @Override
        public String description() {
            return "删除标记点";
        }
    }

    public static final class MoveMarkerCommand implements Command {

        private final List<Marker> markers;
        private final Marker marker;
        private final double oldTimestampSeconds;
        private final double newTimestampSeconds;
        private final Consumer<Marker> selectionConsumer;

        public MoveMarkerCommand(List<Marker> markers, Marker marker,
                                 double oldTimestampSeconds, double newTimestampSeconds,
                                 Consumer<Marker> selectionConsumer) {
            this.markers = markers;
            this.marker = marker;
            this.oldTimestampSeconds = oldTimestampSeconds;
            this.newTimestampSeconds = newTimestampSeconds;
            this.selectionConsumer = selectionConsumer;
        }

        @Override
        public void execute() {
            marker.setTimestampSeconds(newTimestampSeconds);
            markers.sort(Comparator.naturalOrder());
            if (selectionConsumer != null) {
                selectionConsumer.accept(marker);
            }
        }

        @Override
        public void undo() {
            marker.setTimestampSeconds(oldTimestampSeconds);
            markers.sort(Comparator.naturalOrder());
            if (selectionConsumer != null) {
                selectionConsumer.accept(marker);
            }
        }

        @Override
        public String description() {
            return "移动标记点";
        }
    }

    public static final class RenameMarkerCommand implements Command {

        private final Marker marker;
        private final String oldLabel;
        private final String newLabel;
        private final Consumer<Marker> selectionConsumer;

        public RenameMarkerCommand(Marker marker, String oldLabel, String newLabel,
                                   Consumer<Marker> selectionConsumer) {
            this.marker = marker;
            this.oldLabel = oldLabel;
            this.newLabel = newLabel;
            this.selectionConsumer = selectionConsumer;
        }

        @Override
        public void execute() {
            marker.setLabel(newLabel);
            if (selectionConsumer != null) {
                selectionConsumer.accept(marker);
            }
        }

        @Override
        public void undo() {
            marker.setLabel(oldLabel);
            if (selectionConsumer != null) {
                selectionConsumer.accept(marker);
            }
        }

        @Override
        public String description() {
            return "重命名标记点";
        }
    }

    public static final class ReplaceMarkersCommand implements Command {

        private final List<Marker> markers;
        private final List<Marker> previousSnapshot;
        private final List<Marker> nextMarkers;
        private final Consumer<Marker> selectionConsumer;
        private final String label;

        public ReplaceMarkersCommand(List<Marker> markers, List<Marker> nextMarkers,
                                     Consumer<Marker> selectionConsumer, String label) {
            this.markers = markers;
            this.previousSnapshot = List.copyOf(markers);
            this.nextMarkers = List.copyOf(nextMarkers);
            this.selectionConsumer = selectionConsumer;
            this.label = label;
        }

        @Override
        public void execute() {
            markers.clear();
            markers.addAll(nextMarkers);
            markers.sort(Comparator.naturalOrder());
            if (selectionConsumer != null) {
                selectionConsumer.accept(markers.isEmpty() ? null : markers.get(0));
            }
        }

        @Override
        public void undo() {
            markers.clear();
            markers.addAll(previousSnapshot);
            markers.sort(Comparator.naturalOrder());
            if (selectionConsumer != null) {
                selectionConsumer.accept(null);
            }
        }

        @Override
        public String description() {
            return label;
        }
    }
}
