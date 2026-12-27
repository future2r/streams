package name.ulbricht.streams.run;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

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
            default -> throw new IllegalArgumentException(terminal.operation() + " is no terminal operation");
        });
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
