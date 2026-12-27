package name.ulbricht.streams.code;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import name.ulbricht.streams.model.Block;
import name.ulbricht.streams.model.Blocks;
import name.ulbricht.streams.model.Downstream;
import name.ulbricht.streams.model.Literals;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Person;
import name.ulbricht.streams.model.Pet;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Species;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.Values;

/// A pipeline as Java code.
///
/// @param lines one line per station
public record JavaCode(List<String> lines) {

    /// Copies the lines.
    public JavaCode {
        lines = List.copyOf(lines);
    }

    /// Writes a pipeline as a statement.
    ///
    /// @param pipeline a pipeline that can run
    /// @return the code
    public static JavaCode of(final Pipeline pipeline) {
        final var lines = new ArrayList<String>();
        for (final var station : pipeline.stations()) {
            lines.add(station.operation().isSource()
                    ? variable(pipeline) + source(station) + (pipeline.parallel() ? ".parallel()" : "")
                    : "        ." + call(station));
        }
        lines.addLast(lines.removeLast() + ";");
        return new JavaCode(lines);
    }

    /// Writes a pipeline as a complete source file that prints the result.
    ///
    /// @param pipeline a pipeline that can run
    /// @return the content of the file
    public static String program(final Pipeline pipeline) {
        final var text = new StringBuilder("void main() {\n");
        if (pipeline.source().orElseThrow().operation() == Operation.PERSONS) {
            text.append("    var persons = List.of(\n");
            text.append(Person.SAMPLES.stream().map(person -> "            " + person(person))
                    .collect(Collectors.joining(",\n"))).append(");\n\n");
        }
        for (final var line : of(pipeline).lines()) {
            text.append("    ").append(line).append('\n');
        }
        if (hasResult(pipeline)) {
            text.append("    IO.println(result);\n");
        }
        text.append("}\n");
        if (pipeline.source().orElseThrow().operation() == Operation.PERSONS) {
            text.append("""

                    enum Species { %s }

                    record Pet(String name, Species species, int age) {
                    }

                    record Person(String name, int age, String city, List<Pet> pets) {
                    }
                    """.formatted(List.of(Species.values()).stream().map(Species::name)
                    .collect(Collectors.joining(", "))));
        }
        return text.toString();
    }

    @Override
    public String toString() {
        return String.join("\n", this.lines);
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
            default -> throw new IllegalArgumentException(station.operation() + " is no source");
        };
    }

    private static String numbers(final String text) {
        return of("Integer", Values.numbers(text).orElseThrow().stream().map(String::valueOf).toList());
    }

    private static String words(final String text) {
        return of("String", Values.words(text).stream().map(Literals::quote).toList());
    }

    private static String of(final String type, final List<String> literals) {
        return "Stream." + (literals.isEmpty() ? "<" + type + ">" : "") + "of(" + String.join(", ", literals) + ")";
    }

    private static String call(final Station station) {
        final var call = station.operation().javaName() + "(" + arguments(station) + ")";
        return switch (station.operation().group()) {
            case GATHERER -> "gather(Gatherers." + call + ")";
            case COLLECTOR -> "collect(Collectors." + call + ")";
            default -> call;
        };
    }

    private static String arguments(final Station station) {
        return switch (station.operation()) {
            case WINDOW_FIXED, WINDOW_SLIDING -> String.valueOf(station.number(Parameter.SIZE));
            case SCAN, FOLD -> "() -> " + station.function().orElseThrow().secondCode() + ", " + function(station);
            case MAP_CONCURRENT -> station.number(Parameter.SIZE) + ", " + function(station);
            case GROUPING_BY, PARTITIONING_BY -> function(station) + (isPlainList(station) ? ""
                    : ", " + downstream(station, Parameter.DOWNSTREAM));
            case TO_MAP -> function(station) + ", " + station.mapper(Parameter.VALUE_FUNCTION).orElseThrow().code("");
            case JOINING -> Literals.quote(station.get(Parameter.SEPARATOR));
            case TEEING -> downstream(station, Parameter.DOWNSTREAM) + ", "
                    + downstream(station, Parameter.SECOND_DOWNSTREAM) + ", (a, b) -> a + \" / \" + b";
            case MAP_MULTI -> station.function().orElseThrow().secondCode();
            case PEEK, FOR_EACH -> "System.out::println";
            case SORTED -> station.isNaturalOrder() ? "" : comparator(station);
            case MIN, MAX -> comparator(station);
            case LIMIT, SKIP -> String.valueOf(station.number(Parameter.COUNT));
            case REDUCE -> station.function().orElseThrow().secondCode() + ", " + function(station);
            default -> station.function().isPresent() ? function(station) : "";
        };
    }

    private static String function(final Station station) {
        return station.function().orElseThrow().code(station.argument());
    }

    private static boolean isPlainList(final Station station) {
        return station.get(Parameter.DOWNSTREAM).equals(Downstream.TO_LIST.id())
                && station.get(Parameter.DOWNSTREAM_FUNCTION).equals(Blocks.IDENTITY);
    }

    private static String downstream(final Station station, final Parameter parameter) {
        final var mapper = station.parameters().containsKey(Parameter.DOWNSTREAM_FUNCTION)
                ? station.mapper(Parameter.DOWNSTREAM_FUNCTION).orElseThrow()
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
