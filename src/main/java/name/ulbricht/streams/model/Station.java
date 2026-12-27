package name.ulbricht.streams.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/// A station of a pipeline: an operation and its parameters.
///
/// @param operation  what the station does
/// @param parameters the value of every parameter of the operation
public record Station(Operation operation, Map<Parameter, String> parameters) {

    /// Copies the parameters, takes the defaults for missing ones and leaves out those the operation does not have.
    public Station {
        final var all = new LinkedHashMap<>(operation.defaults());
        for (final var parameter : all.entrySet()) {
            parameter.setValue(parameters.getOrDefault(parameter.getKey(), parameter.getValue()));
        }
        parameters = Collections.unmodifiableMap(all);
    }

    /// Creates a station with the default values.
    ///
    /// @param operation what the station does
    public Station(final Operation operation) {
        this(operation, Map.of());
    }

    /// Creates a station that fits the elements it will get: its functions are the default ones if they accept them,
    /// otherwise the first that do.
    ///
    /// @param operation what the station does
    /// @param input     the type of the elements
    /// @return the station; it does not fit if no function does
    public static Station fitting(final Operation operation, final ValueType input) {
        return new Station(operation).adaptedTo(input);
    }

    /// Returns a station that fits the elements it will get: replaces only the functions and collectors that cannot
    /// process them.
    ///
    /// @param input the type of the elements
    /// @return the station; it does not fit if no function does
    public Station adaptedTo(final ValueType input) {
        var station = withFunctionFor(input);
        if (this.parameters.containsKey(Parameter.VALUE_FUNCTION)
                && valueFunction().filter(block -> !block.accepts(input)).isPresent()) {
            station = station.with(Parameter.VALUE_FUNCTION, Blocks.IDENTITY);
        }
        if (this.parameters.containsKey(Parameter.DOWNSTREAM_FUNCTION)
                && downstreamFunction().filter(block -> !block.accepts(input)).isPresent()) {
            station = station.with(Parameter.DOWNSTREAM_FUNCTION, Blocks.IDENTITY);
        }
        if (input.equals(ValueType.INT) && isDescending()) {
            station = station.with(Parameter.DESCENDING, "false");
        }
        for (final var parameter : List.of(Parameter.DOWNSTREAM, Parameter.SECOND_DOWNSTREAM)) {
            final var elements = station.downstreamInput(input);
            if (this.parameters.containsKey(parameter)
                    && downstream(parameter).filter(collector -> !collector.accepts(elements)).isPresent()) {
                station = station.with(parameter, Downstream.TO_LIST.id());
            }
        }
        return station;
    }

    private Station withFunctionFor(final ValueType input) {
        final var current = function();
        if (this.operation.isSource() || current.isEmpty()
                || Analysis.accepts(this.operation, current.get(), input)) {
            return this;
        }
        return Blocks.all().stream()
                .filter(block -> block.kind() == current.get().kind() && Analysis.accepts(this.operation, block, input))
                .findFirst()
                .map(block -> with(Parameter.FUNCTION, block.id()).with(Parameter.ARGUMENT, block.defaultArgument()))
                .orElse(this);
    }

    /// Returns the type of the elements that the downstream collectors get.
    ///
    /// @param input the type of the elements the station gets
    /// @return the type after the function that is applied before, if there is a valid one
    public ValueType downstreamInput(final ValueType input) {
        if (!this.parameters.containsKey(Parameter.DOWNSTREAM_FUNCTION)) {
            return input;
        }
        return downstreamFunction().filter(block -> block.accepts(input)).map(block -> block.outputType(input))
                .orElse(input);
    }

    /// Returns the value of a parameter.
    ///
    /// @param parameter a parameter of the operation
    /// @return the text
    public String get(final Parameter parameter) {
        final var value = this.parameters.get(parameter);
        if (value == null) {
            throw new IllegalArgumentException(this.operation + " has no parameter " + parameter);
        }
        return value;
    }

    /// Returns a copy with another value of a parameter; without effect if the operation does not have it.
    ///
    /// @param parameter the parameter
    /// @param value     the new value
    /// @return the changed station
    public Station with(final Parameter parameter, final String value) {
        final var changed = new LinkedHashMap<>(this.parameters);
        changed.put(parameter, value);
        return new Station(this.operation, changed);
    }

    /// Returns the block the station applies.
    ///
    /// @return the block, or empty if the operation takes none or the parameter names none
    public Optional<Block> function() {
        return this.operation.functionKind().flatMap(kind -> Blocks.find(kind, get(Parameter.FUNCTION)));
    }

    /// Returns the block of [Parameter#FUNCTION] with its argument, as a condition.
    ///
    /// @return the function of a valid station that applies a [Block.Kind#PREDICATE]
    public Predicate<Object> predicate() {
        return function().orElseThrow().predicate(argument());
    }

    /// Returns the block of [Parameter#FUNCTION] with its argument, as a function that turns one value into another.
    ///
    /// @return the function of a valid station that applies a [Block.Kind#MAPPER]
    public Function<Object, Object> mapper() {
        return function().orElseThrow().mapper(argument());
    }

    /// Returns the block of [Parameter#FUNCTION] with its argument, as a function that turns one value into any number
    /// of values.
    ///
    /// @return the function of a valid station that applies a [Block.Kind#FLATTENER]
    public Function<Object, Stream<Object>> flattener() {
        return function().orElseThrow().flattener(argument());
    }

    /// Returns the argument of the block.
    ///
    /// @return the text, empty if the operation has no such parameter
    public String argument() {
        return this.parameters.getOrDefault(Parameter.ARGUMENT, "");
    }

    /// Returns the block that makes the values of a map.
    ///
    /// @return the block, or empty if [Parameter#VALUE_FUNCTION] names no mapper without an argument
    public Optional<Block> valueFunction() {
        return Blocks.find(Block.Kind.MAPPER, get(Parameter.VALUE_FUNCTION))
                .filter(block -> block.argument() == Argument.NONE);
    }

    /// Returns the block that is applied to the elements of a group.
    ///
    /// @return the block, or empty if [Parameter#DOWNSTREAM_FUNCTION] names none
    public Optional<Block> downstreamFunction() {
        return Blocks.findDownstreamFunction(get(Parameter.DOWNSTREAM_FUNCTION));
    }

    /// Returns the collector of a parameter.
    ///
    /// @param parameter [Parameter#DOWNSTREAM] or [Parameter#SECOND_DOWNSTREAM]
    /// @return the collector, or empty if the parameter names none
    public Optional<Downstream> downstream(final Parameter parameter) {
        return Downstream.find(get(parameter));
    }

    /// Returns the value of a parameter that is a number.
    ///
    /// @param parameter a parameter with a valid number
    /// @return the number
    public int number(final Parameter parameter) {
        return Numbers.parse(get(parameter)).orElseThrow();
    }

    /// Tells whether the station sorts from the largest to the smallest.
    ///
    /// @return `true` if it does
    public boolean isDescending() {
        return Boolean.parseBoolean(this.parameters.get(Parameter.DESCENDING));
    }

    /// Tells whether the station compares the elements themselves, from the smallest to the largest.
    ///
    /// @return `true` for the natural order
    public boolean isNaturalOrder() {
        return this.operation.isComparing() && get(Parameter.FUNCTION).equals(Blocks.IDENTITY) && !isDescending();
    }
}
