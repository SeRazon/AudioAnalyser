package dev.serazon.audioanalyser.command;

import java.util.ArrayDeque;
import java.util.Deque;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;

/**
 * Bounded undo/redo stack managing {@link Command} instances.
 */
public final class CommandHistory {

    private static final int MAX_DEPTH = 200;

    private final Deque<Command> undoStack = new ArrayDeque<>();
    private final Deque<Command> redoStack = new ArrayDeque<>();
    private final BooleanProperty canUndo = new SimpleBooleanProperty(false);
    private final BooleanProperty canRedo = new SimpleBooleanProperty(false);
    private final Runnable onStateChanged;

    public CommandHistory(Runnable onStateChanged) {
        this.onStateChanged = onStateChanged;
    }

    public void execute(Command command) {
        command.execute();
        undoStack.push(command);
        if (undoStack.size() > MAX_DEPTH) {
            undoStack.removeLast();
        }
        redoStack.clear();
        syncFlags();
    }

    public boolean undo() {
        if (undoStack.isEmpty()) {
            return false;
        }
        Command cmd = undoStack.pop();
        cmd.undo();
        redoStack.push(cmd);
        syncFlags();
        return true;
    }

    public boolean redo() {
        if (redoStack.isEmpty()) {
            return false;
        }
        Command cmd = redoStack.pop();
        cmd.execute();
        undoStack.push(cmd);
        syncFlags();
        return true;
    }

    public void clear() {
        undoStack.clear();
        redoStack.clear();
        syncFlags();
    }

    public ReadOnlyBooleanProperty canUndoProperty() {
        return canUndo;
    }

    public ReadOnlyBooleanProperty canRedoProperty() {
        return canRedo;
    }

    public boolean canUndo() {
        return canUndo.get();
    }

    public boolean canRedo() {
        return canRedo.get();
    }

    private void syncFlags() {
        canUndo.set(!undoStack.isEmpty());
        canRedo.set(!redoStack.isEmpty());
        if (onStateChanged != null) {
            onStateChanged.run();
        }
    }
}
