package name.ulbricht.streams.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Spliterator;
import java.util.stream.Gatherers;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnalysisTest {

    private static final Station NUMBERS = new Station(Operation.NUMBERS);
    private static final Station RANGE = new Station(Operation.RANGE);

    @Test
    void typesFollowTheStations() {
        final var analysis = Analysis.of(new Pipeline(new Station(Operation.PERSONS),
                function(Operation.MAP, "personPets"), function(Operation.FLAT_MAP, "elements"),
                function(Operation.MAP, "petName"),
                new Station(Operation.TO_LIST)));

        assertTrue(analysis.isRunnable());
        assertEquals(List.of("Person", "List<Pet>", "Pet", "String"), analysis.stations().stream()
                .flatMap(finding -> finding.output().stream()).map(ValueType::javaName).toList());
        assertTrue(analysis.stations().getLast().output().isEmpty());
    }

    @Test
    void onlyTheFirstWrongStationIsReported() {
        final var analysis = Analysis.of(new Pipeline(NUMBERS, function(Operation.FILTER, "startsWith"),
                function(Operation.MAP, "length"), new Station(Operation.TO_LIST)));

        assertFalse(analysis.isRunnable());
        assertEquals(Optional.of(new Problem(Problem.Kind.WRONG_TYPE, Optional.of(Parameter.FUNCTION))),
                analysis.stations().get(1).problem());
        assertEquals(1, analysis.stations().stream().filter(finding -> finding.problem().isPresent()).count());
    }

    @Test
    void invalidValuesAreReported() {
        assertEquals(Parameter.VALUES, invalid(NUMBERS.with(Parameter.VALUES, "1, x")));
        assertEquals(Parameter.TO, invalid(RANGE.with(Parameter.TO, "")));
        assertEquals(Parameter.COUNT, invalid(NUMBERS, new Station(Operation.LIMIT).with(Parameter.COUNT, "-1")));
        assertEquals(Parameter.FUNCTION, invalid(NUMBERS, function(Operation.MAP, "even")));
        assertEquals(Parameter.ARGUMENT, invalid(NUMBERS,
                function(Operation.FILTER, "greaterThan").with(Parameter.ARGUMENT, "many")));
    }

    @Test
    void aKeyNeedsANaturalOrder() {
        final var persons = new Station(Operation.PERSONS);
        assertFalse(Analysis.of(new Pipeline(persons, new Station(Operation.SORTED))).isRunnable());
        assertTrue(Analysis.of(new Pipeline(persons, function(Operation.SORTED, "personAge"))).isRunnable());
        assertFalse(Analysis.of(new Pipeline(function(Operation.ITERATE, "toHex"))).isRunnable());
    }

    @Test
    void collectorsCheckAllTheirFunctions() {
        final var words = new Station(Operation.WORDS);
        assertFalse(Analysis.of(new Pipeline(NUMBERS, new Station(Operation.JOINING))).isRunnable());
        assertTrue(Analysis.of(new Pipeline(words, new Station(Operation.JOINING))).isRunnable());
        assertFalse(Analysis.of(new Pipeline(words, new Station(Operation.SUMMING))).isRunnable());
        assertTrue(Analysis.of(new Pipeline(words, function(Operation.SUMMING, "length"))).isRunnable());

        final var grouping = function(Operation.GROUPING_BY, "length").with(Parameter.DOWNSTREAM, "summing");
        final var analysis = Analysis.of(new Pipeline(words, grouping));
        assertEquals(Optional.of(new Problem(Problem.Kind.WRONG_TYPE, Optional.of(Parameter.DOWNSTREAM))),
                analysis.stations().getLast().problem());
        assertTrue(Analysis.of(new Pipeline(words, grouping.with(Parameter.DOWNSTREAM_FUNCTION, "length")))
                .isRunnable());
        assertEquals(Parameter.DOWNSTREAM_FUNCTION,
                invalid(words, grouping.with(Parameter.DOWNSTREAM_FUNCTION, "plus")));
        assertEquals(Parameter.SIZE, invalid(words, new Station(Operation.WINDOW_FIXED).with(Parameter.SIZE, "0")));
        assertEquals(Parameter.SIZE,
                invalid(words, new Station(Operation.WINDOW_FIXED).with(Parameter.SIZE, "2147483647")));
    }

    @Test
    void anIntStreamIsAnotherKindOfStream() {
        final var toInt = new Station(Operation.MAP_TO_INT);
        final var pipeline = new Pipeline(NUMBERS, toInt, new Station(Operation.MAP),
                function(Operation.MAP_TO_OBJ, "toHex"), new Station(Operation.TO_LIST));
        assertEquals(List.of("Stream<Integer>", "IntStream", "IntStream", "Stream<String>"), Analysis.of(pipeline)
                .stations().stream().flatMap(finding -> finding.output().stream()).map(ValueType::streamName).toList());

        assertEquals(Problem.Kind.NOT_FOR_INT_STREAM, problemOf(toInt, new Station(Operation.TO_LIST)).kind());
        assertEquals(Problem.Kind.NOT_FOR_INT_STREAM, problemOf(toInt, new Station(Operation.SCAN)).kind());
        assertEquals(Problem.Kind.NOT_FOR_INT_STREAM, problemOf(toInt, new Station(Operation.TEEING)).kind());
        assertEquals(Problem.Kind.ONLY_FOR_INT_STREAM, problemOf(new Station(Operation.SUM)).kind());
        assertEquals(Optional.of(Parameter.DESCENDING), problemOf(toInt,
                new Station(Operation.SORTED).with(Parameter.DESCENDING, "true")).parameter());
        assertEquals(Optional.of(Parameter.FUNCTION), problemOf(toInt, function(Operation.MAP, "toHex"))
                .parameter());
        assertTrue(Analysis.of(new Pipeline(NUMBERS, toInt, new Station(Operation.BOXED), new Station(Operation.SCAN),
                new Station(Operation.TO_LIST))).isRunnable());
    }

    @Test
    void resultsOfAnIntStreamAreNoObjects() {
        final var types = Map.of(Operation.SUM, "int", Operation.REDUCE, "int", Operation.AVERAGE, "OptionalDouble",
                Operation.MAX, "OptionalInt", Operation.FIND_ANY, "OptionalInt", Operation.COUNT, "long");
        types.forEach((operation, type) -> {
            final var pipeline = new Pipeline(NUMBERS, new Station(Operation.MAP_TO_INT), new Station(operation));
            assertEquals(Optional.of(type), Analysis.of(pipeline).resultType(pipeline));
        });
    }

    @Test
    void aGroupCanFilterAndFlatten() {
        final var pets = new Pipeline(new Station(Operation.PERSONS), function(Operation.GROUPING_BY, "city")
                .with(Parameter.DOWNSTREAM_FUNCTION, "pets"));
        assertEquals(Optional.of("Map<String, List<Pet>>"), Analysis.of(pets).resultType(pets));
        final var persons = new Pipeline(new Station(Operation.PERSONS), function(Operation.GROUPING_BY, "city")
                .with(Parameter.DOWNSTREAM_FUNCTION, "hasPets"));
        assertEquals(Optional.of("Map<String, List<Person>>"), Analysis.of(persons).resultType(persons));
        assertEquals(Parameter.DOWNSTREAM_FUNCTION, invalid(NUMBERS, new Station(Operation.GROUPING_BY)
                .with(Parameter.DOWNSTREAM_FUNCTION, "greaterThan")));
    }

    @Test
    void aPipelineNeedsASourceButNoTerminalOperation() {
        assertTrue(Analysis.of(new Pipeline(NUMBERS)).isRunnable());
        assertFalse(Analysis.of(new Pipeline()).isRunnable());
        final var analysis = Analysis.of(new Pipeline(new Station(Operation.DISTINCT)));
        assertEquals(Problem.Kind.NO_SOURCE, analysis.stations().getFirst().problem().orElseThrow().kind());
    }

    @Test
    void characteristicsAreThoseOfTheRealStream() {
        final var streams = Map.<List<Station>, Stream<Integer>>ofEntries(
                Map.entry(List.of(NUMBERS), Stream.of(1, 2, 3)),
                Map.entry(List.of(RANGE), IntStream.range(1, 11).boxed()),
                Map.entry(List.of(new Station(Operation.ITERATE)), Stream.iterate(1, x -> x + 1)),
                Map.entry(List.of(new Station(Operation.CONCAT_NUMBERS)), Stream.concat(Stream.of(1), Stream.of(2))),
                Map.entry(List.of(RANGE, new Station(Operation.FILTER)),
                        IntStream.range(1, 11).boxed().filter(x -> x % 2 == 0)),
                Map.entry(List.of(RANGE, new Station(Operation.MAP)), IntStream.range(1, 11).boxed().map(x -> x * x)),
                Map.entry(List.of(RANGE, new Station(Operation.FLAT_MAP)),
                        IntStream.range(1, 11).boxed().flatMap(Stream::of)),
                Map.entry(List.of(RANGE, new Station(Operation.MAP_MULTI)),
                        IntStream.range(1, 11).boxed().<Integer>mapMulti((x, sink) -> sink.accept(x))),
                Map.entry(List.of(RANGE, new Station(Operation.PEEK)), IntStream.range(1, 11).boxed().peek(_ -> { })),
                Map.entry(List.of(NUMBERS, new Station(Operation.DISTINCT)), Stream.of(1, 2, 3).distinct()),
                Map.entry(List.of(NUMBERS, new Station(Operation.SORTED)), Stream.of(1, 2, 3).sorted()),
                Map.entry(List.of(RANGE, new Station(Operation.SORTED).with(Parameter.DESCENDING, "true")),
                        IntStream.range(1, 11).boxed().sorted(Comparator.reverseOrder())),
                Map.entry(List.of(RANGE, new Station(Operation.LIMIT)), IntStream.range(1, 11).boxed().limit(3)),
                Map.entry(List.of(RANGE, new Station(Operation.SKIP)), IntStream.range(1, 11).boxed().skip(2)),
                Map.entry(List.of(RANGE, new Station(Operation.WINDOW_FIXED), function(Operation.MAP, "size")),
                        IntStream.range(1, 11).boxed().gather(Gatherers.windowFixed(3)).map(List::size)),
                Map.entry(List.of(RANGE, new Station(Operation.SCAN)),
                        IntStream.range(1, 11).boxed().gather(Gatherers.scan(() -> 0, Integer::sum))),
                Map.entry(List.of(RANGE, new Station(Operation.TAKE_WHILE)),
                        IntStream.range(1, 11).boxed().takeWhile(x -> x < 5)),
                Map.entry(List.of(RANGE, new Station(Operation.DROP_WHILE)),
                        IntStream.range(1, 11).boxed().dropWhile(x -> x < 5)));

        streams.forEach((stations, stream) -> assertEquals(characteristicsOf(stream.spliterator()),
                Analysis.of(new Pipeline(stations, false)).stations().getLast().characteristics(),
                stations.toString()));
    }

    @Test
    void characteristicsAreThoseOfTheRealIntStream() {
        final var toInt = new Station(Operation.MAP_TO_INT);
        final var sorted = new Station(Operation.SORTED);
        final var streams = Map.<List<Station>, IntStream>of(
                List.of(toInt), ints(),
                List.of(toInt, sorted), ints().sorted(),
                List.of(toInt, sorted, new Station(Operation.DISTINCT)), ints().sorted().distinct(),
                List.of(toInt, sorted, new Station(Operation.MAP)), ints().sorted().map(x -> x * x),
                List.of(toInt, sorted, new Station(Operation.LIMIT)), ints().sorted().limit(3),
                List.of(toInt, sorted, new Station(Operation.FLAT_MAP)), ints().sorted().flatMap(IntStream::of),
                List.of(toInt, sorted, new Station(Operation.TAKE_WHILE)), ints().sorted().takeWhile(x -> x < 5));
        streams.forEach((stations, stream) -> assertEquals(characteristicsOf(stream.spliterator()),
                characteristicsAfterRange(stations), stations.toString()));
        assertEquals(characteristicsOf(ints().sorted().boxed().spliterator()),
                characteristicsAfterRange(List.of(toInt, sorted, new Station(Operation.BOXED))));
        assertEquals(characteristicsOf(ints().sorted().mapToObj(String::valueOf).spliterator()),
                characteristicsAfterRange(List.of(toInt, sorted, new Station(Operation.MAP_TO_OBJ))));
    }

    private static IntStream ints() {
        return IntStream.range(1, 11).boxed().mapToInt(x -> x);
    }

    private static Set<Characteristic> characteristicsAfterRange(final List<Station> stations) {
        final var all = new ArrayList<>(List.of(RANGE));
        all.addAll(stations);
        return Analysis.of(new Pipeline(all, false)).stations().getLast().characteristics();
    }

    private static Set<Characteristic> characteristicsOf(final Spliterator<?> spliterator) {
        final var characteristics = EnumSet.noneOf(Characteristic.class);
        Map.of(Characteristic.ORDERED, Spliterator.ORDERED, Characteristic.SIZED, Spliterator.SIZED,
                Characteristic.SORTED, Spliterator.SORTED, Characteristic.DISTINCT, Spliterator.DISTINCT)
                .forEach((characteristic, flag) -> {
                    if (spliterator.hasCharacteristics(flag)) {
                        characteristics.add(characteristic);
                    }
                });
        return characteristics;
    }

    private static Problem problemOf(final Station... stations) {
        final var all = new ArrayList<>(List.of(NUMBERS));
        all.addAll(List.of(stations));
        return Analysis.of(new Pipeline(all, false)).stations().getLast().problem().orElseThrow();
    }

    private static Station function(final Operation operation, final String id) {
        return new Station(operation).with(Parameter.FUNCTION, id);
    }

    private static Parameter invalid(final Station... stations) {
        final var problem = Analysis.of(new Pipeline(stations)).stations().getLast().problem().orElseThrow();
        assertEquals(Problem.Kind.INVALID_VALUE, problem.kind());
        return problem.parameter().orElseThrow();
    }
}
