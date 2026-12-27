package name.ulbricht.streams.run;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import name.ulbricht.streams.model.Block;
import name.ulbricht.streams.model.Blocks;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Station;

/// Applies the operations that work on the plain values.
public final class Terminals {

    private Terminals() {
    }

    /// Returns the result of a terminal operation for some elements. With the elements that have arrived so far, this
    /// is the intermediate result.
    ///
    /// @param terminal a valid terminal station
    /// @param values   the elements
    /// @return the result, or empty if the operation returns nothing
    public static Optional<Object> evaluate(final Station terminal, final List<?> values) {
        return evaluate(terminal, values.stream().map(value -> value));
    }

    static Optional<Object> evaluate(final Station terminal, final Stream<Object> values) {
        return Optional.ofNullable(switch (terminal.operation()) {
            case TO_LIST -> values.toList();
            case COUNT -> values.count();
            case REDUCE -> {
                final var operator = terminal.function().orElseThrow();
                yield values.reduce(operator.identity(), operator.operator());
            }
            case MIN -> values.min(comparator(terminal));
            case MAX -> values.max(comparator(terminal));
            case ANY_MATCH -> values.anyMatch(terminal.function().orElseThrow().predicate(terminal.argument()));
            case ALL_MATCH -> values.allMatch(terminal.function().orElseThrow().predicate(terminal.argument()));
            case NONE_MATCH -> values.noneMatch(terminal.function().orElseThrow().predicate(terminal.argument()));
            case FIND_FIRST -> values.findFirst();
            case FIND_ANY -> values.findAny();
            case FOR_EACH -> {
                values.forEach(_ -> {
                    // the recording shows the elements
                });
                yield null;
            }
            case GROUPING_BY -> values.collect(Collectors.groupingBy(
                    terminal.function().orElseThrow().mapper(terminal.argument()), downstream(terminal)));
            case PARTITIONING_BY -> values.collect(Collectors.partitioningBy(
                    terminal.function().orElseThrow().predicate(terminal.argument()), downstream(terminal)));
            case TO_MAP -> values.collect(Collectors.toMap(
                    terminal.function().orElseThrow().mapper(terminal.argument()),
                    terminal.mapper(Parameter.VALUE_FUNCTION).orElseThrow().mapper("")));
            case TO_SET -> values.collect(Collectors.toSet());
            case JOINING -> values.map(String.class::cast)
                    .collect(Collectors.joining(terminal.get(Parameter.SEPARATOR)));
            case SUMMING -> values.collect(Collectors.summingInt(number(terminal)));
            case AVERAGING -> values.collect(Collectors.averagingInt(number(terminal)));
            case TEEING -> {
                final var identity = Blocks.find(Block.Kind.MAPPER, Blocks.IDENTITY).orElseThrow();
                yield values.collect(Collectors.teeing(
                        terminal.downstream(Parameter.DOWNSTREAM).orElseThrow().collector(identity),
                        terminal.downstream(Parameter.SECOND_DOWNSTREAM).orElseThrow().collector(identity),
                        (a, b) -> a + " / " + b));
            }
            default -> throw new IllegalArgumentException(terminal.operation() + " is no terminal operation");
        });
    }

    private static Collector<Object, ?, Object> downstream(final Station station) {
        return station.downstream(Parameter.DOWNSTREAM).orElseThrow()
                .collector(station.mapper(Parameter.DOWNSTREAM_FUNCTION).orElseThrow());
    }

    private static ToIntFunction<Object> number(final Station station) {
        final var mapper = station.function().orElseThrow().mapper(station.argument());
        return value -> (Integer) mapper.apply(value);
    }

    /// Returns the order in which a station compares its elements.
    // the analysis allows only keys with a natural order
    @SuppressWarnings("unchecked")
    static Comparator<Object> comparator(final Station station) {
        final var key = station.function().orElseThrow().mapper(station.argument());
        final var order = Comparator.<Object, Comparable<Object>>comparing(value ->
                (Comparable<Object>) key.apply(value));
        return station.isDescending() ? order.reversed() : order;
    }
}
