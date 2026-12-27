package name.ulbricht.streams.model;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import name.ulbricht.streams.model.Block.Kind;

/// The catalog of all [Block]s. A `$` in the code stands for the argument.
public final class Blocks {

    /// The id of the block that leaves a value as it is; as a key, it stands for the natural order.
    public static final String IDENTITY = "identity";

    private static final List<Block> ALL = List.of(
            predicate("even", ValueType.INTEGER, Argument.NONE, "", _ -> (final Integer x) -> x % 2 == 0,
                    "x -> x % 2 == 0"),
            predicate("odd", ValueType.INTEGER, Argument.NONE, "", _ -> (final Integer x) -> x % 2 != 0,
                    "x -> x % 2 != 0"),
            predicate("greaterThan", ValueType.INTEGER, Argument.NUMBER, "5",
                    limit -> (final Integer x) -> x > number(limit), "x -> x > $"),
            predicate("lessThan", ValueType.INTEGER, Argument.NUMBER, "5",
                    limit -> (final Integer x) -> x < number(limit), "x -> x < $"),
            predicate("divisibleBy", ValueType.INTEGER, Argument.POSITIVE, "3",
                    divisor -> (final Integer x) -> x % number(divisor) == 0, "x -> x % $ == 0"),
            predicate("longerThan", ValueType.STRING, Argument.NUMBER, "4",
                    limit -> (final String s) -> s.length() > number(limit), "s -> s.length() > $"),
            predicate("startsWith", ValueType.STRING, Argument.TEXT, "A",
                    prefix -> (final String s) -> s.startsWith(prefix), "s -> s.startsWith($)"),
            predicate("contains", ValueType.STRING, Argument.TEXT, "a",
                    part -> (final String s) -> s.contains(part), "s -> s.contains($)"),
            predicate("notBlank", ValueType.STRING, Argument.NONE, "", _ -> (final String s) -> !s.isBlank(),
                    "s -> !s.isBlank()"),
            predicate("ageAtLeast", ValueType.PERSON, Argument.NUMBER, "18",
                    age -> (final Person p) -> p.age() >= number(age), "p -> p.age() >= $"),
            predicate("livesIn", ValueType.PERSON, Argument.TEXT, "Berlin",
                    city -> (final Person p) -> p.city().equals(city), "p -> p.city().equals($)"),
            predicate("hasPets", ValueType.PERSON, Argument.NONE, "", _ -> (final Person p) -> !p.pets().isEmpty(),
                    "p -> !p.pets().isEmpty()"),
            predicate("isSpecies", ValueType.PET, Argument.SPECIES, Species.CAT.name(),
                    species -> (final Pet p) -> p.species().name().equals(species), "p -> p.species() == $"),
            predicate("petAgeAtLeast", ValueType.PET, Argument.NUMBER, "5",
                    age -> (final Pet p) -> p.age() >= number(age), "p -> p.age() >= $"),
            new Block("notEmpty", Kind.PREDICATE, Blocks::isList, UnaryOperator.identity(), Argument.NONE, "",
                    _ -> (Predicate<List<?>>) list -> !list.isEmpty(), "list -> !list.isEmpty()", ""),

            mapper("square", ValueType.INTEGER, ValueType.INTEGER, Argument.NONE, "",
                    _ -> (final Integer x) -> x * x, "x -> x * x"),
            mapper("plus", ValueType.INTEGER, ValueType.INTEGER, Argument.NUMBER, "1",
                    summand -> (final Integer x) -> x + number(summand), "x -> x + $"),
            mapper("times", ValueType.INTEGER, ValueType.INTEGER, Argument.NUMBER, "2",
                    factor -> (final Integer x) -> x * number(factor), "x -> x * $"),
            mapper("remainder", ValueType.INTEGER, ValueType.INTEGER, Argument.POSITIVE, "3",
                    divisor -> (final Integer x) -> x % number(divisor), "x -> x % $"),
            mapper("toHex", ValueType.INTEGER, ValueType.STRING, Argument.NONE, "",
                    _ -> (final Integer x) -> String.format("%02X", x), "x -> String.format(\"%02X\", x)"),
            mapper("toText", ValueType.INTEGER, ValueType.STRING, Argument.NONE, "",
                    _ -> (final Integer x) -> String.valueOf(x), "x -> String.valueOf(x)"),
            mapper("length", ValueType.STRING, ValueType.INTEGER, Argument.NONE, "",
                    _ -> (Function<String, Integer>) String::length, "String::length"),
            mapper("upperCase", ValueType.STRING, ValueType.STRING, Argument.NONE, "",
                    _ -> (Function<String, String>) String::toUpperCase, "String::toUpperCase"),
            mapper("lowerCase", ValueType.STRING, ValueType.STRING, Argument.NONE, "",
                    _ -> (Function<String, String>) String::toLowerCase, "String::toLowerCase"),
            mapper("strip", ValueType.STRING, ValueType.STRING, Argument.NONE, "",
                    _ -> (Function<String, String>) String::strip, "String::strip"),
            mapper("firstLetter", ValueType.STRING, ValueType.STRING, Argument.NONE, "",
                    _ -> (final String s) -> s.isEmpty() ? "" : s.substring(0, 1),
                    "s -> s.isEmpty() ? \"\" : s.substring(0, 1)"),
            mapper("personName", ValueType.PERSON, ValueType.STRING, Argument.NONE, "",
                    _ -> (Function<Person, String>) Person::name, "Person::name"),
            mapper("personAge", ValueType.PERSON, ValueType.INTEGER, Argument.NONE, "",
                    _ -> (Function<Person, Integer>) Person::age, "Person::age"),
            mapper("city", ValueType.PERSON, ValueType.STRING, Argument.NONE, "",
                    _ -> (Function<Person, String>) Person::city, "Person::city"),
            mapper("personPets", ValueType.PERSON, ValueType.listOf(ValueType.PET), Argument.NONE, "",
                    _ -> (Function<Person, List<Pet>>) Person::pets, "Person::pets"),
            mapper("petName", ValueType.PET, ValueType.STRING, Argument.NONE, "",
                    _ -> (Function<Pet, String>) Pet::name, "Pet::name"),
            mapper("petAge", ValueType.PET, ValueType.INTEGER, Argument.NONE, "",
                    _ -> (Function<Pet, Integer>) Pet::age, "Pet::age"),
            mapper("species", ValueType.PET, ValueType.STRING, Argument.NONE, "",
                    _ -> (final Pet p) -> p.species().name(), "p -> p.species().name()"),
            new Block("size", Kind.MAPPER, Blocks::isList, _ -> ValueType.INTEGER, Argument.NONE, "",
                    _ -> (Function<List<?>, Integer>) List::size, "list -> list.size()", ""),
            mapper("sumOf", ValueType.listOf(ValueType.INTEGER), ValueType.INTEGER, Argument.NONE, "",
                    _ -> (final List<Integer> list) -> list.stream().mapToInt(x -> x).sum(),
                    "list -> list.stream().mapToInt(x -> x).sum()"),
            mapper("hexLine", ValueType.listOf(ValueType.INTEGER), ValueType.STRING, Argument.NONE, "",
                    _ -> (final List<Integer> list) -> list.stream().map(x -> String.format("%02X", x))
                            .collect(Collectors.joining(" ")),
                    "list -> list.stream().map(x -> String.format(\"%02X\", x)).collect(Collectors.joining(\" \"))"),
            mapper("joined", ValueType.listOf(ValueType.STRING), ValueType.STRING, Argument.NONE, "",
                    _ -> (final List<String> list) -> String.join(" ", list), "list -> String.join(\" \", list)"),
            new Block(IDENTITY, Kind.MAPPER, _ -> true, UnaryOperator.identity(), Argument.NONE, "",
                    _ -> UnaryOperator.identity(), "x -> x", ""),

            flattener("pets", ValueType.PERSON, ValueType.PET, p -> ((Person) p).pets().stream().map(pet -> pet),
                    "p -> p.pets().stream()", "(p, sink) -> p.pets().forEach(sink)"),
            flattener("words", ValueType.STRING, ValueType.STRING,
                    s -> Arrays.stream(((String) s).split("\\s+")).filter(word -> !word.isEmpty()).map(word -> word),
                    "s -> Arrays.stream(s.split(\"\\\\s+\")).filter(word -> !word.isEmpty())",
                    "(s, sink) -> Arrays.stream(s.split(\"\\\\s+\")).filter(word -> !word.isEmpty()).forEach(sink)"),
            flattener("letters", ValueType.STRING, ValueType.STRING,
                    s -> ((String) s).codePoints().mapToObj(Character::toString),
                    "s -> s.codePoints().mapToObj(Character::toString)",
                    "(s, sink) -> s.codePoints().mapToObj(Character::toString).forEach(sink)"),
            flattener("upTo", ValueType.INTEGER, ValueType.INTEGER,
                    x -> IntStream.rangeClosed(1, (Integer) x).mapToObj(value -> value),
                    "x -> IntStream.rangeClosed(1, x).boxed()",
                    "(x, sink) -> IntStream.rangeClosed(1, x).boxed().forEach(sink)"),
            new Block("elements", Kind.FLATTENER, Blocks::isList, type -> type.element().orElseThrow(), Argument.NONE,
                    "", _ -> (Function<List<Object>, Stream<Object>>) List::stream, "list -> list.stream()",
                    "(list, sink) -> list.forEach(sink)"),
            new Block("twice", Kind.FLATTENER, _ -> true, UnaryOperator.identity(), Argument.NONE, "",
                    _ -> (Function<Object, Stream<Object>>) x -> Stream.of(x, x), "x -> Stream.of(x, x)",
                    "(x, sink) -> Stream.of(x, x).forEach(sink)"),

            operator("sum", ValueType.INTEGER, (final Integer a, final Integer b) -> a + b, "Integer::sum", "0"),
            operator("product", ValueType.INTEGER, (final Integer a, final Integer b) -> a * b, "(a, b) -> a * b",
                    "1"),
            operator("largest", ValueType.INTEGER, Integer::max, "Integer::max", "Integer.MIN_VALUE"),
            operator("smallest", ValueType.INTEGER, Integer::min, "Integer::min", "Integer.MAX_VALUE"),
            operator("append", ValueType.STRING, String::concat, "String::concat", "\"\""));

    private static final Map<String, Object> IDENTITIES = Map.of("sum", 0, "product", 1,
            "largest", Integer.MIN_VALUE, "smallest", Integer.MAX_VALUE, "append", "");

    private Blocks() {
    }

    /// Returns all blocks.
    ///
    /// @return the blocks, in the order the user sees them
    public static List<Block> all() {
        return ALL;
    }

    /// Finds a block.
    ///
    /// @param kind the kind it has to have
    /// @param id   its id
    /// @return the block, or empty if there is none
    public static Optional<Block> find(final Kind kind, final String id) {
        return ALL.stream().filter(block -> block.kind() == kind && block.id().equals(id)).findFirst();
    }

    /// Finds a block for the parameter [Parameter#DOWNSTREAM_FUNCTION].
    ///
    /// @param id its id
    /// @return the mapper, predicate or flattener without an argument, or empty if there is none
    static Optional<Block> findDownstreamFunction(final String id) {
        return ALL.stream().filter(block -> block.id().equals(id) && block.isDownstreamFunction()).findFirst();
    }

    static Object identityOf(final Block operator) {
        return Optional.ofNullable(IDENTITIES.get(operator.id())).orElseThrow();
    }

    private static boolean isList(final ValueType type) {
        return type.kind() == ValueType.Kind.LIST;
    }

    private static int number(final String argument) {
        return Numbers.parse(argument).orElseThrow();
    }

    private static <T> Block predicate(final String id, final ValueType input, final Argument argument,
            final String defaultArgument, final Function<String, Predicate<T>> factory, final String code) {
        return new Block(id, Kind.PREDICATE, input::equals, UnaryOperator.identity(), argument, defaultArgument,
                factory, code, "");
    }

    private static <T, R> Block mapper(final String id, final ValueType input, final ValueType output,
            final Argument argument, final String defaultArgument, final Function<String, Function<T, R>> factory,
            final String code) {
        return new Block(id, Kind.MAPPER, input::equals, _ -> output, argument, defaultArgument, factory, code, "");
    }

    private static Block flattener(final String id, final ValueType input, final ValueType output,
            final Function<Object, Stream<Object>> function, final String code, final String sinkCode) {
        return new Block(id, Kind.FLATTENER, input::equals, _ -> output, Argument.NONE, "", _ -> function, code,
                sinkCode);
    }

    private static <T> Block operator(final String id, final ValueType type, final BinaryOperator<T> function,
            final String code, final String identityCode) {
        return new Block(id, Kind.OPERATOR, type::equals, UnaryOperator.identity(), Argument.NONE, "",
                _ -> function, code, identityCode);
    }
}
