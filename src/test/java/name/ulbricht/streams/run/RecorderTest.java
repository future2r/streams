package name.ulbricht.streams.run;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecorderTest {

    private static final Station NUMBERS = new Station(Operation.NUMBERS);
    private static final Station TO_LIST = new Station(Operation.TO_LIST);

    @Test
    void elementsRunThroughOneByOneAndWaitInSorted() {
        final var recording = record(NUMBERS, new Station(Operation.FILTER), new Station(Operation.MAP),
                new Station(Operation.SORTED).with(Parameter.DESCENDING, "true"), limit(2), TO_LIST);

        assertEquals(Optional.of(List.of(64, 36)), recording.result());
        assertEquals("""
                E0:7 D1:7 E0:2 E1:2 E2:4 H3:4 E0:9 D1:9 E0:4 E1:4 E2:16 H3:16 E0:6 E1:6 E2:36 H3:36 E0:3 D1:3 \
                E0:8 E1:8 E2:64 H3:64 E3:64 E4:64 C5:64 E3:36 E4:36 C5:36 R5""", steps(recording));
    }

    @Test
    void sortedElementsDoNotWaitAgain() {
        final var sorted = new Station(Operation.SORTED);
        assertEquals("E0:1 E1:1 E2:1 C3:1 E0:2 E1:2 E2:2 C3:2 R3",
                steps(record(new Station(Operation.RANGE), sorted, limit(2), TO_LIST)));
        assertEquals("E0:2 H1:2 E0:1 H1:1 E1:1 E2:1 C3:1 E1:2 E2:2 C3:2 R3",
                steps(record(numbers("2, 1"), sorted, sorted, TO_LIST)));
        assertEquals("E0:1 H1:1 E0:2 H1:2 E1:2 C2:2 E1:1 C2:1 R2",
                steps(record(new Station(Operation.RANGE).with(Parameter.TO, "3"),
                        sorted.with(Parameter.DESCENDING, "true"), TO_LIST)));
    }

    @Test
    void anElementKeepsTheOriginOfItsSource() {
        final var recording = record(NUMBERS, new Station(Operation.MAP), TO_LIST);

        final var squared = recording.steps().get(4).token().orElseThrow();
        assertEquals(4, squared.value());
        assertEquals(List.of(1), squared.origins());
        assertEquals(List.of(recording.source().get(1).id()), squared.inputs());
    }

    @Test
    void anEndlessSourceIsAskedOnlyAsOftenAsNeeded() {
        final var recording = record(new Station(Operation.ITERATE), new Station(Operation.FILTER), limit(2), TO_LIST);

        assertEquals(Optional.of(List.of(2, 4)), recording.result());
        assertEquals(4, recording.steps().stream().filter(step -> step.kind() == Step.Kind.EMIT && step.station() == 0)
                .count());
        assertFalse(recording.truncated());
    }

    @Test
    void longSourcesAreCut() {
        final var endless = record(new Station(Operation.ITERATE), new Station(Operation.COUNT));
        assertTrue(endless.truncated());
        assertEquals(Optional.of(200L), endless.result());

        final var exact = record(new Station(Operation.ITERATE), limit(200), TO_LIST);
        assertFalse(exact.truncated());

        final var range = new Station(Operation.RANGE).with(Parameter.FROM, "0");
        final var huge = record(range.with(Parameter.TO, "2147483647"), TO_LIST);
        assertTrue(huge.truncated());
        assertEquals(200, huge.source().size());
        assertFalse(record(range.with(Parameter.TO, "200"), TO_LIST).truncated());
        assertEquals(0, record(range.with(Parameter.TO, "-5"), TO_LIST).source().size());
    }

    @Test
    void aRunThatIsTooLongIsStopped() {
        final var recording = record(NUMBERS.with(Parameter.VALUES, "2000000000"), new Station(Operation.FLAT_MAP),
                new Station(Operation.COUNT));

        assertEquals(Recording.Ending.STOPPED, recording.ending());
        assertTrue(recording.result().isEmpty());
        assertEquals(Step.Kind.CONSUME, recording.steps().getLast().kind());
    }

    @Test
    void withoutTerminalOperationNothingHappens() {
        final var recording = record(NUMBERS, new Station(Operation.MAP));

        assertEquals(Recording.Ending.NOT_STARTED, recording.ending());
        assertEquals(List.of(), recording.steps());
        assertEquals(7, recording.source().size());
    }

    @Test
    void countSkipsAKnownNumberOfElements() {
        final var known = record(NUMBERS, new Station(Operation.MAP), new Station(Operation.COUNT));
        assertEquals("R2", steps(known));
        assertEquals(Optional.of(7L), known.result());

        final var unknown = record(numbers("1, 2"), new Station(Operation.FILTER), new Station(Operation.COUNT));
        assertEquals("E0:1 D1:1 E0:2 E1:2 C2:2 R2", steps(unknown));
    }

    @Test
    void elementsThatAreNotPassedOnAreDropped() {
        assertEquals("E0:3 E1:3 C2:3 E0:3 D1:3 E0:1 E1:1 C2:1 R2",
                steps(record(numbers("3, 3, 1"), new Station(Operation.DISTINCT), TO_LIST)));
        assertEquals("E0:1 D1:1 E0:2 D1:2 E0:3 E1:3 C2:3 R2",
                steps(record(numbers("1, 2, 3"), new Station(Operation.SKIP), TO_LIST)));
        assertEquals("E0:1 E1:1 C2:1 E0:9 D1:9 R2",
                steps(record(numbers("1, 9, 2"), new Station(Operation.TAKE_WHILE), TO_LIST)));
        assertEquals("E0:1 D1:1 E0:9 E1:9 C2:9 E0:2 E1:2 C2:2 R2",
                steps(record(numbers("1, 9, 2"), new Station(Operation.DROP_WHILE), TO_LIST)));
        assertEquals("E0:0 D1:0 E0:2 E1:1 C2:1 E1:2 C2:2 R2",
                steps(record(numbers("0, 2"), new Station(Operation.FLAT_MAP), TO_LIST)));
        assertEquals("E0:0 D1:0 E0:2 E1:1 C2:1 E1:2 C2:2 R2",
                steps(record(numbers("0, 2"), new Station(Operation.MAP_MULTI), TO_LIST)));
    }

    @Test
    void terminalOperationsStopEarly() {
        assertEquals("E0:7 C1:7 E0:2 C1:2 R1", steps(record(NUMBERS, new Station(Operation.ANY_MATCH))));
        assertEquals("E0:7 C1:7 R1", steps(record(NUMBERS, new Station(Operation.FIND_FIRST))));
        assertEquals("R1", steps(record(numbers(""), new Station(Operation.FIND_FIRST))));
    }

    @Test
    void terminalOperationsReturnTheirResult() {
        assertEquals(Optional.of(39), record(NUMBERS, new Station(Operation.REDUCE)).result());
        assertEquals(Optional.of(Optional.of(2)), record(NUMBERS, new Station(Operation.MIN)).result());
        assertEquals(Optional.of(Optional.of(9)), record(NUMBERS, new Station(Operation.MAX)).result());
        assertEquals(Optional.of(false), record(NUMBERS, new Station(Operation.ALL_MATCH)).result());
        assertEquals(Optional.of(false), record(NUMBERS, new Station(Operation.NONE_MATCH)).result());
        assertEquals(Optional.of(Optional.empty()), record(numbers(""), new Station(Operation.FIND_ANY)).result());
        assertEquals(Optional.empty(), record(NUMBERS, new Station(Operation.FOR_EACH)).result());
    }

    @Test
    void concatPutsOneSourceBehindTheOther() {
        final var recording = record(new Station(Operation.CONCAT_NUMBERS), TO_LIST);

        assertEquals(Optional.of(List.of(1, 2, 3, 10, 20, 30)), recording.result());
        assertEquals(List.of(3), recording.source().get(3).origins());
    }

    @Test
    void aBrokenPipelineIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> record(new Station(Operation.MAP)));
    }

    private static Recording record(final Station... stations) {
        return Recorder.record(new Pipeline(stations));
    }

    private static Station numbers(final String values) {
        return NUMBERS.with(Parameter.VALUES, values);
    }

    private static Station limit(final int count) {
        return new Station(Operation.LIMIT).with(Parameter.COUNT, String.valueOf(count));
    }

    /// Writes the steps briefly: the first letter of the kind, the station and the value.
    private static String steps(final Recording recording) {
        return recording.steps().stream().map(step -> step.kind().name().charAt(0) + "" + step.station()
                + step.token().map(token -> ":" + token.value()).orElse("")).collect(Collectors.joining(" "));
    }
}
