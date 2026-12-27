package name.ulbricht.streams.edit;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

import name.ulbricht.streams.model.Pipeline;

/// The undo and redo stacks. A step is the whole pipeline before a change.
public final class History {

    /// How many steps can be undone.
    public static final int LIMIT = 200;

    private final Deque<Pipeline> undo = new ArrayDeque<>();
    private final Deque<Pipeline> redo = new ArrayDeque<>();
    private Optional<Object> lastTopic = Optional.empty();

    /// Creates an empty history.
    public History() {
        // both stacks start empty
    }

    /// Records a change. Changes in a row with the same topic are undone together.
    ///
    /// @param before the pipeline before the change
    /// @param topic  what is changed, such as a text that the user is typing; empty for a change that stands alone
    public void record(final Pipeline before, final Optional<Object> topic) {
        if (topic.isEmpty() || !topic.equals(this.lastTopic)) {
            this.undo.push(before);
            if (this.undo.size() > LIMIT) {
                this.undo.removeLast();
            }
        }
        this.redo.clear();
        this.lastTopic = topic;
    }

    /// Steps back.
    ///
    /// @param current the pipeline as it is
    /// @return the pipeline before the last change, or empty if there is nothing to undo
    public Optional<Pipeline> undo(final Pipeline current) {
        return move(current, this.undo, this.redo);
    }

    /// Steps forward again.
    ///
    /// @param current the pipeline as it is
    /// @return the pipeline after the last undone change, or empty if there is nothing to redo
    public Optional<Pipeline> redo(final Pipeline current) {
        return move(current, this.redo, this.undo);
    }

    private Optional<Pipeline> move(final Pipeline current, final Deque<Pipeline> from, final Deque<Pipeline> to) {
        this.lastTopic = Optional.empty();
        if (from.isEmpty()) {
            return Optional.empty();
        }
        to.push(current);
        return Optional.of(from.pop());
    }

    /// Ends a row of changes with the same topic.
    public void endTopic() {
        this.lastTopic = Optional.empty();
    }

    /// Tells whether there is something to undo.
    ///
    /// @return `true` if [#undo(Pipeline)] would step back
    public boolean canUndo() {
        return !this.undo.isEmpty();
    }

    /// Tells whether there is something to redo.
    ///
    /// @return `true` if [#redo(Pipeline)] would step forward
    public boolean canRedo() {
        return !this.redo.isEmpty();
    }

    /// Forgets all steps.
    public void clear() {
        this.undo.clear();
        this.redo.clear();
        this.lastTopic = Optional.empty();
    }
}
