package name.ulbricht.streams.model;

import java.util.Optional;
import java.util.stream.Collector;
import java.util.stream.Collectors;

/// The collectors that can be used inside another one, such as for the groups of `groupingBy`.
public enum Downstream {

    /// Collects the elements in a list.
    TO_LIST("toList", "Collectors.toList()"),

    /// Collects the different elements.
    TO_SET("toSet", "Collectors.toSet()"),

    /// Counts the elements.
    COUNTING("counting", "Collectors.counting()"),

    /// Joins strings.
    JOINING("joining", "Collectors.joining(\", \")"),

    /// Adds up numbers.
    SUMMING("summing", "Collectors.summingInt($)"),

    /// Calculates the mean of numbers.
    AVERAGING("averaging", "Collectors.averagingInt($)");

    private final String id;
    private final String code;

    Downstream(final String id, final String code) {
        this.id = id;
        this.code = code;
    }

    /// Finds a collector.
    ///
    /// @param id its id
    /// @return the collector, or empty if there is none
    public static Optional<Downstream> find(final String id) {
        for (final var downstream : values()) {
            if (downstream.id.equals(id)) {
                return Optional.of(downstream);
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

    /// Tells whether the collector takes elements of a type.
    ///
    /// @param type the type of the elements
    /// @return `true` if it does
    public boolean accepts(final ValueType type) {
        return switch (this) {
            case TO_LIST, TO_SET, COUNTING -> true;
            case JOINING -> type.equals(ValueType.STRING);
            case SUMMING, AVERAGING -> type.equals(ValueType.INTEGER);
        };
    }

    /// Creates the collector.
    ///
    /// @param function the mapper to apply to every element first
    /// @return the collector
    public Collector<Object, ?, Object> collector(final Block function) {
        final var mapper = function.mapper("");
        return switch (this) {
            case TO_LIST -> object(Collectors.mapping(mapper, Collectors.toList()));
            case TO_SET -> object(Collectors.mapping(mapper, Collectors.toSet()));
            case COUNTING -> object(Collectors.counting());
            case JOINING -> object(Collectors.mapping(value -> (String) mapper.apply(value),
                    Collectors.joining(", ")));
            case SUMMING -> object(Collectors.summingInt(value -> (Integer) mapper.apply(value)));
            case AVERAGING -> object(Collectors.averagingInt(value -> (Integer) mapper.apply(value)));
        };
    }

    /// Returns the collector as Java code.
    ///
    /// @param function the mapper to apply to every element first
    /// @return an expression
    public String code(final Block function) {
        if (this == SUMMING || this == AVERAGING) {
            return this.code.replace("$", function.code(""));
        }
        return function.id().equals(Blocks.IDENTITY) || this == COUNTING ? this.code
                : "Collectors.mapping(" + function.code("") + ", " + this.code + ")";
    }

    private static <T> Collector<Object, ?, Object> object(final Collector<Object, ?, T> collector) {
        return Collectors.collectingAndThen(collector, result -> result);
    }
}
