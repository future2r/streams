package name.ulbricht.streams.edit;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorTest {

    private static final Pipeline PIPELINE = new Pipeline(new Station(Operation.NUMBERS),
            new Station(Operation.FILTER), new Station(Operation.MAP), new Station(Operation.TO_LIST));

    @Test
    void anIntermediateOperationComesAfterTheSelectedStation() {
        final var change = Editor.add(PIPELINE, Optional.of(1), Operation.SORTED).orElseThrow();

        assertEquals(2, change.index());
        assertEquals(List.of(Operation.NUMBERS, Operation.FILTER, Operation.SORTED, Operation.MAP, Operation.TO_LIST),
                operations(change.pipeline()));
        assertEquals(3, Editor.add(PIPELINE, Optional.empty(), Operation.SORTED).orElseThrow().index());
        assertEquals(3, Editor.add(PIPELINE, Optional.of(3), Operation.SORTED).orElseThrow().index());
    }

    @Test
    void sourceAndTerminalOperationAreReplaced() {
        final var words = Editor.add(PIPELINE, Optional.of(2), Operation.WORDS).orElseThrow();
        assertEquals(0, words.index());
        assertEquals(4, words.pipeline().stations().size());
        assertTrue(Analysis.of(words.pipeline()).isRunnable(), "the functions fit the words");

        final var count = Editor.add(PIPELINE, Optional.empty(), Operation.COUNT).orElseThrow();
        assertEquals(3, count.index());
        assertEquals(Operation.COUNT, count.pipeline().stations().getLast().operation());
        assertEquals(4, count.pipeline().stations().size());
    }

    @Test
    void whatCannotBeAddedIsNot() {
        assertEquals(Optional.empty(), Editor.add(new Pipeline(), Optional.empty(), Operation.FILTER));
        assertEquals(Optional.empty(), Editor.add(PIPELINE, Optional.empty(), Operation.JOINING));
        final var full = new Pipeline(Collections.nCopies(Pipeline.MAX_STATIONS, new Station(Operation.PEEK)), false);
        assertEquals(Optional.empty(), Editor.add(full, Optional.empty(), Operation.NUMBERS));
        assertEquals(Pipeline.MAX_STATIONS, Editor.add(new Pipeline(full.stations().subList(1,
                Pipeline.MAX_STATIONS), false), Optional.empty(), Operation.NUMBERS).orElseThrow().pipeline()
                .stations().size());
    }

    @Test
    void onlyFunctionsThatDoNotFitAreReplaced() {
        final var changed = Editor.replace(PIPELINE, 2, new Station(Operation.MAP)
                .with(Parameter.FUNCTION, "toText"));
        final var lengths = Editor.add(changed, Optional.of(2), Operation.FILTER).orElseThrow().pipeline();
        assertEquals("even", lengths.stations().get(1).get(Parameter.FUNCTION));
        assertEquals("longerThan", lengths.stations().get(3).get(Parameter.FUNCTION));

        final var numbers = Editor.remove(lengths, 2);
        assertEquals("even", numbers.stations().get(2).get(Parameter.FUNCTION));
        assertTrue(Analysis.of(numbers).isRunnable());
    }

    @Test
    void groupsAreAdaptedToo() {
        final var groups = new Pipeline(new Station(Operation.PERSONS), new Station(Operation.GROUPING_BY)
                .with(Parameter.FUNCTION, "city").with(Parameter.DOWNSTREAM_FUNCTION, "personAge")
                .with(Parameter.DOWNSTREAM, "summing"));

        final var changed = Editor.add(groups, Optional.empty(), Operation.WORDS).orElseThrow().pipeline();

        assertTrue(Analysis.of(changed).isRunnable(), changed.toString());
    }

    @Test
    void onlyIntermediateOperationsMove() {
        assertEquals(List.of(Operation.NUMBERS, Operation.MAP, Operation.FILTER, Operation.TO_LIST),
                operations(Editor.move(PIPELINE, 1, 1).orElseThrow().pipeline()));
        assertEquals(Optional.empty(), Editor.move(PIPELINE, 1, -1));
        assertEquals(Optional.empty(), Editor.move(PIPELINE, 2, 1));
        assertEquals(Optional.empty(), Editor.move(PIPELINE, 0, 1));
        assertEquals(Optional.empty(), Editor.move(PIPELINE, 3, -1));
    }

    private static List<Operation> operations(final Pipeline pipeline) {
        return pipeline.stations().stream().map(Station::operation).toList();
    }
}
