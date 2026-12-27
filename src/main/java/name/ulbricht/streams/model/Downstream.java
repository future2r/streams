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
    /// @param function the mapper, predicate or flattener to apply to every element first
    /// @return the collector
    public Collector<Object, ?, Object> collector(final Block function) {
        return switch (function.kind()) {
            case PREDICATE -> Collectors.filtering(function.predicate(""), collector());
            case FLATTENER -> Collectors.flatMapping(function.flattener(""), collector());
            default -> Collectors.mapping(function.mapper(""), collector());
        };
    }

    private Collector<Object, ?, Object> collector() {
        return switch (this) {
            case TO_LIST -> object(Collectors.toList());
            case TO_SET -> object(Collectors.toSet());
            case COUNTING -> object(Collectors.counting());
            case JOINING -> object(Collectors.mapping(String.class::cast, Collectors.joining(", ")));
            case SUMMING -> object(Collectors.summingInt(Integer.class::cast));
            case AVERAGING -> object(Collectors.averagingInt(Integer.class::cast));
        };
    }

    /// Returns the collector as Java code.
    ///
    /// @param function the mapper, predicate or flattener to apply to every element first
    /// @return an expression
    public String code(final Block function) {
        return isWrapped(function) ? "Collectors." + methodOf(function) + "(" + function.code("") + ", "
                + this.code.replace("$", "x -> x") + ")" : this.code.replace("$", function.code(""));
    }

    /// Tells whether it takes a collector of its own to apply a block to the elements.
    ///
    /// @param function the mapper, predicate or flattener to apply to every element first
    /// @return `false` if this collector does it itself, or if the block makes no difference
    public boolean isWrapped(final Block function) {
        return function.kind() != Block.Kind.MAPPER || !function.id().equals(Blocks.IDENTITY)
                && this != COUNTING && this != SUMMING && this != AVERAGING;
    }

    /// Returns the method that applies a block to the elements before they are collected.
    ///
    /// @param function a mapper, predicate or flattener
    /// @return the name of the method of `Collectors`
    public static String methodOf(final Block function) {
        return switch (function.kind()) {
            case PREDICATE -> "filtering";
            case FLATTENER -> "flatMapping";
            default -> "mapping";
        };
    }

    private static <T> Collector<Object, ?, Object> object(final Collector<Object, ?, T> collector) {
        return Collectors.collectingAndThen(collector, result -> result);
    }
}
