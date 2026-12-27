package name.ulbricht.streams.model;

import java.util.ArrayList;
import java.util.Collections;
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
                    : characteristicsAfter(station, characteristics);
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

    /// Tells whether a station has nothing to sort, because the stream knows that the elements arrive in their natural
    /// order. The stream then passes them on at once.
    ///
    /// @param pipeline the checked pipeline
    /// @param index    the index of the station
    /// @return `true` if the station sorts what is already sorted
    public boolean isAlreadySorted(final Pipeline pipeline, final int index) {
        final var station = pipeline.stations().get(index);
        return station.operation() == Operation.SORTED && station.isNaturalOrder()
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
            default -> !operation.isComparing() || block.outputType(input).isComparable();
        };
    }

    private static Optional<Problem> check(final Station station, final Optional<ValueType> input) {
        for (final var parameter : station.parameters().keySet()) {
            if (!isValid(station, parameter)) {
                return Optional.of(new Problem(Problem.Kind.INVALID_VALUE, Optional.of(parameter)));
            }
        }
        final var type = station.operation().isSource() ? Optional.of(ValueType.INTEGER) : input;
        // without a type, there is a problem further ahead
        if (type.isPresent() && station.function()
                .filter(block -> !accepts(station.operation(), block, type.get())).isPresent()) {
            return Optional.of(new Problem(Problem.Kind.WRONG_TYPE, Optional.of(Parameter.FUNCTION)));
        }
        return Optional.empty();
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
            case DESCENDING -> true;
        };
    }

    private static Optional<ValueType> outputType(final Station station, final Optional<ValueType> input) {
        return switch (station.operation()) {
            case NUMBERS, RANGE, ITERATE, CONCAT_NUMBERS -> Optional.of(ValueType.INTEGER);
            case WORDS, CONCAT_WORDS -> Optional.of(ValueType.STRING);
            case PERSONS -> Optional.of(ValueType.PERSON);
            case MAP, FLAT_MAP, MAP_MULTI -> input.map(type -> station.function().orElseThrow().outputType(type));
            default -> station.operation().isTerminal() ? Optional.empty() : input;
        };
    }

    private static Set<Characteristic> characteristicsAfter(final Station station, final Set<Characteristic> before) {
        final var after = EnumSet.noneOf(Characteristic.class);
        after.addAll(before);
        switch (station.operation()) {
            case NUMBERS, WORDS, PERSONS, CONCAT_NUMBERS, CONCAT_WORDS -> {
                after.add(Characteristic.ORDERED);
                after.add(Characteristic.SIZED);
            }
            case RANGE -> after.addAll(EnumSet.allOf(Characteristic.class));
            case ITERATE -> after.add(Characteristic.ORDERED);
            case FILTER, TAKE_WHILE, DROP_WHILE -> after.remove(Characteristic.SIZED);
            case MAP -> {
                after.remove(Characteristic.SORTED);
                after.remove(Characteristic.DISTINCT);
            }
            case FLAT_MAP, MAP_MULTI -> after.retainAll(EnumSet.of(Characteristic.ORDERED));
            case DISTINCT -> {
                after.remove(Characteristic.SIZED);
                after.add(Characteristic.DISTINCT);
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
                // peek, limit and skip change nothing
            }
        }
        return after;
    }
}
