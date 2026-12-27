package name.ulbricht.streams.run;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Person;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.Values;

/// Runs a pipeline as a real stream and writes down what happens. The elements travel as [Token]s, and after every
/// station the stream reports which one has left it.
public final class Recorder {

    /// The number of elements a recording takes from a source.
    public static final int MAX_ELEMENTS = 200;

    /// The number of elements the stations pass on before the recording is stopped.
    static final int MAX_EMISSIONS = 5000;

    /// An element that has left a station.
    private record Emission(int station, Token token) {
    }

    /// Stops a stream that runs for too long.
    private static final class TooLongException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        TooLongException() {
            super(null, null, false, false);
        }
    }

    private final Pipeline pipeline;
    private final Analysis analysis;
    private final List<Emission> emissions = new ArrayList<>();
    private final List<Token> source = new ArrayList<>();
    private int nextId;
    private boolean truncated;

    private Recorder(final Pipeline pipeline, final Analysis analysis) {
        this.pipeline = pipeline;
        this.analysis = analysis;
    }

    /// Runs a pipeline.
    ///
    /// @param pipeline a pipeline that can run, see [Analysis#isRunnable()]
    /// @return what happened
    /// @throws IllegalArgumentException if the pipeline cannot run
    public static Recording record(final Pipeline pipeline) {
        final var analysis = Analysis.of(pipeline);
        if (!analysis.isRunnable()) {
            throw new IllegalArgumentException("The pipeline cannot run");
        }
        return new Recorder(pipeline, analysis).run();
    }

    private Recording run() {
        final var stations = this.pipeline.stations();
        final var terminal = this.pipeline.terminal();
        var stream = openSource(stations.getFirst()).peek(token -> emit(0, token));
        for (var i = 1; i < stations.size() - (terminal.isPresent() ? 1 : 0); i++) {
            final var index = i;
            if (!this.analysis.isAlreadySorted(this.pipeline, i)) {
                stream = append(stream, stations.get(i));
            }
            stream = stream.peek(token -> emit(index, token));
        }
        if (terminal.isEmpty()) {
            return finish(Recording.Ending.NOT_STARTED, Optional.empty(), Optional.empty());
        }
        try {
            final var result = Terminals.evaluate(terminal.get(), stream.map(Token::value));
            return finish(Recording.Ending.COMPLETED, result, Optional.empty());
        } catch (TooLongException _) {
            return finish(Recording.Ending.STOPPED, Optional.empty(), Optional.empty());
        }
    }

    private Recording finish(final Recording.Ending ending, final Optional<Object> result,
            final Optional<String> failure) {
        final var steps = steps(ending == Recording.Ending.COMPLETED);
        if (ending == Recording.Ending.COMPLETED) {
            steps.add(new Step(Step.Kind.RESULT, this.pipeline.stations().size() - 1, Optional.empty()));
        }
        return new Recording(this.pipeline, this.source, steps, ending, result, failure, this.truncated);
    }

    private void emit(final int station, final Token token) {
        if (this.emissions.size() == MAX_EMISSIONS) {
            throw new TooLongException();
        }
        this.emissions.add(new Emission(station, token));
    }

    private Token derive(final Token input, final Object value) {
        return new Token(this.nextId++, value, input.origins(), List.of(input.id()));
    }

    private Stream<Token> openSource(final Station station) {
        return switch (station.operation()) {
            case NUMBERS -> list(Values.numbers(station.get(Parameter.VALUES)).orElseThrow());
            case WORDS -> list(Values.words(station.get(Parameter.VALUES)));
            case PERSONS -> list(Person.SAMPLES);
            case RANGE -> list(range(station));
            case CONCAT_NUMBERS -> Stream.concat(list(Values.numbers(station.get(Parameter.VALUES)).orElseThrow()),
                    list(Values.numbers(station.get(Parameter.MORE_VALUES)).orElseThrow()));
            case CONCAT_WORDS -> Stream.concat(list(Values.words(station.get(Parameter.VALUES))),
                    list(Values.words(station.get(Parameter.MORE_VALUES))));
            case ITERATE -> iterate(station);
            default -> throw new IllegalArgumentException(station.operation() + " is no source");
        };
    }

    private Stream<Token> list(final List<?> values) {
        final var tokens = new ArrayList<Token>();
        for (final var value : values) {
            if (this.source.size() == MAX_ELEMENTS) {
                this.truncated = true;
                break;
            }
            final var token = new Token(this.nextId++, value, List.of(this.source.size()), List.of());
            tokens.add(token);
            this.source.add(token);
        }
        return tokens.stream();
    }

    private static List<Integer> range(final Station station) {
        final long from = station.number(Parameter.FROM);
        // one more than a recording takes, so that the rest is noticed
        final var to = Math.min(station.number(Parameter.TO), from + MAX_ELEMENTS + 1);
        return IntStream.range((int) from, (int) to).boxed().toList();
    }

    private Stream<Token> iterate(final Station station) {
        final var next = station.function().orElseThrow().mapper(station.argument());
        final var seed = new Token(this.nextId++, station.number(Parameter.SEED), List.of(0), List.of());
        final var endless = Stream.iterate(seed,
                token -> new Token(this.nextId++, next.apply(token.value()), List.of(token.origins().getFirst() + 1),
                        List.of()));
        return StreamSupport.stream(new Capped(endless.spliterator()), false);
    }

    private Stream<Token> append(final Stream<Token> stream, final Station station) {
        final var function = station.function();
        final var argument = station.argument();
        return switch (station.operation()) {
            case FILTER -> {
                final var condition = function.orElseThrow().predicate(argument);
                yield stream.filter(token -> condition.test(token.value()));
            }
            case MAP -> {
                final var mapper = function.orElseThrow().mapper(argument);
                yield stream.map(token -> derive(token, mapper.apply(token.value())));
            }
            case FLAT_MAP -> {
                final var flattener = function.orElseThrow().flattener(argument);
                yield stream.flatMap(token -> flattener.apply(token.value()).map(value -> derive(token, value)));
            }
            case MAP_MULTI -> {
                final var flattener = function.orElseThrow().flattener(argument);
                yield stream.<Token>mapMulti((token, sink) ->
                        flattener.apply(token.value()).forEach(value -> sink.accept(derive(token, value))));
            }
            // the recording itself looks at every element
            case PEEK -> stream;
            // the comparator hides a natural order from the stream: see Analysis.isAlreadySorted
            case SORTED -> {
                final var order = Terminals.comparator(station);
                yield stream.sorted((a, b) -> order.compare(a.value(), b.value()));
            }
            case DISTINCT -> stream.distinct();
            case LIMIT -> stream.limit(station.number(Parameter.COUNT));
            case SKIP -> stream.skip(station.number(Parameter.COUNT));
            case TAKE_WHILE -> {
                final var condition = function.orElseThrow().predicate(argument);
                yield stream.takeWhile(token -> condition.test(token.value()));
            }
            case DROP_WHILE -> {
                final var condition = function.orElseThrow().predicate(argument);
                yield stream.dropWhile(token -> condition.test(token.value()));
            }
            default -> throw new IllegalArgumentException(station.operation() + " is no intermediate operation");
        };
    }

    /// Adds to the emissions what the next station does with every element. It processes an element completely before
    /// the next one arrives, so the following emission tells whether it has passed the element on.
    ///
    /// @param complete whether the run came to its end; otherwise it is open what happens to the last element
    private List<Step> steps(final boolean complete) {
        final var stations = this.pipeline.stations();
        final var steps = new ArrayList<Step>();
        for (var i = 0; i < this.emissions.size(); i++) {
            final var emission = this.emissions.get(i);
            final var token = Optional.of(emission.token());
            steps.add(new Step(Step.Kind.EMIT, emission.station(), token));
            final var next = emission.station() + 1;
            if (next == stations.size()) {
                continue;
            }
            final var operation = stations.get(next).operation();
            if (operation.isTerminal()) {
                steps.add(new Step(Step.Kind.CONSUME, next, token));
            } else if (operation == Operation.SORTED && !this.analysis.isAlreadySorted(this.pipeline, next)) {
                steps.add(new Step(Step.Kind.HOLD, next, token));
            } else if (i + 1 < this.emissions.size() ? !isPassedOn(emission, this.emissions.get(i + 1)) : complete) {
                steps.add(new Step(Step.Kind.DROP, next, token));
            }
        }
        return steps;
    }

    private static boolean isPassedOn(final Emission emission, final Emission following) {
        return following.station() == emission.station() + 1 && (following.token().id() == emission.token().id()
                || following.token().inputs().contains(emission.token().id()));
    }

    /// Ends an endless source after [#MAX_ELEMENTS] elements.
    private final class Capped implements Spliterator<Token> {

        private final Spliterator<Token> elements;
        private int count;

        Capped(final Spliterator<Token> elements) {
            this.elements = elements;
        }

        @Override
        public boolean tryAdvance(final Consumer<? super Token> action) {
            if (this.count == MAX_ELEMENTS) {
                Recorder.this.truncated = true;
                return false;
            }
            this.count++;
            return this.elements.tryAdvance(action);
        }

        @Override
        public Spliterator<Token> trySplit() {
            // the real source would put all these elements into its first part
            return null;
        }

        @Override
        public long estimateSize() {
            return this.elements.estimateSize();
        }

        @Override
        public int characteristics() {
            return this.elements.characteristics();
        }
    }
}
