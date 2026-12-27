package name.ulbricht.streams.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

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

    /// Creates a station that fits the elements it will get: its function is the default one if that accepts them,
    /// otherwise the first that does.
    ///
    /// @param operation what the station does
    /// @param input     the type of the elements
    /// @return the station; it does not fit if no function does
    public static Station fitting(final Operation operation, final ValueType input) {
        final var station = new Station(operation);
        final var current = station.function();
        if (operation.isSource() || current.isEmpty() || Analysis.accepts(operation, current.get(), input)) {
            return station;
        }
        return Blocks.all().stream()
                .filter(block -> block.kind() == current.get().kind() && Analysis.accepts(operation, block, input))
                .findFirst()
                .map(block -> station.with(Parameter.FUNCTION, block.id())
                        .with(Parameter.ARGUMENT, block.defaultArgument()))
                .orElse(station);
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

    /// Returns the argument of the block.
    ///
    /// @return the text, empty if the operation has no such parameter
    public String argument() {
        return this.parameters.getOrDefault(Parameter.ARGUMENT, "");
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
