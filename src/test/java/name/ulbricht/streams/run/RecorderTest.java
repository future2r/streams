package name.ulbricht.streams.run;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Records small pipelines. Many tests compare all steps in a short notation, for example `E0:7 D1:7 R2`:
///
/// - the first letter of the [Step.Kind]: **E**mit, **D**rop, **H**old, **C**onsume, **R**esult
/// - the index of the station where the step happens
/// - after the colon, the value of the element, if the step has one
///
/// The example reads: station 0 passes on the 7, station 1 drops it, and station 2 returns the result.
class RecorderTest {

    private static final Station NUMBERS = new Station(Operation.NUMBERS);
    private static final Station TO_LIST = new Station(Operation.TO_LIST);

    @Test
    void anIntStreamHasResultsOfItsOwn() {
        final var numbers = new Station(Operation.NUMBERS).with(Parameter.VALUES, "4, 1, 4");
        final var none = numbers.with(Parameter.VALUES, "");
        final var toInt = new Station(Operation.MAP_TO_INT);
        assertEquals(Optional.of(9),
                Recorder.record(new Pipeline(numbers, toInt, new Station(Operation.SUM))).result());
        assertEquals(Optional.of(OptionalDouble.of(3)),
                Recorder.record(new Pipeline(numbers, toInt, new Station(Operation.AVERAGE))).result());
        assertEquals(Optional.of(OptionalInt.of(1)),
                Recorder.record(new Pipeline(numbers, toInt, new Station(Operation.MIN))).result());
        assertEquals(Optional.of(OptionalInt.empty()),
                Recorder.record(new Pipeline(none, toInt, new Station(Operation.FIND_FIRST))).result());
    }

    @Test
    void aFilterInsideAGroupKeepsTheGroup() {
        final var numbers = new Station(Operation.NUMBERS).with(Parameter.VALUES, "3, 4");
        final var grouping = new Station(Operation.GROUPING_BY).with(Parameter.DOWNSTREAM_FUNCTION, "even");
        assertEquals(Optional.of(Map.of(0, List.of(), 1, List.of(4))),
                Recorder.record(new Pipeline(numbers, grouping)).result());
        assertEquals(Optional.of(Map.of(0, List.of(1, 2, 3), 1, List.of(1, 2, 3, 4))), Recorder.record(new Pipeline(
                numbers, grouping.with(Parameter.DOWNSTREAM_FUNCTION, "upTo"))).result());
    }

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
    void anEndlessSourceIsCut() {
        final var endless = record(new Station(Operation.ITERATE), new Station(Operation.COUNT));
        assertTrue(endless.truncated());
        assertEquals(Optional.of(200L), endless.result());

        final var exact = record(new Station(Operation.ITERATE), limit(200), TO_LIST);
        assertFalse(exact.truncated());
    }

    @Test
    void aLongRangeIsCut() {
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

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            DISTINCT   | 3, 3, 1 | E0:3 E1:3 C2:3 E0:3 D1:3 E0:1 E1:1 C2:1 R2
            SKIP       | 1, 2, 3 | E0:1 D1:1 E0:2 D1:2 E0:3 E1:3 C2:3 R2
            TAKE_WHILE | 1, 9, 2 | E0:1 E1:1 C2:1 E0:9 D1:9 R2
            DROP_WHILE | 1, 9, 2 | E0:1 D1:1 E0:9 E1:9 C2:9 E0:2 E1:2 C2:2 R2
            FLAT_MAP   | 0, 2    | E0:0 D1:0 E0:2 E1:1 C2:1 E1:2 C2:2 R2
            MAP_MULTI  | 0, 2    | E0:0 D1:0 E0:2 E1:1 C2:1 E1:2 C2:2 R2
            """)
    void elementsThatAreNotPassedOnAreDropped(final Operation operation, final String numbers,
            final String expected) {
        assertEquals(expected, steps(record(numbers(numbers), new Station(operation), TO_LIST)));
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
    void gatherersKeepWhatTheyNeed() {
        assertEquals("E0:1 H1:1 E0:2 H1:2 E1:[1, 2] C2:[1, 2] E0:3 H1:3 E1:[3] C2:[3] R2",
                steps(record(numbers("1, 2, 3"), window(Operation.WINDOW_FIXED), TO_LIST)));
        assertEquals("E0:1 H1:1 E0:2 H1:2 E1:[1, 2] C2:[1, 2] E0:3 H1:3 E1:[2, 3] C2:[2, 3] R2",
                steps(record(numbers("1, 2, 3"), window(Operation.WINDOW_SLIDING), TO_LIST)));
        assertEquals("E0:1 E1:1 C2:1 E0:2 E1:3 C2:3 R2",
                steps(record(numbers("1, 2"), new Station(Operation.SCAN), TO_LIST)));
        assertEquals("E0:1 H1:1 E0:2 H1:2 E1:3 C2:3 R2",
                steps(record(numbers("1, 2"), new Station(Operation.FOLD), TO_LIST)));

        final var concurrent = record(NUMBERS, new Station(Operation.MAP_CONCURRENT), TO_LIST);
        assertEquals(Optional.of(List.of(49, 4, 81, 16, 36, 9, 64)), concurrent.result());
        assertTrue(steps(concurrent).startsWith("E0:7 H1:7 E0:2 H1:2 E0:9 H1:9 E1:49 "), () -> steps(concurrent));
    }

    @Test
    void aWindowComesFromAllItsElements() {
        final var recording = record(numbers("1, 2"), window(Operation.WINDOW_FIXED), TO_LIST);
        final var window = recording.steps().get(4).token().orElseThrow();

        assertEquals(List.of(0, 1), window.origins());
        assertEquals(recording.source().stream().map(Token::id).toList(), window.inputs());
    }

    @Test
    void collectorsReturnTheirResult() {
        assertEquals(Optional.of(Map.of(0, List.of(9, 6, 3), 1, List.of(7, 4), 2, List.of(2, 8))),
                record(NUMBERS, new Station(Operation.GROUPING_BY)).result());
        assertEquals(Optional.of(Map.of(true, 4L, false, 3L)), record(NUMBERS,
                new Station(Operation.PARTITIONING_BY).with(Parameter.DOWNSTREAM, "counting")).result());
        assertEquals(Optional.of("39 / 7"), record(NUMBERS, new Station(Operation.TEEING)).result());
    }

    @Test
    void anElementThatOthersWereMadeFromCanStillBeDropped() {
        // the 6 of scan was made from the 3 that the filter discards
        assertEquals("E0:1 E1:1 D2:1 E0:2 E1:3 D2:3 E0:3 E1:6 E2:6 C3:6 R3", steps(record(numbers("1, 2, 3"),
                new Station(Operation.SCAN), new Station(Operation.FILTER), TO_LIST)));
    }

    @Test
    void aTextThatGrowsTooLongStopsTheRun() {
        final var append = new Station(Operation.SCAN).with(Parameter.FUNCTION, "append");
        final var recording = record(new Station(Operation.ITERATE),
                new Station(Operation.MAP).with(Parameter.FUNCTION, "toText"), append, append, append, append, TO_LIST);

        assertEquals(Recording.Ending.STOPPED, recording.ending());
    }

    @Test
    void elementsWithTheSameKeyShareAGroup() {
        final var toMap = new Station(Operation.TO_MAP).with(Parameter.FUNCTION, "firstLetter");
        final var recording = record(new Station(Operation.WORDS).with(Parameter.VALUES, "Lime, Kiwi, Leek"), toMap);
        final var groups = Terminals.groups(toMap, Snapshot.of(recording, recording.steps().size()).collected());

        assertEquals(List.of("L", "K"), groups.stream().map(Terminals.Group::key).toList());
        assertEquals(List.of("Lime", "Kiwi"), groups.stream().map(Terminals.Group::result).toList());
        assertEquals(2, groups.getFirst().tokens().size());
    }

    @Test
    void aFailedRunTellsWhy() {
        final var toMap = new Station(Operation.TO_MAP).with(Parameter.FUNCTION, "square");
        final var recording = record(numbers("1, 2, 1, 3"), toMap);

        assertEquals(Recording.Ending.FAILED, recording.ending());
        assertTrue(recording.failure().orElseThrow().startsWith("Duplicate key 1"));
        assertEquals("E0:1 C1:1 E0:2 C1:2 E0:1 C1:1", steps(recording));
        assertTrue(Snapshot.of(recording, 6).result().isEmpty());
        assertEquals(Optional.of(Map.of(1, 1, 4, 2)), Snapshot.of(recording, 5).result());
    }

    @Test
    void aParallelStreamSplitsItsSourceAndCombinesTheResults() {
        final var recording = recordParallel(new Station(Operation.RANGE).with(Parameter.TO, "17"),
                new Station(Operation.FILTER), new Station(Operation.MAP), new Station(Operation.REDUCE));

        assertEquals(Optional.of(816), recording.result());
        final var splits = recording.steps().stream().filter(step -> step.kind() == Step.Kind.SPLIT).count();
        assertEquals(splits, recording.steps().stream().filter(step -> step.kind() == Step.Kind.COMBINE).count());
        assertEquals(2 * splits + 1, recording.parts().size());
        for (final var part : recording.parts()) {
            final var halves = recording.parts().stream().filter(half -> half.parent() == part.id()).toList();
            if (!halves.isEmpty()) {
                assertEquals(List.of(part.from(), halves.getLast().from(), part.to()),
                        List.of(halves.getFirst().from(), halves.getFirst().to(), halves.getLast().to()));
            }
        }
        final var last = Snapshot.of(recording, recording.steps().size() - 1);
        assertEquals(1, last.partialResults().size());
        assertEquals(Optional.of(816), last.partialResults().values().iterator().next().result());
    }

    @Test
    void aParallelRunCanFailOrBeStopped() {
        final var toMap = new Station(Operation.TO_MAP).with(Parameter.FUNCTION, "square");
        final var failed = recordParallel(numbers("1, 1"), toMap);
        assertTrue(failed.failure().orElseThrow().startsWith("Duplicate key 1"));

        final var stopped = recordParallel(numbers("2000000000, 2000000000"), new Station(Operation.FLAT_MAP),
                new Station(Operation.COUNT));
        assertEquals(Recording.Ending.STOPPED, stopped.ending());
    }

    @Test
    void aBrokenPipelineIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> record(new Station(Operation.MAP)));
    }

    private static Recording record(final Station... stations) {
        return Recorder.record(new Pipeline(stations));
    }

    private static Recording recordParallel(final Station... stations) {
        return Recorder.record(new Pipeline(List.of(stations), true));
    }

    private static Station numbers(final String values) {
        return NUMBERS.with(Parameter.VALUES, values);
    }

    private static Station window(final Operation operation) {
        return new Station(operation).with(Parameter.SIZE, "2");
    }

    private static Station limit(final int count) {
        return new Station(Operation.LIMIT).with(Parameter.COUNT, String.valueOf(count));
    }

    /// Writes the steps in the notation that is explained at this class.
    private static String steps(final Recording recording) {
        return recording.steps().stream().map(step -> step.kind().name().charAt(0) + "" + step.station()
                + step.token().map(token -> ":" + token.value()).orElse("")).collect(Collectors.joining(" "));
    }
}
