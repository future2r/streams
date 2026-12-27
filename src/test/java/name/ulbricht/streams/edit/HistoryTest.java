package name.ulbricht.streams.edit;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoryTest {

    private static final Pipeline FIRST = new Pipeline();
    private static final Pipeline SECOND = new Pipeline(new Station(Operation.NUMBERS));
    private static final Pipeline THIRD = new Pipeline(new Station(Operation.WORDS));

    private final History history = new History();

    @Test
    void stepsBackAndForward() {
        assertEquals(Optional.empty(), this.history.undo(FIRST));
        this.history.record(FIRST, Optional.empty());
        this.history.record(SECOND, Optional.empty());

        assertEquals(Optional.of(SECOND), this.history.undo(THIRD));
        assertEquals(Optional.of(FIRST), this.history.undo(SECOND));
        assertFalse(this.history.canUndo());
        assertEquals(Optional.of(SECOND), this.history.redo(FIRST));

        this.history.record(SECOND, Optional.empty());
        assertFalse(this.history.canRedo());
    }

    @Test
    void typingIsUndoneAtOnce() {
        this.history.record(FIRST, Optional.of("text"));
        this.history.record(SECOND, Optional.of("text"));
        assertEquals(Optional.of(FIRST), this.history.undo(THIRD));

        this.history.record(FIRST, Optional.of("text"));
        this.history.endTopic();
        this.history.record(SECOND, Optional.of("text"));
        assertEquals(Optional.of(SECOND), this.history.undo(THIRD));
        assertTrue(this.history.canUndo());
    }

    @Test
    void forgetsTheOldestSteps() {
        for (var i = 0; i < History.LIMIT + 5; i++) {
            this.history.record(FIRST, Optional.empty());
        }
        var steps = 0;
        while (this.history.undo(SECOND).isPresent()) {
            steps++;
        }
        assertEquals(History.LIMIT, steps);
    }
}
