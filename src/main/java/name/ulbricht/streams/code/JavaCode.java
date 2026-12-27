package name.ulbricht.streams.code;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Block;
import name.ulbricht.streams.model.Blocks;
import name.ulbricht.streams.model.Downstream;
import name.ulbricht.streams.model.Literals;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Person;
import name.ulbricht.streams.model.Pet;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.SampleFiles;
import name.ulbricht.streams.model.Species;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.ValueType;
import name.ulbricht.streams.model.Values;

/// A pipeline as Java code.
///
/// @param before the lines before the stream, which open a file
/// @param lines  the call of each station, which can contain a line break
/// @param after  the lines after the stream, which close the file
public record JavaCode(List<String> before, List<String> lines, List<String> after) {

    private static final String INDENT = "    ";

    /// Copies the lines.
    public JavaCode {
        before = List.copyOf(before);
        lines = List.copyOf(lines);
        after = List.copyOf(after);
    }

    /// Writes a pipeline as a statement.
    ///
    /// @param pipeline a pipeline that can run
    /// @return the code
    public static JavaCode of(final Pipeline pipeline) {
        return of(pipeline, pipeline.source().filter(JavaCode::isFile).map(JavaCode::path).orElse(""));
    }

    /// Writes a pipeline as a statement.
    ///
    /// @param path the expression for the path of the file, if the source is one
    private static JavaCode of(final Pipeline pipeline, final String path) {
        final var lines = new ArrayList<String>();
        final var findings = Analysis.of(pipeline).stations();
        for (var i = 0; i < findings.size(); i++) {
            final var station = pipeline.stations().get(i);
            lines.add(station.operation().isSource()
                    ? variable(pipeline) + source(station) + (pipeline.parallel() ? ".parallel()" : "")
                    : "        ." + call(station, findings.get(i).input().filter(ValueType.INT::equals).isPresent()));
        }
        lines.addLast(lines.removeLast() + ";");
        return switch (pipeline.source().orElseThrow().operation()) {
            case TEXT_FILE -> new JavaCode(List.of("try (var lines = Files.lines(" + path + ")) {"),
                    lines.stream().map(JavaCode::indent).toList(), List.of("}"));
            case BINARY_FILE -> new JavaCode(List.of("var bytes = Files.readAllBytes(" + path + ");"), lines,
                    List.of());
            default -> new JavaCode(List.of(), lines, List.of());
        };
    }

    /// Writes a pipeline as a complete source file that prints the result.
    ///
    /// @param pipeline a pipeline that can run
    /// @return the content of the file
    public static String program(final Pipeline pipeline) {
        final var source = pipeline.source().orElseThrow();
        final var needsSampleFile = isFile(source) && isSampleFile(source);
        final var needsPersons = source.operation() == Operation.PERSONS;
        final var text = new StringBuilder("void main() " + (isFile(source) ? "throws IOException " : "") + "{\n");
        if (needsSampleFile) {
            text.append(sampleFile(source)).append('\n');
        }
        if (needsPersons) {
            text.append(samplePersons()).append('\n');
        }
        final var code = needsSampleFile ? of(pipeline, "file") : of(pipeline);
        code.before().forEach(line -> text.append(INDENT).append(line).append('\n'));
        code.lines().forEach(line -> text.append(indent(line)).append('\n'));
        if (hasResult(pipeline)) {
            // where the variable is visible
            text.append(INDENT.repeat(code.after().isEmpty() ? 1 : 2)).append("IO.println(result);\n");
        }
        code.after().forEach(line -> text.append(INDENT).append(line).append('\n'));
        text.append("}\n");
        if (needsPersons) {
            text.append('\n').append(personTypes());
        }
        return text.toString();
    }

    /// Returns all lines.
    ///
    /// @return the lines in their order
    public List<String> allLines() {
        return Stream.of(this.before, this.lines, this.after).flatMap(List::stream).toList();
    }

    @Override
    public String toString() {
        return String.join("\n", allLines());
    }

    private static String indent(final String line) {
        return INDENT + line.replace("\n", "\n" + INDENT);
    }

    private static boolean isFile(final Station source) {
        return source.parameters().containsKey(Parameter.PATH);
    }

    private static boolean isSampleFile(final Station source) {
        return source.get(Parameter.PATH).isEmpty();
    }

    private static String path(final Station source) {
        return "Path.of(" + Literals.quote(isSampleFile(source) ? sampleName(source) : source.get(Parameter.PATH))
                + ")";
    }

    private static String sampleName(final Station source) {
        return source.operation() == Operation.TEXT_FILE ? SampleFiles.TEXT_NAME : SampleFiles.BINARY_NAME;
    }

    /// Writes the statements that create the sample file, because the user does not have it.
    private static String sampleFile(final Station source) {
        final var write = source.operation() == Operation.TEXT_FILE
                ? "Files.write(file, List.of(\n" + SampleFiles.TEXT.lines().map(line -> "            "
                        + Literals.quote(line)).collect(Collectors.joining(",\n")) + "));\n"
                : "Files.write(file, HexFormat.of().parseHex(\n            " + Literals.quote(SampleFiles.BINARY_DIGITS)
                        + "));\n";
        return INDENT + "var file = Files.createTempFile(null, " + Literals.quote(sampleName(source)) + ");\n"
                + INDENT + "file.toFile().deleteOnExit();\n" + INDENT + write;
    }

    private static String samplePersons() {
        return Person.SAMPLES.stream().map(person -> "            " + person(person))
                .collect(Collectors.joining(",\n", "    var persons = List.of(\n", ");\n"));
    }

    private static String personTypes() {
        return """
                enum Species { %s }

                record Pet(String name, Species species, int age) {
                }

                record Person(String name, int age, String city, List<Pet> pets) {
                }
                """.formatted(Arrays.stream(Species.values()).map(Species::name).collect(Collectors.joining(", ")));
    }

    private static boolean hasResult(final Pipeline pipeline) {
        return pipeline.terminal().filter(station -> station.operation() != Operation.FOR_EACH).isPresent();
    }

    private static String variable(final Pipeline pipeline) {
        if (pipeline.terminal().isEmpty()) {
            return "var stream = ";
        }
        return hasResult(pipeline) ? "var result = " : "";
    }

    private static String source(final Station station) {
        return switch (station.operation()) {
            case NUMBERS -> numbers(station.get(Parameter.VALUES));
            case WORDS -> words(station.get(Parameter.VALUES));
            case PERSONS -> "persons.stream()";
            case RANGE -> "IntStream.range(" + station.number(Parameter.FROM) + ", " + station.number(Parameter.TO)
                    + ").boxed()";
            case ITERATE -> "Stream.iterate(" + station.number(Parameter.SEED) + ", " + function(station) + ")";
            case CONCAT_NUMBERS -> "Stream.concat(" + numbers(station.get(Parameter.VALUES)) + ", "
                    + numbers(station.get(Parameter.MORE_VALUES)) + ")";
            case CONCAT_WORDS -> "Stream.concat(" + words(station.get(Parameter.VALUES)) + ", "
                    + words(station.get(Parameter.MORE_VALUES)) + ")";
            case TEXT_FILE -> "lines";
            case BINARY_FILE -> "IntStream.range(0, bytes.length).map(i -> bytes[i] & 0xFF).boxed()";
            default -> throw new IllegalArgumentException(station.operation() + " is no source");
        };
    }

    private static String numbers(final String text) {
        return streamOf("Integer", Values.numbers(text).orElseThrow().stream().map(String::valueOf).toList());
    }

    private static String words(final String text) {
        return streamOf("String", Values.words(text).stream().map(Literals::quote).toList());
    }

    private static String streamOf(final String type, final List<String> literals) {
        return "Stream." + (literals.isEmpty() ? "<" + type + ">" : "") + "of(" + String.join(", ", literals) + ")";
    }

    /// Writes the call of a station.
    ///
    /// @param ints whether it is a method of an `IntStream`
    private static String call(final Station station, final boolean ints) {
        final var call = station.operation().javaName() + "(" + (ints ? intArguments(station) : arguments(station))
                + ")";
        return switch (station.operation().group()) {
            case GATHERER -> "gather(Gatherers." + call + ")";
            case COLLECTOR -> "collect(Collectors." + call + ")";
            default -> call;
        };
    }

    private static String intArguments(final Station station) {
        return switch (station.operation()) {
            // only the natural order
            case MIN, MAX -> "";
            // the new elements are those of another IntStream
            case FLAT_MAP, MAP_MULTI -> arguments(station).replace(".boxed()", "")
                    .replace("Stream.of(", "IntStream.of(");
            default -> arguments(station);
        };
    }

    private static String arguments(final Station station) {
        return switch (station.operation()) {
            case WINDOW_FIXED, WINDOW_SLIDING -> String.valueOf(station.number(Parameter.SIZE));
            case SCAN, FOLD -> "() -> " + secondCode(station) + ", " + function(station);
            case MAP_CONCURRENT -> station.number(Parameter.SIZE) + ", " + function(station);
            case GROUPING_BY, PARTITIONING_BY -> groupingArguments(station);
            case TO_MAP -> function(station) + ", " + station.valueFunction().orElseThrow().code("");
            case JOINING -> Literals.quote(station.get(Parameter.SEPARATOR));
            case TEEING -> downstream(station, Parameter.DOWNSTREAM) + ", "
                    + downstream(station, Parameter.SECOND_DOWNSTREAM) + ", (a, b) -> a + \" / \" + b";
            case MAP_MULTI -> secondCode(station);
            case PEEK, FOR_EACH -> "System.out::println";
            case SORTED -> station.isNaturalOrder() ? "" : comparator(station);
            case MIN, MAX -> comparator(station);
            case LIMIT, SKIP -> String.valueOf(station.number(Parameter.COUNT));
            case REDUCE -> secondCode(station) + ", " + function(station);
            default -> station.function().isPresent() ? function(station) : "";
        };
    }

    private static String groupingArguments(final Station station) {
        if (isPlainList(station)) {
            return function(station);
        }
        // a wrapped collector is long and gets a line of its own
        return function(station) + (isWrapped(station) ? ",\n                " : ", ")
                + downstream(station, Parameter.DOWNSTREAM);
    }

    private static String function(final Station station) {
        return station.function().orElseThrow().code(station.argument());
    }

    /// Returns the lambda for `mapMulti` or the identity of an operator, see [Block#secondCode()].
    private static String secondCode(final Station station) {
        return station.function().orElseThrow().secondCode();
    }

    private static boolean isPlainList(final Station station) {
        return station.get(Parameter.DOWNSTREAM).equals(Downstream.TO_LIST.id())
                && station.get(Parameter.DOWNSTREAM_FUNCTION).equals(Blocks.IDENTITY);
    }

    private static boolean isWrapped(final Station station) {
        return station.downstream(Parameter.DOWNSTREAM).orElseThrow()
                .isWrapped(station.downstreamFunction().orElseThrow());
    }

    private static String downstream(final Station station, final Parameter parameter) {
        final var mapper = station.parameters().containsKey(Parameter.DOWNSTREAM_FUNCTION)
                ? station.downstreamFunction().orElseThrow()
                : Blocks.find(Block.Kind.MAPPER, Blocks.IDENTITY).orElseThrow();
        return station.downstream(parameter).orElseThrow().code(mapper);
    }

    private static String comparator(final Station station) {
        final var order = station.isDescending() ? "Comparator.reverseOrder()" : "Comparator.naturalOrder()";
        if (station.get(Parameter.FUNCTION).equals(Blocks.IDENTITY)) {
            return order;
        }
        return "Comparator.comparing(" + function(station) + (station.isDescending() ? ", " + order : "") + ")";
    }

    private static String person(final Person person) {
        return "new Person(" + Literals.quote(person.name()) + ", " + person.age() + ", "
                + Literals.quote(person.city()) + ", List.of("
                + person.pets().stream().map(JavaCode::pet).collect(Collectors.joining(", ")) + "))";
    }

    private static String pet(final Pet pet) {
        return "new Pet(" + Literals.quote(pet.name()) + ", Species." + pet.species() + ", " + pet.age() + ")";
    }
}
