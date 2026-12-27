package name.ulbricht.streams.model;

import java.util.ArrayList;
import java.util.Collections;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/// Checks a pipeline without running it: the types between the stations, what is wrong, and what the stream knows
/// about its elements.
///
/// @param stations what was found out about every station, in the order of the pipeline
public record Analysis(List<Finding> stations) {

    /// What is known about a station.
    ///
    /// @param input           the type of the elements it gets; empty for a source and after a problem
    /// @param output          the type of the elements it passes on; empty for a terminal operation and after a problem
    /// @param problem         what is wrong with it
    /// @param characteristics what the stream knows about the elements after the station
    public record Finding(Optional<ValueType> input, Optional<ValueType> output, Optional<Problem> problem,
            Set<Characteristic> characteristics) {

        /// Copies the characteristics.
        public Finding {
            characteristics = Collections.unmodifiableSet(characteristics.isEmpty()
                    ? EnumSet.noneOf(Characteristic.class) : EnumSet.copyOf(characteristics));
        }
    }

    /// Copies the findings.
    public Analysis {
        stations = List.copyOf(stations);
    }

    /// Checks a pipeline.
    ///
    /// @param pipeline the pipeline
    /// @return what was found out
    public static Analysis of(final Pipeline pipeline) {
        final var findings = new ArrayList<Finding>();
        var type = Optional.<ValueType>empty();
        Set<Characteristic> characteristics = EnumSet.noneOf(Characteristic.class);
        for (var i = 0; i < pipeline.stations().size(); i++) {
            final var station = pipeline.stations().get(i);
            final var input = type;
            final var problem = i == 0 && !station.operation().isSource()
                    ? Optional.of(new Problem(Problem.Kind.NO_SOURCE, Optional.empty())) : check(station, input);
            type = problem.isPresent() ? Optional.empty() : outputType(station, input);
            characteristics = type.isEmpty() ? EnumSet.noneOf(Characteristic.class)
                    : characteristicsAfter(station, input, characteristics);
            findings.add(new Finding(input, type, problem, characteristics));
        }
        return new Analysis(findings);
    }

    /// Tells whether the pipeline can run. A terminal operation is not needed for that: without one, nothing happens.
    ///
    /// @return `true` if there is a source and no problem
    public boolean isRunnable() {
        return !this.stations.isEmpty() && this.stations.stream().allMatch(finding -> finding.problem().isEmpty());
    }

    /// Returns the type of the result.
    ///
    /// @param pipeline the checked pipeline
    /// @return the type as it is written in Java, or empty without a terminal operation or after a problem
    public Optional<String> resultType(final Pipeline pipeline) {
        if (!isRunnable()) {
            return Optional.empty();
        }
        final var input = this.stations.getLast().input();
        return pipeline.terminal().map(terminal -> resultType(terminal, input.orElseThrow()));
    }

    private static String resultType(final Station terminal, final ValueType input) {
        return switch (terminal.operation()) {
            case TO_LIST -> "List<" + input.javaName() + ">";
            case TO_SET -> "Set<" + input.javaName() + ">";
            case REDUCE -> input.javaName();
            case COUNT -> "long";
            case ANY_MATCH, ALL_MATCH, NONE_MATCH -> "boolean";
            case MIN, MAX, FIND_FIRST, FIND_ANY -> input.equals(ValueType.INT) ? "OptionalInt"
                    : "Optional<" + input.javaName() + ">";
            case SUM -> "int";
            case AVERAGE -> "OptionalDouble";
            case GROUPING_BY -> "Map<" + functionType(terminal, input) + ", " + downstreamType(terminal, input) + ">";
            case PARTITIONING_BY -> "Map<Boolean, " + downstreamType(terminal, input) + ">";
            case TO_MAP -> "Map<" + functionType(terminal, input) + ", "
                    + terminal.valueFunction().orElseThrow().outputType(input).javaName() + ">";
            case JOINING, TEEING -> "String";
            case SUMMING -> "Integer";
            case AVERAGING -> "Double";
            default -> "void";
        };
    }

    private static String functionType(final Station station, final ValueType input) {
        return station.function().orElseThrow().outputType(input).javaName();
    }

    private static String downstreamType(final Station station, final ValueType input) {
        final var element = station.downstreamInput(input).javaName();
        return switch (station.downstream(Parameter.DOWNSTREAM).orElseThrow()) {
            case TO_LIST -> "List<" + element + ">";
            case TO_SET -> "Set<" + element + ">";
            case COUNTING -> "Long";
            case JOINING -> "String";
            case SUMMING -> "Integer";
            case AVERAGING -> "Double";
        };
    }

    /// Tells whether a station has nothing to sort, because the stream knows that the elements arrive in their natural
    /// order. A sequential stream then passes them on at once.
    ///
    /// @param pipeline the checked pipeline
    /// @param index    the index of the station
    /// @return `true` if the station sorts what is already sorted
    public boolean isAlreadySorted(final Pipeline pipeline, final int index) {
        final var station = pipeline.stations().get(index);
        return station.operation() == Operation.SORTED && station.isNaturalOrder() && !pipeline.parallel()
                && this.stations.get(index - 1).characteristics().contains(Characteristic.SORTED);
    }

    /// Tells whether an operation can apply a block to elements of a type.
    ///
    /// @param operation an operation with a function
    /// @param block     the block
    /// @param input     the type of the elements
    /// @return `true` if it can
    public static boolean accepts(final Operation operation, final Block block, final ValueType input) {
        if (!block.accepts(input)) {
            return false;
        }
        return switch (operation) {
            // every element has to be a valid input for the next one
            case ITERATE -> block.outputType(input).equals(input);
            case SUMMING, AVERAGING, MAP_TO_INT -> block.outputType(input).equals(ValueType.INTEGER);
            // an IntStream stays one
            case MAP, FLAT_MAP, MAP_MULTI -> !input.equals(ValueType.INT)
                    || block.outputType(input).equals(ValueType.INTEGER);
            default -> !operation.isComparing() || isKey(block, input);
        };
    }

    /// Tells whether elements can be compared by what a block makes of them.
    private static boolean isKey(final Block block, final ValueType input) {
        // an IntStream takes no comparator
        return input.equals(ValueType.INT) ? block.id().equals(Blocks.IDENTITY)
                : block.outputType(input).isComparable();
    }

    /// Tells whether an operation can process elements of a type at all.
    ///
    /// @param operation the operation
    /// @param input     the type of the elements
    /// @return `true` if it can, with a suitable function
    public static boolean accepts(final Operation operation, final ValueType input) {
        if (streamProblem(operation, input).isPresent()) {
            return false;
        }
        if (operation == Operation.JOINING) {
            return input.equals(ValueType.STRING);
        }
        final var kind = operation.functionKind();
        return kind.isEmpty() || Blocks.all().stream()
                .anyMatch(block -> block.kind() == kind.get() && accepts(operation, block, input));
    }

    /// Checks whether the stream has the operation at all.
    private static Optional<Problem> streamProblem(final Operation operation, final ValueType input) {
        if (input.equals(ValueType.INT) ? operation.isForInts() : operation.isForObjects()) {
            return Optional.empty();
        }
        return Optional.of(new Problem(input.equals(ValueType.INT) ? Problem.Kind.NOT_FOR_INT_STREAM
                : Problem.Kind.ONLY_FOR_INT_STREAM, Optional.empty()));
    }

    private static Optional<Problem> check(final Station station, final Optional<ValueType> input) {
        for (final var parameter : station.parameters().keySet()) {
            if (!isValid(station, parameter)) {
                return Optional.of(new Problem(Problem.Kind.INVALID_VALUE, Optional.of(parameter)));
            }
        }
        final var type = station.operation().isSource() ? Optional.of(ValueType.INTEGER) : input;
        // without a type, there is a problem further ahead
        return type.flatMap(elements -> checkType(station, elements));
    }

    private static Optional<Problem> checkType(final Station station, final ValueType input) {
        final var streamProblem = streamProblem(station.operation(), input);
        if (streamProblem.isPresent()) {
            return streamProblem;
        }
        for (final var parameter : station.parameters().keySet()) {
            final var fits = switch (parameter) {
                case FUNCTION -> accepts(station.operation(), station.function().orElseThrow(), input);
                case VALUE_FUNCTION -> station.valueFunction().orElseThrow().accepts(input);
                case DOWNSTREAM_FUNCTION -> station.downstreamFunction().orElseThrow().accepts(input);
                case DESCENDING -> !input.equals(ValueType.INT) || !station.isDescending();
                case DOWNSTREAM, SECOND_DOWNSTREAM -> station.downstream(parameter).orElseThrow()
                        .accepts(station.downstreamInput(input));
                default -> true;
            };
            if (!fits) {
                return Optional.of(new Problem(Problem.Kind.WRONG_TYPE, Optional.of(parameter)));
            }
        }
        return accepts(station.operation(), input) ? Optional.empty()
                : Optional.of(new Problem(Problem.Kind.WRONG_TYPE, Optional.empty()));
    }

    private static boolean isValid(final Station station, final Parameter parameter) {
        final var value = station.get(parameter);
        return switch (parameter) {
            case VALUES, MORE_VALUES -> station.operation() == Operation.WORDS
                    || station.operation() == Operation.CONCAT_WORDS || Values.numbers(value).isPresent();
            case FROM, TO, SEED -> Numbers.parse(value).isPresent();
            case COUNT -> Numbers.parse(value).orElse(-1) >= 0;
            case FUNCTION -> station.function().isPresent();
            case ARGUMENT -> station.function().map(block -> block.argument().isValid(value)).orElse(true);
            // the gatherers allocate a window at once
            case SIZE -> Numbers.parse(value).stream().anyMatch(size -> size > 0 && size <= Values.MAX_COUNT);
            case VALUE_FUNCTION -> station.valueFunction().isPresent();
            case DOWNSTREAM_FUNCTION -> station.downstreamFunction().isPresent();
            case DOWNSTREAM, SECOND_DOWNSTREAM -> station.downstream(parameter).isPresent();
            case PATH -> isPath(value);
            case DESCENDING, SEPARATOR -> true;
        };
    }

    private static boolean isPath(final String text) {
        try {
            Path.of(text);
            return true;
        } catch (InvalidPathException _) {
            return false;
        }
    }

    private static Optional<ValueType> outputType(final Station station, final Optional<ValueType> input) {
        return switch (station.operation()) {
            case NUMBERS, RANGE, ITERATE, CONCAT_NUMBERS, BINARY_FILE -> Optional.of(ValueType.INTEGER);
            case WORDS, CONCAT_WORDS, TEXT_FILE -> Optional.of(ValueType.STRING);
            case PERSONS -> Optional.of(ValueType.PERSON);
            case WINDOW_FIXED, WINDOW_SLIDING -> input.map(ValueType::listOf);
            case MAP_TO_INT -> Optional.of(ValueType.INT);
            case BOXED -> Optional.of(ValueType.INTEGER);
            case MAP, FLAT_MAP, MAP_MULTI, MAP_TO_OBJ, MAP_CONCURRENT -> input
                    .map(type -> type.equals(ValueType.INT) && station.operation() != Operation.MAP_TO_OBJ ? type
                            : station.function().orElseThrow().outputType(type));
            default -> station.operation().isTerminal() ? Optional.empty() : input;
        };
    }

    private static Set<Characteristic> characteristicsAfter(final Station station, final Optional<ValueType> input,
            final Set<Characteristic> before) {
        final var after = EnumSet.noneOf(Characteristic.class);
        after.addAll(before);
        switch (station.operation()) {
            case NUMBERS, WORDS, PERSONS, CONCAT_NUMBERS, CONCAT_WORDS, BINARY_FILE -> {
                after.add(Characteristic.ORDERED);
                after.add(Characteristic.SIZED);
            }
            case RANGE -> after.addAll(EnumSet.allOf(Characteristic.class));
            case ITERATE, TEXT_FILE -> after.add(Characteristic.ORDERED);
            case FILTER, TAKE_WHILE, DROP_WHILE -> after.remove(Characteristic.SIZED);
            case MAP, MAP_TO_INT, MAP_TO_OBJ -> {
                after.remove(Characteristic.SORTED);
                after.remove(Characteristic.DISTINCT);
            }
            case FLAT_MAP, MAP_MULTI, WINDOW_FIXED, WINDOW_SLIDING, SCAN, FOLD, MAP_CONCURRENT ->
                after.retainAll(EnumSet.of(Characteristic.ORDERED));
            case DISTINCT -> {
                after.remove(Characteristic.SIZED);
                if (input.equals(Optional.of(ValueType.INT))) {
                    // an IntStream makes a detour over objects and forgets what it knows about them
                    after.remove(Characteristic.SORTED);
                    after.remove(Characteristic.DISTINCT);
                } else {
                    after.add(Characteristic.DISTINCT);
                }
            }
            case SORTED -> {
                after.add(Characteristic.ORDERED);
                // a comparator may sort in any way: the stream only recognizes the natural order
                if (station.isNaturalOrder()) {
                    after.add(Characteristic.SORTED);
                } else {
                    after.remove(Characteristic.SORTED);
                }
            }
            default -> {
                // peek, boxed, limit and skip change nothing
            }
        }
        return after;
    }
}
