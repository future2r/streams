package name.ulbricht.streams.view;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.settings.Appearance;
import name.ulbricht.streams.settings.Settings;
import name.ulbricht.streams.settings.Speed;
import name.ulbricht.streams.settings.WindowState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class MainViewModelTest {

    private static final Pipeline NUMBERS = new Pipeline(new Station(Operation.NUMBERS)
            .with(Parameter.VALUES, "3, 1, 2"), new Station(Operation.SORTED), new Station(Operation.TO_LIST));

    private final MainViewModel viewModel = new MainViewModel();

    @Test
    void goesThroughTheSteps() {
        this.viewModel.setPipeline(NUMBERS);
        assertEquals(0, this.viewModel.stepProperty().get());
        assertEquals(MainViewModel.NONE, this.viewModel.currentStationProperty().get());
        this.viewModel.stepBack();
        assertEquals(0, this.viewModel.stepProperty().get());

        this.viewModel.stepForward();
        assertEquals(1, this.viewModel.stepProperty().get());
        assertEquals(0, this.viewModel.currentStationProperty().get());
        assertEquals("[]", this.viewModel.resultProperty().get());

        this.viewModel.toEnd();
        assertEquals(this.viewModel.stepCountProperty().get(), this.viewModel.stepProperty().get());
        this.viewModel.stepForward();
        assertEquals(this.viewModel.stepCountProperty().get(), this.viewModel.stepProperty().get());
        assertEquals("[1, 2, 3]", this.viewModel.resultProperty().get());
        assertEquals("List<Integer>", this.viewModel.resultTypeProperty().get());
    }

    @Test
    void thePlaybackEndsWithTheLastStep() {
        this.viewModel.setPipeline(NUMBERS);
        this.viewModel.togglePlaying();
        for (var i = 0; i < this.viewModel.stepCountProperty().get(); i++) {
            assertTrue(this.viewModel.playingProperty().get());
            this.viewModel.advance();
        }
        assertFalse(this.viewModel.playingProperty().get());
        assertEquals(this.viewModel.stepCountProperty().get(), this.viewModel.stepProperty().get());

        this.viewModel.togglePlaying();
        assertEquals(0, this.viewModel.stepProperty().get());
        this.viewModel.stepForward();
        assertFalse(this.viewModel.playingProperty().get());
        this.viewModel.advance();
        assertEquals(1, this.viewModel.stepProperty().get());
    }

    @Test
    void aChangeKeepsTheEnd() {
        this.viewModel.setPipeline(NUMBERS);
        this.viewModel.parallelProperty().set(true);
        assertTrue(this.viewModel.getPipeline().parallel());
        assertEquals(0, this.viewModel.stepProperty().get());

        this.viewModel.toEnd();
        this.viewModel.parallelProperty().set(false);
        assertFalse(this.viewModel.getPipeline().parallel());
        assertEquals(this.viewModel.stepCountProperty().get(), this.viewModel.stepProperty().get());
        assertEquals("[1, 2, 3]", this.viewModel.resultProperty().get());
    }

    @Test
    void aPipelineThatCannotRunTellsWhy() {
        this.viewModel.setPipeline(new Pipeline(new Station(Operation.WORDS), new Station(Operation.FILTER)));

        assertEquals(Messages.format("problem.WRONG_TYPE", "filter"), this.viewModel.narrationProperty().get());
        assertEquals(List.of(), this.viewModel.codeProperty().get());
        this.viewModel.togglePlaying();
        assertFalse(this.viewModel.playingProperty().get());
        this.viewModel.copyCode(_ -> fail("there is no code"));
        this.viewModel.copyProgram(_ -> fail("there is no code"));

        this.viewModel.setPipeline(new Pipeline());
        assertEquals(Messages.format("problem.empty"), this.viewModel.narrationProperty().get());
    }

    @Test
    void copiesTheCode() {
        this.viewModel.setPipeline(NUMBERS);
        final var copied = new ArrayList<String>();

        this.viewModel.copyCode(copied::add);
        this.viewModel.copyProgram(copied::add);

        assertEquals("var result = Stream.of(3, 1, 2)\n        .sorted()\n        .toList();\n", copied.getFirst());
        assertTrue(copied.getLast().startsWith("void main() {"));
    }

    @Test
    void theZoomHasLimits() {
        for (var i = 0; i < 50; i++) {
            this.viewModel.zoomIn();
        }
        assertEquals(2.5, this.viewModel.zoomProperty().get());
        this.viewModel.zoomTo(0);
        assertEquals(0.4, this.viewModel.zoomProperty().get());
        this.viewModel.resetZoom();
        assertEquals(1, this.viewModel.zoomProperty().get());
    }

    @Test
    void returnsTheSettingsItWasGiven() {
        final var window = new WindowState(1, 2, 900, 600, false);
        final var settings = new Settings(Optional.of(window), Appearance.DARK, Speed.FAST);
        final var viewModel = new MainViewModel();

        viewModel.applySettings(settings);

        assertEquals(settings, viewModel.getSettings(window));
    }
}
