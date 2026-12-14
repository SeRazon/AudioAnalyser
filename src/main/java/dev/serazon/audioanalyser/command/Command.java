package dev.serazon.audioanalyser.command;

/**
 * Reversible editor action for Command-pattern undo/redo support.
 */
public interface Command {

    void execute();

    void undo();

    String description();
}
