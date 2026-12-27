package name.ulbricht.streams.view;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.library.Example;
import name.ulbricht.streams.model.Description;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.run.Snapshot;
import name.ulbricht.streams.run.Step;
import name.ulbricht.streams.settings.Appearance;
import name.ulbricht.streams.settings.Settings;
import name.ulbricht.streams.settings.Speed;
import name.ulbricht.streams.settings.WindowState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class MainViewModelTest {

    private static final Pipeline NUMBERS = new Pipeline(new Station(Operation.NUMBERS)
            .with(Parameter.VALUES, "3, 1, 2"), new Station(Operation.SORTED), new Station(Operation.TO_LIST));

    private final MainViewModel viewModel = new MainViewModel(new TestDialogs());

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
    void addsAndMovesTheSelectedStation() {
        this.viewModel.setPipeline(NUMBERS);
        this.viewModel.selectedProperty().set(1);
        this.viewModel.add(Operation.LIMIT);
        assertEquals(2, this.viewModel.selectedProperty().get());

        this.viewModel.moveSelected(-1);
        assertEquals(1, this.viewModel.selectedProperty().get());
        assertEquals(Operation.LIMIT, this.viewModel.getPipeline().stations().get(1).operation());
        assertFalse(this.viewModel.movableBackProperty().get());
        assertTrue(this.viewModel.movableForwardProperty().get());
    }

    @Test
    void removesTheSelectedStationUntilNoneIsLeft() {
        this.viewModel.setPipeline(NUMBERS);
        this.viewModel.selectedProperty().set(0);
        this.viewModel.add(Operation.LIMIT);
        assertEquals(1, this.viewModel.selectedProperty().get());

        this.viewModel.removeSelected();
        assertEquals(NUMBERS, this.viewModel.getPipeline());
        assertEquals(1, this.viewModel.selectedProperty().get());
        this.viewModel.removeSelected();
        this.viewModel.removeSelected();
        this.viewModel.removeSelected();
        assertEquals(new Pipeline(), this.viewModel.getPipeline());
        assertEquals(MainViewModel.NONE, this.viewModel.selectedProperty().get());
        assertEquals(Optional.empty(), this.viewModel.detailsProperty().get());
        this.viewModel.removeSelected();
    }

    @Test
    void whatIsTypedIsUndoneAtOnce() {
        this.viewModel.setPipeline(NUMBERS);
        this.viewModel.selectedProperty().set(0);
        this.viewModel.setParameter(Parameter.VALUES, "3, 1, ");
        this.viewModel.setParameter(Parameter.VALUES, "3, 1, x");
        assertTrue(this.viewModel.detailsProperty().get().orElseThrow().problem().isPresent());
        this.viewModel.setParameter(Parameter.VALUES, "3, 1");
        final var typed = this.viewModel.getPipeline();

        this.viewModel.undo();
        assertEquals(NUMBERS, this.viewModel.getPipeline());
        assertFalse(this.viewModel.undoableProperty().get());
        this.viewModel.redo();
        assertEquals(typed, this.viewModel.getPipeline());
        assertFalse(this.viewModel.redoableProperty().get());
    }

    @Test
    void undoTakesTheSelectionAlong() {
        this.viewModel.setPipeline(new Pipeline());
        this.viewModel.add(Operation.NUMBERS);
        assertEquals(0, this.viewModel.selectedProperty().get());
        assertTrue(this.viewModel.addableProperty().get().contains(Operation.SORTED));
        assertFalse(this.viewModel.addableProperty().get().contains(Operation.JOINING));

        this.viewModel.undo();
        assertEquals(MainViewModel.NONE, this.viewModel.selectedProperty().get());
        assertFalse(this.viewModel.addableProperty().get().contains(Operation.SORTED));
    }

    @Test
    void anotherFunctionStartsWithItsOwnArgument() {
        this.viewModel.setPipeline(new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.FILTER)));
        this.viewModel.selectedProperty().set(1);

        this.viewModel.setParameter(Parameter.FUNCTION, "lessThan");
        this.viewModel.setParameter(Parameter.ARGUMENT, "7");
        this.viewModel.setParameter(Parameter.FUNCTION, "divisibleBy");

        assertEquals("3", this.viewModel.getPipeline().stations().get(1).argument());
    }

    @Test
    void switchingTheModeCanBeUndone() {
        this.viewModel.setPipeline(NUMBERS);
        this.viewModel.parallelProperty().set(true);
        this.viewModel.undo();
        assertFalse(this.viewModel.parallelProperty().get());
        assertEquals(NUMBERS, this.viewModel.getPipeline());
        assertTrue(this.viewModel.redoableProperty().get());
    }

    @Test
    void changingTheDescriptionDoesNotRunThePipelineAgain() {
        this.viewModel.setPipeline(NUMBERS.withParallel(true)
                .withDescription(new Description(Map.of("en", "old", "de", "alt"))));
        this.viewModel.stepProperty().set(2);
        final var recording = this.viewModel.runProperty().get().recording();

        this.viewModel.setDescription("n");
        this.viewModel.setDescription("new");
        assertEquals(Description.of("new"), this.viewModel.getPipeline().description());
        assertEquals("new", this.viewModel.descriptionProperty().get());
        assertSame(recording, this.viewModel.runProperty().get().recording());
        assertEquals(2, this.viewModel.stepProperty().get());

        this.viewModel.undo();
        assertEquals(Set.of("en", "de"), this.viewModel.getPipeline().description().texts().keySet());
        assertSame(recording, this.viewModel.runProperty().get().recording());
        assertFalse(this.viewModel.undoableProperty().get());
        assertTrue(this.viewModel.redoableProperty().get());

        this.viewModel.parallelProperty().set(false);
        this.viewModel.add(Operation.COUNT);
        assertEquals(Set.of("en", "de"), this.viewModel.getPipeline().description().texts().keySet());
    }

    @Test
    void theLineInsideABlockIsMarked() {
        this.viewModel.setPipeline(new Pipeline(new Station(Operation.TEXT_FILE), new Station(Operation.TO_LIST)));
        this.viewModel.stepForward();
        assertEquals(0, this.viewModel.currentStationProperty().get());
        assertEquals(1, this.viewModel.currentLineProperty().get());
    }

    @Test
    void whatIsPrintedIsShown() {
        this.viewModel.setPipeline(new Pipeline(new Station(Operation.NUMBERS).with(Parameter.VALUES, "4, 7"),
                new Station(Operation.FOR_EACH)));
        assertEquals("", this.viewModel.resultProperty().get());
        this.viewModel.toEnd();
        assertEquals("4\n7", this.viewModel.resultProperty().get());
    }

    /// The threads add up squares; the intermediate result is only a single number once all of them are combined.
    @Test
    void partialResultsStaySeparateUntilTheyAreCombined() {
        this.viewModel.setPipeline(Example.PARALLEL_SUM.load());
        final var recording = this.viewModel.runProperty().get().recording().orElseThrow();
        for (var step = 1; step <= recording.steps().size(); step++) {
            this.viewModel.stepForward();
            final var consumed = recording.steps().subList(0, step).stream()
                    .filter(done -> done.kind() == Step.Kind.CONSUME)
                    .mapToInt(done -> (Integer) done.token().orElseThrow().value()).sum();
            final var shown = this.viewModel.resultProperty().get().lines().mapToInt(Integer::parseInt).toArray();
            assertEquals(consumed, IntStream.of(shown).sum());
            assertEquals(Math.max(1, Snapshot.of(recording, step).partialResults().size()), shown.length);
        }
        assertEquals("120", this.viewModel.resultProperty().get());
    }

    @Test
    void movesAStationOverSeveralOthers() {
        this.viewModel.setPipeline(new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.SORTED),
                new Station(Operation.DISTINCT), new Station(Operation.PEEK), new Station(Operation.TO_LIST)));
        this.viewModel.moveStation(1, 1);
        assertFalse(this.viewModel.undoableProperty().get());

        this.viewModel.moveStation(1, 3);
        assertEquals(List.of(Operation.NUMBERS, Operation.DISTINCT, Operation.PEEK, Operation.SORTED,
                Operation.TO_LIST), this.viewModel.getPipeline().stations().stream().map(Station::operation).toList());
        assertEquals(3, this.viewModel.selectedProperty().get());
        this.viewModel.moveStation(3, 4);
        this.viewModel.undo();
        assertFalse(this.viewModel.undoableProperty().get());
    }

    @Test
    void tracksAnElementUntilThePipelineChanges() {
        this.viewModel.setPipeline(NUMBERS);
        final var source = this.viewModel.runProperty().get().recording().orElseThrow().source();
        this.viewModel.track(source.getFirst().id());
        this.viewModel.toEnd();
        assertEquals(source.getFirst().id(), this.viewModel.trackProperty().get().orElseThrow().token().id());

        this.viewModel.track(source.getLast().id());
        assertEquals(source.getLast().id(), this.viewModel.trackProperty().get().orElseThrow().token().id());
        this.viewModel.track(source.getLast().id());
        assertEquals(Optional.empty(), this.viewModel.trackProperty().get());

        this.viewModel.track(source.getLast().id());
        this.viewModel.clearSelection();
        assertEquals(Optional.empty(), this.viewModel.trackProperty().get());
        this.viewModel.track(source.getLast().id());
        this.viewModel.runAgain();
        assertEquals(Optional.empty(), this.viewModel.trackProperty().get());
    }

    @Test
    void theZoomFollowsTheWindowUntilTheUserChoosesOne() {
        this.viewModel.adaptZoom(0.8);
        assertEquals(0.8, this.viewModel.zoomProperty().get());
        this.viewModel.adaptZoom(0.1);
        assertEquals(0.7, this.viewModel.zoomProperty().get());
        this.viewModel.adaptZoom(3);
        assertEquals(1, this.viewModel.zoomProperty().get());

        this.viewModel.zoomIn();
        this.viewModel.adaptZoom(0.8);
        assertEquals(1.15, this.viewModel.zoomProperty().get());
        this.viewModel.setPipeline(NUMBERS);
        this.viewModel.adaptZoom(0.8);
        assertEquals(0.8, this.viewModel.zoomProperty().get());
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
        final var settings = new Settings(Optional.of(window), Appearance.DARK, Speed.FAST,
                List.of(Path.of("a.streams")));
        final var viewModel = new MainViewModel(new TestDialogs());

        viewModel.applySettings(settings);

        assertEquals(settings, viewModel.getSettings(window));
    }
}
