package name.ulbricht.streams.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static java.util.Map.entry;

/// Everything a station can do: the sources, the intermediate and the terminal operations.
public enum Operation {

    /// Numbers the user types.
    NUMBERS("numbers", "Stream.of", Group.SOURCE, null, entry(Parameter.VALUES, "7, 2, 9, 4, 6, 3, 8")),

    /// Words the user types.
    WORDS("words", "Stream.of", Group.SOURCE, null, entry(Parameter.VALUES, "Kiwi, Mango, Papaya, Banana, Lime")),

    /// The persons of the sample data.
    PERSONS("persons", "List.stream", Group.SOURCE, null),

    /// The numbers from one to another.
    RANGE("range", "IntStream.range", Group.SOURCE, null, entry(Parameter.FROM, "1"), entry(Parameter.TO, "11")),

    /// Endless numbers, each made from the one before.
    ITERATE("iterate", "Stream.iterate", Group.SOURCE, Block.Kind.MAPPER, entry(Parameter.SEED, "1"),
            entry(Parameter.FUNCTION, "plus"), entry(Parameter.ARGUMENT, "1")),

    /// Two lists of numbers, one after the other.
    CONCAT_NUMBERS("concatNumbers", "Stream.concat", Group.SOURCE, null, entry(Parameter.VALUES, "1, 2, 3"),
            entry(Parameter.MORE_VALUES, "10, 20, 30")),

    /// Two lists of words, one after the other.
    CONCAT_WORDS("concatWords", "Stream.concat", Group.SOURCE, null, entry(Parameter.VALUES, "Kiwi, Mango, Lime"),
            entry(Parameter.MORE_VALUES, "Leek, Carrot, Onion")),

    /// The lines of a text file.
    TEXT_FILE("textFile", "Files.lines", Group.SOURCE, null, entry(Parameter.PATH, "")),

    /// The bytes of any file, as numbers from 0 to 255.
    BINARY_FILE("binaryFile", "Files.readAllBytes", Group.SOURCE, null, entry(Parameter.PATH, "")),

    /// Lets the elements pass that meet a condition.
    FILTER("filter", "filter", Group.STATELESS, Block.Kind.PREDICATE, entry(Parameter.FUNCTION, "even"),
            entry(Parameter.ARGUMENT, "")),

    /// Turns every element into another.
    MAP("map", "map", Group.STATELESS, Block.Kind.MAPPER, entry(Parameter.FUNCTION, "square"),
            entry(Parameter.ARGUMENT, "")),

    /// Turns every element into a number, for an `IntStream`.
    MAP_TO_INT("mapToInt", "mapToInt", Group.STATELESS, Block.Kind.MAPPER,
            entry(Parameter.FUNCTION, Blocks.IDENTITY), entry(Parameter.ARGUMENT, "")),

    /// Turns every number of an `IntStream` into an object.
    MAP_TO_OBJ("mapToObj", "mapToObj", Group.STATELESS, Block.Kind.MAPPER, entry(Parameter.FUNCTION, "toText"),
            entry(Parameter.ARGUMENT, "")),

    /// Turns an `IntStream` into a stream of objects.
    BOXED("boxed", "boxed", Group.STATELESS, null),

    /// Turns every element into the elements of a stream.
    FLAT_MAP("flatMap", "flatMap", Group.STATELESS, Block.Kind.FLATTENER, entry(Parameter.FUNCTION, "upTo")),

    /// Passes any number of elements on for each one.
    MAP_MULTI("mapMulti", "mapMulti", Group.STATELESS, Block.Kind.FLATTENER, entry(Parameter.FUNCTION, "upTo")),

    /// Looks at every element.
    PEEK("peek", "peek", Group.STATELESS, null),

    /// Sorts by a key.
    SORTED("sorted", "sorted", Group.STATEFUL, Block.Kind.MAPPER, entry(Parameter.FUNCTION, Blocks.IDENTITY),
            entry(Parameter.ARGUMENT, ""), entry(Parameter.DESCENDING, "false")),

    /// Lets every value pass only once.
    DISTINCT("distinct", "distinct", Group.STATEFUL, null),

    /// Ends the stream after a number of elements.
    LIMIT("limit", "limit", Group.STATEFUL, null, entry(Parameter.COUNT, "3")),

    /// Leaves out the first elements.
    SKIP("skip", "skip", Group.STATEFUL, null, entry(Parameter.COUNT, "2")),

    /// Ends the stream at the first element that does not meet a condition.
    TAKE_WHILE("takeWhile", "takeWhile", Group.STATEFUL, Block.Kind.PREDICATE, entry(Parameter.FUNCTION, "lessThan"),
            entry(Parameter.ARGUMENT, "5")),

    /// Leaves out the elements before the first one that does not meet a condition.
    DROP_WHILE("dropWhile", "dropWhile", Group.STATEFUL, Block.Kind.PREDICATE, entry(Parameter.FUNCTION, "lessThan"),
            entry(Parameter.ARGUMENT, "5")),

    /// Collects the elements in lists of the same size.
    WINDOW_FIXED("windowFixed", "windowFixed", Group.GATHERER, null, entry(Parameter.SIZE, "3")),

    /// Makes a list of every element and those that follow it.
    WINDOW_SLIDING("windowSliding", "windowSliding", Group.GATHERER, null, entry(Parameter.SIZE, "3")),

    /// Combines every element with all before it.
    SCAN("scan", "scan", Group.GATHERER, Block.Kind.OPERATOR, entry(Parameter.FUNCTION, "sum")),

    /// Combines all elements into a single one.
    FOLD("fold", "fold", Group.GATHERER, Block.Kind.OPERATOR, entry(Parameter.FUNCTION, "sum")),

    /// Turns elements into others at the same time, each in a thread of its own.
    MAP_CONCURRENT("mapConcurrent", "mapConcurrent", Group.GATHERER, Block.Kind.MAPPER, entry(Parameter.SIZE, "3"),
            entry(Parameter.FUNCTION, "square"), entry(Parameter.ARGUMENT, "")),

    /// Collects the elements in a list.
    TO_LIST("toList", "toList", Group.TERMINAL, null),

    /// Prints every element.
    FOR_EACH("forEach", "forEach", Group.TERMINAL, null),

    /// Counts the elements.
    COUNT("count", "count", Group.TERMINAL, null),

    /// Combines all elements into one value.
    REDUCE("reduce", "reduce", Group.TERMINAL, Block.Kind.OPERATOR, entry(Parameter.FUNCTION, "sum")),

    /// Adds up the numbers of an `IntStream`.
    SUM("sum", "sum", Group.TERMINAL, null),

    /// Calculates the mean of the numbers of an `IntStream`.
    AVERAGE("average", "average", Group.TERMINAL, null),

    /// Finds the element with the smallest key.
    MIN("min", "min", Group.TERMINAL, Block.Kind.MAPPER, entry(Parameter.FUNCTION, Blocks.IDENTITY),
            entry(Parameter.ARGUMENT, "")),

    /// Finds the element with the largest key.
    MAX("max", "max", Group.TERMINAL, Block.Kind.MAPPER, entry(Parameter.FUNCTION, Blocks.IDENTITY),
            entry(Parameter.ARGUMENT, "")),

    /// Asks whether any element meets a condition.
    ANY_MATCH("anyMatch", "anyMatch", Group.TERMINAL, Block.Kind.PREDICATE, entry(Parameter.FUNCTION, "even"),
            entry(Parameter.ARGUMENT, "")),

    /// Asks whether all elements meet a condition.
    ALL_MATCH("allMatch", "allMatch", Group.TERMINAL, Block.Kind.PREDICATE, entry(Parameter.FUNCTION, "even"),
            entry(Parameter.ARGUMENT, "")),

    /// Asks whether no element meets a condition.
    NONE_MATCH("noneMatch", "noneMatch", Group.TERMINAL, Block.Kind.PREDICATE, entry(Parameter.FUNCTION, "even"),
            entry(Parameter.ARGUMENT, "")),

    /// Takes the first element.
    FIND_FIRST("findFirst", "findFirst", Group.TERMINAL, null),

    /// Takes any element.
    FIND_ANY("findAny", "findAny", Group.TERMINAL, null),

    /// Collects the elements in groups with the same key.
    GROUPING_BY("groupingBy", "groupingBy", Group.COLLECTOR, Block.Kind.MAPPER,
            entry(Parameter.FUNCTION, "remainder"), entry(Parameter.ARGUMENT, "3"),
            entry(Parameter.DOWNSTREAM_FUNCTION, Blocks.IDENTITY), entry(Parameter.DOWNSTREAM, "toList")),

    /// Collects the elements in two groups: those that meet a condition and the others.
    PARTITIONING_BY("partitioningBy", "partitioningBy", Group.COLLECTOR, Block.Kind.PREDICATE,
            entry(Parameter.FUNCTION, "even"), entry(Parameter.ARGUMENT, ""),
            entry(Parameter.DOWNSTREAM_FUNCTION, Blocks.IDENTITY), entry(Parameter.DOWNSTREAM, "toList")),

    /// Makes a map with one entry per element. Two elements with the same key are an error.
    TO_MAP("toMap", "toMap", Group.COLLECTOR, Block.Kind.MAPPER, entry(Parameter.FUNCTION, "upperCase"),
            entry(Parameter.ARGUMENT, ""), entry(Parameter.VALUE_FUNCTION, Blocks.IDENTITY)),

    /// Collects the different elements.
    TO_SET("toSet", "toSet", Group.COLLECTOR, null),

    /// Joins strings.
    JOINING("joining", "joining", Group.COLLECTOR, null, entry(Parameter.SEPARATOR, ", ")),

    /// Adds up a number of every element.
    SUMMING("summing", "summingInt", Group.COLLECTOR, Block.Kind.MAPPER, entry(Parameter.FUNCTION, Blocks.IDENTITY),
            entry(Parameter.ARGUMENT, "")),

    /// Calculates the mean of a number of every element.
    AVERAGING("averaging", "averagingInt", Group.COLLECTOR, Block.Kind.MAPPER,
            entry(Parameter.FUNCTION, Blocks.IDENTITY), entry(Parameter.ARGUMENT, "")),

    /// Gives every element to two collectors and combines their results.
    TEEING("teeing", "teeing", Group.COLLECTOR, null, entry(Parameter.DOWNSTREAM, "summing"),
            entry(Parameter.SECOND_DOWNSTREAM, "counting"));

    /// The groups of operations.
    public enum Group {

        /// Where the elements come from.
        SOURCE,

        /// Intermediate operations that look at one element at a time.
        STATELESS,

        /// Intermediate operations that have to remember something.
        STATEFUL,

        /// Intermediate operations that are made with `gather`.
        GATHERER,

        /// Operations that start the stream and end it with a result.
        TERMINAL,

        /// Terminal operations that are made with `collect`.
        COLLECTOR
    }

    private final String id;
    private final String javaName;
    private final Group group;
    private final Block.Kind functionKind;
    private final Map<Parameter, String> defaults;

    @SafeVarargs
    Operation(final String id, final String javaName, final Group group, final Block.Kind functionKind,
            final Map.Entry<Parameter, String>... defaults) {
        this.id = id;
        this.javaName = javaName;
        this.group = group;
        this.functionKind = functionKind;
        final var ordered = new LinkedHashMap<Parameter, String>();
        for (final var parameter : defaults) {
            ordered.put(parameter.getKey(), parameter.getValue());
        }
        this.defaults = Collections.unmodifiableMap(ordered);
    }

    /// Finds an operation.
    ///
    /// @param id its id
    /// @return the operation, or empty if there is none
    public static Optional<Operation> find(final String id) {
        for (final var operation : values()) {
            if (operation.id.equals(id)) {
                return Optional.of(operation);
            }
        }
        return Optional.empty();
    }

    /// Returns the name in files and in the keys of the texts.
    ///
    /// @return the id
    public String id() {
        return this.id;
    }

    /// Returns the name of the method in Java.
    ///
    /// @return the name, with its class for a source; for a gatherer and a collector, the method that makes it
    public String javaName() {
        return this.javaName;
    }

    /// Returns the group.
    ///
    /// @return the group
    public Group group() {
        return this.group;
    }

    /// Returns the kind of [Block] the parameter [Parameter#FUNCTION] names.
    ///
    /// @return the kind, or empty if the operation has no such parameter
    public Optional<Block.Kind> functionKind() {
        return Optional.ofNullable(this.functionKind);
    }

    /// Returns the parameters and the values a new station starts with.
    ///
    /// @return the values, in the order the user sees them
    public Map<Parameter, String> defaults() {
        return this.defaults;
    }

    /// Tells whether the operation starts a pipeline.
    ///
    /// @return `true` for a source
    public boolean isSource() {
        return this.group == Group.SOURCE;
    }

    /// Tells whether the operation ends a pipeline.
    ///
    /// @return `true` for a terminal operation
    public boolean isTerminal() {
        return this.group == Group.TERMINAL || this.group == Group.COLLECTOR;
    }

    /// Tells whether the operation makes new elements instead of passing on those it gets.
    ///
    /// @return `true` if it does
    public boolean isTransforming() {
        return switch (this) {
            case MAP, MAP_TO_INT, MAP_TO_OBJ, FLAT_MAP, MAP_MULTI -> true;
            default -> this.group == Group.GATHERER;
        };
    }

    /// Tells whether a stream of objects has the operation.
    ///
    /// @return `false` if only an `IntStream` has it
    public boolean isForObjects() {
        return this != MAP_TO_OBJ && this != BOXED && this != SUM && this != AVERAGE;
    }

    /// Tells whether an `IntStream` has the operation.
    ///
    /// @return `false` if only a stream of objects has it, such as everything made with `gather` and `collect`
    public boolean isForInts() {
        return this.group != Group.GATHERER && this.group != Group.COLLECTOR && this != TO_LIST && this != MAP_TO_INT;
    }

    /// Tells whether the parameter [Parameter#FUNCTION] is a key, by which the elements are compared.
    ///
    /// @return `true` if the function has to return something with a natural order
    public boolean isComparing() {
        return this == SORTED || this == MIN || this == MAX;
    }
}
