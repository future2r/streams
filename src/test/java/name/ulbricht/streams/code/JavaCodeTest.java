package name.ulbricht.streams.code;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.spi.ToolProvider;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Blocks;
import name.ulbricht.streams.model.Downstream;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.ValueType;
import name.ulbricht.streams.run.Recorder;
import name.ulbricht.streams.run.Recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaCodeTest {

    /// The stations that lead to elements of a type.
    private static final Map<ValueType, List<Station>> SOURCES = Map.of(
            ValueType.INTEGER, List.of(new Station(Operation.NUMBERS)),
            ValueType.INT, List.of(new Station(Operation.NUMBERS), new Station(Operation.MAP_TO_INT)),
            ValueType.STRING, List.of(new Station(Operation.WORDS)),
            ValueType.PERSON, List.of(new Station(Operation.PERSONS)),
            ValueType.PET, List.of(new Station(Operation.PERSONS), function(Operation.FLAT_MAP, "pets")),
            ValueType.listOf(ValueType.PET),
            List.of(new Station(Operation.PERSONS), function(Operation.MAP, "personPets")),
            ValueType.listOf(ValueType.INTEGER),
            List.of(new Station(Operation.NUMBERS), new Station(Operation.WINDOW_FIXED)),
            ValueType.listOf(ValueType.STRING),
            List.of(new Station(Operation.WORDS), new Station(Operation.WINDOW_SLIDING)));

    @Test
    void everyStationIsOneLine() {
        final var pipeline = new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.FILTER),
                new Station(Operation.SORTED).with(Parameter.DESCENDING, "true"), new Station(Operation.TO_LIST));

        assertEquals("""
                var result = Stream.of(7, 2, 9, 4, 6, 3, 8)
                        .filter(x -> x % 2 == 0)
                        .sorted(Comparator.reverseOrder())
                        .toList();""", JavaCode.of(pipeline).toString());
    }

    @Test
    void gatherersAndCollectorsAreWrapped() {
        final var pipeline = new Pipeline(List.of(new Station(Operation.NUMBERS), new Station(Operation.SCAN),
                new Station(Operation.GROUPING_BY).with(Parameter.DOWNSTREAM, "counting")), true);

        assertEquals("""
                var result = Stream.of(7, 2, 9, 4, 6, 3, 8).parallel()
                        .gather(Gatherers.scan(() -> 0, Integer::sum))
                        .collect(Collectors.groupingBy(x -> x % 3, Collectors.counting()));""",
                JavaCode.of(pipeline).toString());
    }

    @Test
    void anIntStreamHasMethodsOfItsOwn() {
        final var numbers = new Station(Operation.NUMBERS).with(Parameter.VALUES, "1, 2");
        final var toInt = new Station(Operation.MAP_TO_INT);
        assertEquals("""
                var result = Stream.of(1, 2)
                        .mapToInt(x -> x)
                        .flatMap(x -> IntStream.rangeClosed(1, x))
                        .sorted()
                        .max();""", JavaCode.of(new Pipeline(numbers, toInt, new Station(Operation.FLAT_MAP),
                            new Station(Operation.SORTED), new Station(Operation.MAX))).toString());
        final var grouping = new Station(Operation.GROUPING_BY).with(Parameter.DOWNSTREAM_FUNCTION, "even")
                .with(Parameter.DOWNSTREAM, "summing");
        assertEquals("""
                var result = Stream.of(1, 2)
                        .collect(Collectors.groupingBy(x -> x % 3,
                                Collectors.filtering(x -> x % 2 == 0, Collectors.summingInt(x -> x))));""",
                JavaCode.of(new Pipeline(numbers, grouping)).toString());
    }

    @Test
    void withoutResultThereIsNoVariableForIt() {
        final var source = new Station(Operation.NUMBERS).with(Parameter.VALUES, "");
        assertEquals("Stream.<Integer>of()\n        .forEach(System.out::println);",
                JavaCode.of(new Pipeline(source, new Station(Operation.FOR_EACH))).toString());
        assertEquals("var stream = Stream.<Integer>of();", JavaCode.of(new Pipeline(source)).toString());
    }

    @Test
    void aFileIsClosed() {
        final var lines = new Pipeline(new Station(Operation.TEXT_FILE).with(Parameter.PATH, "C:\\a.txt"),
                new Station(Operation.LIMIT), new Station(Operation.COUNT));
        assertEquals("""
                try (var lines = Files.lines(Path.of("C:\\\\a.txt"))) {
                    var result = lines
                            .limit(3)
                            .count();
                }""", JavaCode.of(lines).toString());
        assertEquals("""
                var bytes = Files.readAllBytes(Path.of("sample.png"));
                var stream = IntStream.range(0, bytes.length).map(i -> bytes[i] & 0xFF).boxed();""",
                JavaCode.of(new Pipeline(new Station(Operation.BINARY_FILE))).toString());
    }

    /// Compiles and runs the code of every operation with every block, and compares it with the recording.
    @Test
    void theCodeDoesWhatTheRecordingShows(@TempDir final Path folder) throws Exception {
        final var pipelines = new LinkedHashMap<String, Pipeline>();
        for (final var pipeline : allPipelines()) {
            pipelines.put("Program" + pipelines.size(), pipeline);
        }
        final var arguments = new ArrayList<>(List.of("-d", folder.toString(), "-encoding", "UTF-8"));
        for (final var program : pipelines.entrySet()) {
            final var file = folder.resolve(program.getKey() + ".java");
            Files.writeString(file, JavaCode.program(program.getValue()));
            arguments.add(file.toString());
        }
        final var messages = new StringWriter();
        final var writer = new PrintWriter(messages);
        final var exitCode = ToolProvider.findFirst("javac").orElseThrow()
                .run(writer, writer, arguments.toArray(String[]::new));
        assertEquals(0, exitCode, messages.toString());

        try (var loader = new URLClassLoader(new URL[] {folder.toUri().toURL()})) {
            for (final var program : pipelines.entrySet()) {
                final var expected = expectedOutput(Recorder.record(program.getValue()));
                // the order in a map or set of persons is different in every run
                assertEquals(sorted(expected), sorted(run(loader.loadClass(program.getKey()))),
                        () -> JavaCode.of(program.getValue()).toString());
            }
        }
    }

    private static String expectedOutput(final Recording recording) {
        if (recording.ending() == Recording.Ending.FAILED) {
            return recording.failure().orElseThrow();
        }
        // without a result, the program prints the elements
        return recording.result().map(result -> result + "\n").orElseGet(() -> recording.source().stream()
                .map(token -> token.value() + "\n").collect(Collectors.joining()));
    }

    private static String sorted(final String text) {
        return text.chars().sorted().mapToObj(Character::toString).collect(Collectors.joining());
    }

    private static List<Pipeline> allPipelines() {
        final var pipelines = new ArrayList<Pipeline>();
        for (final var operation : Operation.values()) {
            // it prints the elements in between, which the recording shows in its own way
            if (operation == Operation.PEEK) {
                continue;
            }
            for (final var station : variants(operation)) {
                if (operation.isSource()) {
                    pipelines.addAll(pipelinesFrom(station));
                } else {
                    SOURCES.values().forEach(source -> pipelines.addAll(pipelinesWith(source, station)));
                }
            }
        }
        assertTrue(pipelines.size() > 100);
        return pipelines;
    }

    private static List<Pipeline> pipelinesFrom(final Station source) {
        final var limited = new Pipeline(source, new Station(Operation.LIMIT), new Station(Operation.TO_LIST));
        // an endless source needs the limit
        return source.operation() == Operation.ITERATE ? List.of(limited)
                : List.of(limited, new Pipeline(source, new Station(Operation.FOR_EACH)));
    }

    /// Returns the pipelines that show a station behind the stations of a source, none if it does not fit.
    private static List<Pipeline> pipelinesWith(final List<Station> source, final Station station) {
        final var stations = new ArrayList<>(source);
        stations.add(station);
        final var analysis = Analysis.of(new Pipeline(stations, false));
        final var operation = station.operation();
        // the expected output of forEach are the elements of the source, so nothing may change them
        if (!analysis.isRunnable() || operation == Operation.FOR_EACH && source.size() > 1) {
            return List.of();
        }
        if (!operation.isTerminal()) {
            if (analysis.stations().getLast().output().equals(Optional.of(ValueType.INT))) {
                stations.add(new Station(Operation.BOXED));
            }
            stations.add(new Station(Operation.TO_LIST));
        }
        final var sequential = new Pipeline(stations, false);
        return operation == Operation.MAP ? List.of(sequential, new Pipeline(stations, true)) : List.of(sequential);
    }

    /// Returns a station with every function, order and collector there is for its operation.
    private static List<Station> variants(final Operation operation) {
        final var station = new Station(operation);
        final var variants = operation.functionKind().map(kind -> Blocks.all().stream()
                .filter(block -> block.kind() == kind)
                .filter(block -> !operation.isSource() || Analysis.accepts(operation, block, ValueType.INTEGER))
                .map(block -> station.with(Parameter.FUNCTION, block.id())
                        .with(Parameter.ARGUMENT, block.defaultArgument()))
                .toList()).orElseGet(() -> List.of(station));
        final var all = new ArrayList<>(variants);
        if (operation == Operation.SORTED) {
            variants.forEach(variant -> all.add(variant.with(Parameter.DESCENDING, "true")));
        }
        for (final var parameter : List.of(Parameter.DOWNSTREAM, Parameter.SECOND_DOWNSTREAM)) {
            if (station.parameters().containsKey(parameter)) {
                for (final var downstream : Downstream.values()) {
                    final var collecting = station.with(parameter, downstream.id());
                    all.add(collecting);
                    if (operation != Operation.TEEING) {
                        all.addAll(downstreamVariants(collecting));
                    }
                }
            }
        }
        return all;
    }

    /// Returns a grouping station with functions of every kind and type inside the groups.
    private static List<Station> downstreamVariants(final Station station) {
        final var function = station.get(Parameter.FUNCTION).equals("even") ? "hasPets" : "identity";
        return Stream.of("identity", "length", "personAge", "petName", "size", "even", "notBlank", "hasPets", "upTo",
                "words", "pets", "elements").map(inside -> station.with(Parameter.FUNCTION, function)
                        .with(Parameter.DOWNSTREAM_FUNCTION, inside)).toList();
    }

    private static Station function(final Operation operation, final String id) {
        return new Station(operation).with(Parameter.FUNCTION, id);
    }

    private static String run(final Class<?> program) throws Exception {
        final var constructor = program.getDeclaredConstructor();
        constructor.setAccessible(true);
        final var main = program.getDeclaredMethod("main");
        main.setAccessible(true);
        final var output = new ByteArrayOutputStream();
        final var standard = System.out;
        System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));
        try {
            main.invoke(constructor.newInstance());
        } catch (final InvocationTargetException e) {
            return e.getCause().getMessage();
        } finally {
            System.setOut(standard);
        }
        return output.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
