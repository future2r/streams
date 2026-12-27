package name.ulbricht.streams.run;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.stream.BaseStream;
import java.util.stream.Collectors;
import java.util.stream.Gatherers;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import name.ulbricht.streams.code.JavaCode;
import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Blocks;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Person;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.SampleFiles;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.Values;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Runs many random pipelines and compares their recordings with streams of the plain values.
class RandomPipelinesTest {

    private static final int COUNT = 4000;

    /// Parallel streams take longer, because their elements do.
    private static final int PARALLEL_COUNT = 1000;

    /// They stop early or do not look at the elements at all.
    private static final Set<Operation> NOT_TAKING_ALL = EnumSet.of(Operation.COUNT, Operation.FIND_FIRST,
            Operation.FIND_ANY, Operation.ANY_MATCH, Operation.ALL_MATCH, Operation.NONE_MATCH);

    /// Their result or the order of their elements is open in a parallel stream.
    private static final Set<Operation> UNDEFINED_IN_PARALLEL = EnumSet.of(Operation.FIND_ANY, Operation.FOR_EACH);

    private final Random random = new Random(27);

    @Test
    void elementsMoveInTheOrderOfTheRealStream() {
        var compared = 0;
        for (var i = 0; i < COUNT; i++) {
            final var pipeline = randomPipeline();
            final var recording = Recorder.record(pipeline);
            if (NOT_TAKING_ALL.contains(pipeline.terminal().orElseThrow().operation()) || recording.truncated()
                    || recording.ending() != Recording.Ending.COMPLETED) {
                continue;
            }
            final var expected = new ArrayList<String>();
            final var values = realStream(pipeline, expected).toList();
            // when its threads have finished is different every time
            if (pipeline.stations().stream().noneMatch(station -> station.operation() == Operation.MAP_CONCURRENT)) {
                assertEquals(expected, recording.steps().stream().filter(step -> step.kind() == Step.Kind.EMIT)
                        .map(step -> step.station() + ":" + step.token().orElseThrow().value()).toList(),
                        () -> JavaCode.of(pipeline).toString());
            }
            assertEquals(Terminals.evaluate(pipeline, values), recording.result());
            compared++;
        }
        assertTrue(compared > COUNT / 4);
    }

    @Test
    void aParallelStreamHasTheSameResult() {
        for (var i = 0; i < PARALLEL_COUNT; i++) {
            final var pipeline = randomPipeline();
            final var sequential = Recorder.record(pipeline);
            final var parallel = Recorder.record(new Pipeline(pipeline.stations(), true));
            if (sequential.ending() != Recording.Ending.COMPLETED || sequential.truncated()
                    || parallel.ending() == Recording.Ending.STOPPED
                    || UNDEFINED_IN_PARALLEL.contains(pipeline.terminal().orElseThrow().operation())) {
                continue;
            }
            assertEquals(sequential.result(), parallel.result(), () -> JavaCode.of(pipeline).toString());
        }
    }

    @Test
    void noElementGetsLostInASnapshot() {
        for (var i = 0; i < PARALLEL_COUNT; i++) {
            final var pipeline = new Pipeline(randomPipeline().stations(), i % 2 == 0);
            final var recording = Recorder.record(pipeline);
            if (recording.ending() != Recording.Ending.COMPLETED) {
                continue;
            }
            final var snapshot = Snapshot.of(recording, recording.steps().size() - 1);
            for (var station = 0; station < pipeline.stations().size(); station++) {
                final var state = snapshot.stations().get(station);
                final var message = JavaCode.of(pipeline) + "\nstation " + station + " " + state;
                assertEquals(List.of(), state.leaving(), message);
                if (station > 0) {
                    assertEquals(snapshot.stations().get(station - 1).passed(), state.received(), message);
                }
                final var operation = pipeline.stations().get(station).operation();
                if (station > 0 && !operation.isTransforming() && !operation.isTerminal()) {
                    assertEquals(state.received(), state.passed() + state.held().size() + state.dropped().size(),
                            message);
                }
            }
            assertEquals(recording.result(), Snapshot.of(recording, recording.steps().size()).result());
        }
    }

    private Pipeline randomPipeline() {
        while (true) {
            final var stations = new ArrayList<Station>();
            stations.add(randomSource());
            final var length = this.random.nextInt(5);
            for (var i = 0; i <= length; i++) {
                final var type = Analysis.of(new Pipeline(stations, false)).stations().getLast().output();
                final var last = i == length;
                final var operations = Arrays.stream(Operation.values()).filter(operation -> !operation.isSource()
                        && operation.isTerminal() == last && Analysis.accepts(operation, type.orElseThrow())).toList();
                final var operation = operations.get(this.random.nextInt(operations.size()));
                stations.add(randomFunction(Station.fitting(operation, type.orElseThrow()), stations));
            }
            final var pipeline = new Pipeline(stations, false);
            if (Analysis.of(pipeline).isRunnable()) {
                return pipeline;
            }
        }
    }

    private Station randomSource() {
        final var sources = Arrays.stream(Operation.values()).filter(Operation::isSource).toList();
        final var source = new Station(sources.get(this.random.nextInt(sources.size())));
        return source.operation() != Operation.NUMBERS ? source : source.with(Parameter.VALUES,
                this.random.ints(this.random.nextInt(9), -3, 12).mapToObj(String::valueOf)
                        .collect(Collectors.joining(",")));
    }

    private Station randomFunction(final Station station, final List<Station> before) {
        final var type = Analysis.of(new Pipeline(before, false)).stations().getLast().output().orElseThrow();
        final var blocks = Blocks.all().stream().filter(block -> station.operation().functionKind()
                .filter(kind -> kind == block.kind() && Analysis.accepts(station.operation(), block, type))
                .isPresent()).toList();
        if (blocks.isEmpty()) {
            return station;
        }
        final var block = blocks.get(this.random.nextInt(blocks.size()));
        return station.with(Parameter.FUNCTION, block.id()).with(Parameter.ARGUMENT, block.defaultArgument());
    }

    private static Stream<Object> realStream(final Pipeline pipeline, final List<String> log) {
        BaseStream<?, ?> stream = realSource(pipeline.stations().getFirst()).peek(value -> log.add("0:" + value));
        for (var i = 1; i < pipeline.stations().size() - 1; i++) {
            final var index = i;
            final var next = stream instanceof final IntStream ints ? append(ints, pipeline.stations().get(i))
                    : appendAny(object((Stream<?>) stream), pipeline.stations().get(i));
            stream = next instanceof final IntStream ints ? ints.peek(value -> log.add(index + ":" + value))
                    : object((Stream<?>) next).peek(value -> log.add(index + ":" + value));
        }
        return stream instanceof final IntStream ints ? object(ints.boxed()) : object((Stream<?>) stream);
    }

    private static BaseStream<?, ?> appendAny(final Stream<Object> stream, final Station station) {
        return station.operation() != Operation.MAP_TO_INT ? append(stream, station) : stream.mapToInt(value ->
                (Integer) station.function().orElseThrow().mapper(station.argument()).apply(value));
    }

    private static BaseStream<?, ?> append(final IntStream stream, final Station station) {
        final var function = station.function();
        final var argument = station.argument();
        return switch (station.operation()) {
            case FILTER -> stream.filter(function.orElseThrow().predicate(argument)::test);
            case MAP -> stream.map(value -> (Integer) function.orElseThrow().mapper(argument).apply(value));
            case MAP_TO_OBJ -> stream.mapToObj(value -> function.orElseThrow().mapper(argument).apply(value));
            case BOXED -> stream.boxed();
            case FLAT_MAP -> stream.flatMap(value -> function.orElseThrow().flattener(argument).apply(value)
                    .mapToInt(Integer.class::cast));
            case MAP_MULTI -> stream.mapMulti((value, sink) -> function.orElseThrow().flattener(argument).apply(value)
                    .forEach(element -> sink.accept((Integer) element)));
            case PEEK -> stream;
            case SORTED -> stream.sorted();
            case DISTINCT -> stream.distinct();
            case LIMIT -> stream.limit(station.number(Parameter.COUNT));
            case SKIP -> stream.skip(station.number(Parameter.COUNT));
            case TAKE_WHILE -> stream.takeWhile(function.orElseThrow().predicate(argument)::test);
            case DROP_WHILE -> stream.dropWhile(function.orElseThrow().predicate(argument)::test);
            default -> throw new IllegalArgumentException(station.toString());
        };
    }

    private static Stream<Object> realSource(final Station source) {
        return switch (source.operation()) {
            case NUMBERS -> Stream.of(Values.numbers(source.get(Parameter.VALUES)).orElseThrow().toArray());
            case WORDS -> Stream.of(Values.words(source.get(Parameter.VALUES)).toArray());
            case PERSONS -> Stream.of(Person.SAMPLES.toArray());
            // the natural order must stay known
            case RANGE -> object(IntStream.range(1, 11).boxed());
            case ITERATE -> Stream.iterate(1, source.function().orElseThrow().mapper(source.argument())::apply);
            case TEXT_FILE -> object(SampleFiles.TEXT.lines());
            case BINARY_FILE -> {
                final var bytes = SampleFiles.binary();
                yield object(IntStream.range(0, bytes.length).map(i -> bytes[i] & 0xFF).boxed().toList().stream());
            }
            case CONCAT_NUMBERS -> Stream.concat(Stream.of(1, 2, 3), Stream.of(10, 20, 30));
            case CONCAT_WORDS -> Stream.concat(Stream.of("Kiwi", "Mango", "Lime"),
                    Stream.of("Leek", "Carrot", "Onion"));
            default -> throw new IllegalArgumentException(source.toString());
        };
    }

    @SuppressWarnings("unchecked")
    private static Stream<Object> object(final Stream<?> stream) {
        return (Stream<Object>) stream;
    }

    private static Stream<Object> append(final Stream<Object> stream, final Station station) {
        final var function = station.function();
        final var argument = station.argument();
        return switch (station.operation()) {
            case FILTER -> stream.filter(function.orElseThrow().predicate(argument));
            case MAP -> stream.map(function.orElseThrow().mapper(argument));
            case FLAT_MAP -> stream.flatMap(function.orElseThrow().flattener(argument));
            case MAP_MULTI -> stream.mapMulti((value, sink) ->
                    function.orElseThrow().flattener(argument).apply(value).forEach(sink));
            case PEEK -> stream;
            case SORTED -> station.isNaturalOrder() ? stream.sorted()
                    : stream.sorted(Terminals.comparator(station));
            case DISTINCT -> stream.distinct();
            case LIMIT -> stream.limit(station.number(Parameter.COUNT));
            case SKIP -> stream.skip(station.number(Parameter.COUNT));
            case TAKE_WHILE -> stream.takeWhile(function.orElseThrow().predicate(argument));
            case DROP_WHILE -> stream.dropWhile(function.orElseThrow().predicate(argument));
            case WINDOW_FIXED -> object(stream.gather(Gatherers.windowFixed(station.number(Parameter.SIZE))));
            case WINDOW_SLIDING -> object(stream.gather(Gatherers.windowSliding(station.number(Parameter.SIZE))));
            case SCAN -> stream.gather(Gatherers.scan(function.orElseThrow()::identity, operator(station)));
            case FOLD -> stream.gather(Gatherers.fold(function.orElseThrow()::identity, operator(station)));
            case MAP_CONCURRENT -> stream.gather(Gatherers.mapConcurrent(station.number(Parameter.SIZE),
                    function.orElseThrow().mapper(argument)));
            default -> throw new IllegalArgumentException(station.toString());
        };
    }

    private static BinaryOperator<Object> operator(final Station station) {
        return Optional.of(station).flatMap(Station::function).orElseThrow().operator();
    }
}
