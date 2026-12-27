package name.ulbricht.streams.run;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.ToIntFunction;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Block;
import name.ulbricht.streams.model.Blocks;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.ValueType;

/// Applies the operations that work on the plain values.
public final class Terminals {

    /// The elements that go into the same container of a collector.
    ///
    /// @param key    the key of the group; for `teeing`, the `Downstream` collector
    /// @param tokens the elements
    /// @param result what the collector makes of them
    public record Group(Object key, List<Token> tokens, Object result) {

        /// Copies the list.
        public Group {
            tokens = List.copyOf(tokens);
        }
    }

    private Terminals() {
    }

    /// Returns how a collector distributes elements.
    ///
    /// @param terminal a valid terminal station
    /// @param tokens   the elements
    /// @return the groups in the order they were started; empty if the operation does not branch
    public static List<Group> groups(final Station terminal, final List<Token> tokens) {
        return switch (terminal.operation()) {
            case GROUPING_BY -> {
                final var key = terminal.function().orElseThrow().mapper(terminal.argument());
                yield toGroups(terminal, tokens.stream().collect(
                        Collectors.groupingBy(token -> key.apply(token.value()), LinkedHashMap::new,
                                Collectors.toList())));
            }
            case PARTITIONING_BY -> {
                final var condition = terminal.function().orElseThrow().predicate(terminal.argument());
                yield toGroups(terminal, tokens.stream().collect(
                        Collectors.partitioningBy(token -> condition.test(token.value()))));
            }
            case TO_MAP -> {
                final var key = terminal.function().orElseThrow().mapper(terminal.argument());
                final var value = terminal.valueFunction().orElseThrow().mapper("");
                // a second element with the same key makes the collector fail: the first one stays the value
                yield tokens.stream().collect(Collectors.groupingBy(token -> key.apply(token.value()),
                        LinkedHashMap::new, Collectors.toList())).entrySet().stream()
                        .map(entry -> new Group(entry.getKey(), entry.getValue(),
                                value.apply(entry.getValue().getFirst().value()))).toList();
            }
            case TEEING -> Stream.of(Parameter.DOWNSTREAM, Parameter.SECOND_DOWNSTREAM)
                    .map(parameter -> terminal.downstream(parameter).orElseThrow())
                    .map(downstream -> new Group(downstream, tokens, collect(tokens, downstream.collector(identity()))))
                    .toList();
            default -> List.of();
        };
    }

    private static List<Group> toGroups(final Station terminal, final Map<?, List<Token>> tokens) {
        return tokens.entrySet().stream().map(entry -> new Group(entry.getKey(), entry.getValue(),
                collect(entry.getValue(), downstream(terminal)))).toList();
    }

    private static Object collect(final List<Token> tokens, final Collector<Object, ?, Object> collector) {
        return tokens.stream().map(Token::value).collect(collector);
    }

    private static Block identity() {
        return Blocks.find(Block.Kind.MAPPER, Blocks.IDENTITY).orElseThrow();
    }

    /// Returns the result of a terminal operation for some elements. With the elements that have arrived so far, this
    /// is the intermediate result.
    ///
    /// @param pipeline a pipeline that can run, with a terminal operation
    /// @param values   the elements that arrive there
    /// @return the result, or empty if the operation returns nothing
    public static Optional<Object> evaluate(final Pipeline pipeline, final List<?> values) {
        return evaluate(pipeline, values.stream().map(value -> value));
    }

    /// Returns what a thread of a parallel stream has made of its elements. This is the result for them, except for a
    /// mean: means cannot be combined, so the stream keeps the sum and the number of the elements.
    ///
    /// @param pipeline a pipeline that can run, with a terminal operation
    /// @param values   the elements the thread has processed
    /// @return the partial result, or empty if the operation returns nothing
    public static Optional<Object> evaluatePart(final Pipeline pipeline, final List<?> values) {
        final var terminal = pipeline.terminal().orElseThrow();
        return switch (terminal.operation()) {
            case AVERAGE -> Optional.of(sumAndCount(values, Integer.class::cast));
            case AVERAGING -> Optional.of(sumAndCount(values, number(terminal)));
            default -> evaluate(pipeline, values);
        };
    }

    private static String sumAndCount(final List<?> values, final ToIntFunction<Object> number) {
        return values.stream().mapToLong(number::applyAsInt).sum() + " / " + values.size();
    }

    static Optional<Object> evaluate(final Pipeline pipeline, final Stream<Object> values) {
        final var terminal = pipeline.terminal().orElseThrow();
        return Optional.ofNullable(switch (terminal.operation()) {
            case TO_LIST -> values.toList();
            case COUNT -> values.count();
            case REDUCE -> {
                final var operator = terminal.function().orElseThrow();
                yield values.reduce(operator.identity(), operator.operator());
            }
            case MIN -> optional(pipeline, values.min(comparator(terminal)));
            case MAX -> optional(pipeline, values.max(comparator(terminal)));
            case SUM -> values.mapToInt(Integer.class::cast).sum();
            case AVERAGE -> values.mapToInt(Integer.class::cast).average();
            case ANY_MATCH -> values.anyMatch(terminal.function().orElseThrow().predicate(terminal.argument()));
            case ALL_MATCH -> values.allMatch(terminal.function().orElseThrow().predicate(terminal.argument()));
            case NONE_MATCH -> values.noneMatch(terminal.function().orElseThrow().predicate(terminal.argument()));
            case FIND_FIRST -> optional(pipeline, values.findFirst());
            case FIND_ANY -> optional(pipeline, values.findAny());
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
                    terminal.valueFunction().orElseThrow().mapper("")));
            case TO_SET -> values.collect(Collectors.toSet());
            case JOINING -> values.map(String.class::cast)
                    .collect(Collectors.joining(terminal.get(Parameter.SEPARATOR)));
            case SUMMING -> values.collect(Collectors.summingInt(number(terminal)));
            case AVERAGING -> values.collect(Collectors.averagingInt(number(terminal)));
            case TEEING -> values.collect(Collectors.teeing(
                    terminal.downstream(Parameter.DOWNSTREAM).orElseThrow().collector(identity()),
                    terminal.downstream(Parameter.SECOND_DOWNSTREAM).orElseThrow().collector(identity()),
                    (a, b) -> a + " / " + b));
            default -> throw new IllegalArgumentException(terminal.operation() + " is no terminal operation");
        });
    }

    /// Returns an element in the way the stream does it: an `IntStream` has an optional type of its own.
    private static Object optional(final Pipeline pipeline, final Optional<Object> value) {
        if (!Analysis.of(pipeline).stations().getLast().input().equals(Optional.of(ValueType.INT))) {
            return value;
        }
        return value.map(number -> OptionalInt.of((Integer) number)).orElseGet(OptionalInt::empty);
    }

    private static Collector<Object, ?, Object> downstream(final Station station) {
        return station.downstream(Parameter.DOWNSTREAM).orElseThrow()
                .collector(station.downstreamFunction().orElseThrow());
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
