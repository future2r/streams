package name.ulbricht.streams.run;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Spliterator;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.stream.Gatherer;
import java.util.stream.Gatherers;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Characteristic;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Person;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.Values;

/// Runs a pipeline as a real stream and writes down what happens. The elements travel as [Token]s, and after every
/// station the stream reports which one has left it.
public final class Recorder {

    /// The number of elements the stations pass on before the recording is stopped.
    static final int MAX_EMISSIONS = 5000;

    /// The length of a text at which the recording is stopped: operations that append text can multiply it.
    static final int MAX_TEXT_LENGTH = 10_000;

    /// The number of threads that process a parallel stream.
    static final int THREADS = 4;

    /// How long a parallel stream works on an element of the source.
    private static final long WORK_NANOS = 100_000;

    /// How long the first elements of `mapConcurrent` are in work.
    private static final long PAUSE_MILLIS = 50;

    /// Stops a stream that runs for too long.
    private static final class TooLongException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        TooLongException() {
            super(null, null, false, false);
        }
    }

    /// The elements a thread has collected for the terminal operation.
    ///
    /// @param id     the number of the partial result
    /// @param tokens the elements
    private record PartialResult(int id, List<Token> tokens) {
    }

    private final Pipeline pipeline;
    private final Analysis analysis;
    private final List<Token> source = new ArrayList<>();
    private final AtomicInteger nextToken = new AtomicInteger();
    private final AtomicInteger nextPartialResult = new AtomicInteger();

    // the threads of a parallel stream share these: only within synchronized methods
    private final List<Step> events = new ArrayList<>();
    private final List<SourcePart> parts = new ArrayList<>();
    private final Map<Thread, Integer> lanes = new HashMap<>();
    private int emissions;
    private boolean tooLong;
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
        try {
            return run(openSource(this.pipeline.stations().getFirst()));
        } catch (final IOException e) {
            return finish(Recording.Ending.FAILED, Optional.empty(), Optional.of(FileSource.messageOf(e)));
        }
    }

    private Recording run(final Spliterator<Token> elements) {
        final var stations = this.pipeline.stations();
        final var terminal = this.pipeline.terminal();
        var stream = StreamSupport.stream(elements, this.pipeline.parallel())
                .peek(token -> {
                    if (this.pipeline.parallel()) {
                        work();
                    }
                    emit(0, token);
                });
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
            final var result = this.pipeline.parallel() ? runParallel(terminal.get(), stream)
                    : Terminals.evaluate(this.pipeline, stream.map(Token::value));
            return finish(Recording.Ending.COMPLETED, result, Optional.empty());
        } catch (final RuntimeException e) {
            return this.tooLong ? finish(Recording.Ending.STOPPED, Optional.empty(), Optional.empty())
                    : finish(Recording.Ending.FAILED, Optional.empty(), Optional.of(messageOf(e)));
        }
    }

    /// Runs the stream in a pool of its own, so that the number of threads does not depend on the computer. Closing the
    /// pool waits until every thread has finished.
    private Optional<Object> runParallel(final Station terminal, final Stream<Token> stream) {
        try (var pool = new ForkJoinPool(THREADS)) {
            return pool.invoke(ForkJoinTask.adapt(() -> isCombined(terminal)
                    ? Terminals.evaluate(this.pipeline, collect(stream).tokens().stream().map(Token::value))
                    : Terminals.evaluate(this.pipeline, stream.map(Token::value))));
        }
    }

    /// Lets an element take as long as if there was something to calculate. Otherwise, the first thread is often done
    /// before the others have started.
    private static void work() {
        final var start = System.nanoTime();
        while (System.nanoTime() - start < WORK_NANOS) {
            Thread.onSpinWait();
        }
    }

    /// Lets the first elements of `mapConcurrent` take so long that they are in work at the same time.
    private static void pause() {
        try {
            Thread.sleep(PAUSE_MILLIS);
        } catch (InterruptedException _) {
            // the stream needs no more elements
            Thread.currentThread().interrupt();
        }
    }

    /// Tells whether a terminal operation of a parallel stream combines partial results.
    static boolean isCombined(final Station terminal) {
        return switch (terminal.operation()) {
            case COUNT, FOR_EACH, ANY_MATCH, ALL_MATCH, NONE_MATCH, FIND_FIRST, FIND_ANY -> false;
            default -> true;
        };
    }

    /// Collects the elements in the way the terminal operations do it: every thread fills partial results of its own,
    /// which are then combined in pairs.
    private PartialResult collect(final Stream<Token> stream) {
        final var station = this.pipeline.stations().size() - 1;
        return stream.collect(
                () -> new PartialResult(this.nextPartialResult.getAndIncrement(), new ArrayList<>()),
                (partial, token) -> {
                    partial.tokens().add(token);
                    add(Step.Kind.CONSUME, station, Optional.of(token), partial.id(), Step.NO_PART);
                },
                (partial, other) -> {
                    partial.tokens().addAll(other.tokens());
                    add(Step.Kind.COMBINE, station, Optional.empty(), partial.id(), other.id());
                });
    }

    private static String messageOf(final RuntimeException exception) {
        // a parallel stream wraps the exception of its thread
        Throwable root = exception;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.toString() : root.getMessage();
    }

    private Recording finish(final Recording.Ending ending, final Optional<Object> result,
            final Optional<String> failure) {
        final var steps = steps(ending == Recording.Ending.COMPLETED);
        if (ending == Recording.Ending.COMPLETED) {
            steps.add(new Step(Step.Kind.RESULT, this.pipeline.stations().size() - 1, Optional.empty(), 0,
                    Step.NO_PART, Step.NO_PART));
        }
        return new Recording(this.pipeline, this.source, this.parts, steps, ending, result, failure, this.truncated);
    }

    private synchronized void emit(final int station, final Token token) {
        if (this.emissions == MAX_EMISSIONS
                || token.value() instanceof final String text && text.length() > MAX_TEXT_LENGTH) {
            this.tooLong = true;
            throw new TooLongException();
        }
        this.emissions++;
        add(Step.Kind.EMIT, station, Optional.of(token), Step.NO_PART, Step.NO_PART);
    }

    private synchronized void add(final Step.Kind kind, final int station, final Optional<Token> token,
            final int part, final int other) {
        final var lane = this.lanes.computeIfAbsent(Thread.currentThread(), _ -> this.lanes.size());
        this.events.add(new Step(kind, station, token, lane, part, other));
    }

    private Token derive(final Token input, final Object value) {
        return new Token(this.nextToken.getAndIncrement(), value, input.origins(), List.of(input.id()));
    }

    private Token merge(final List<Token> inputs, final Object value) {
        return new Token(this.nextToken.getAndIncrement(), value,
                inputs.stream().flatMap(token -> token.origins().stream()).distinct().toList(),
                inputs.stream().map(Token::id).toList());
    }

    private Spliterator<Token> openSource(final Station station) throws IOException {
        if (station.operation() == Operation.ITERATE) {
            return new Endless(iterate(station).spliterator());
        }
        final var elements = switch (station.operation()) {
            case NUMBERS -> list(Values.numbers(station.get(Parameter.VALUES)).orElseThrow());
            case WORDS -> list(Values.words(station.get(Parameter.VALUES)));
            case PERSONS -> list(Person.SAMPLES);
            case RANGE -> list(range(station));
            case CONCAT_NUMBERS -> Stream.concat(list(Values.numbers(station.get(Parameter.VALUES)).orElseThrow()),
                    list(Values.numbers(station.get(Parameter.MORE_VALUES)).orElseThrow()));
            case CONCAT_WORDS -> Stream.concat(list(Values.words(station.get(Parameter.VALUES))),
                    list(Values.words(station.get(Parameter.MORE_VALUES))));
            // one more than a recording takes, so that the rest is noticed
            case TEXT_FILE -> list(FileSource.lines(station.get(Parameter.PATH), Values.MAX_COUNT + 1,
                    MAX_TEXT_LENGTH + 1));
            case BINARY_FILE -> list(FileSource.bytes(station.get(Parameter.PATH), Values.MAX_COUNT + 1));
            default -> throw new IllegalArgumentException(station.operation() + " is no source");
        };
        final var whole = new SourcePart(0, Step.NO_PART, 0, this.source.size());
        this.parts.add(whole);
        return new Splitting(elements.spliterator(), whole);
    }

    private Stream<Token> list(final List<?> values) {
        final var tokens = new ArrayList<Token>();
        for (final var value : values) {
            if (this.source.size() == Values.MAX_COUNT) {
                this.truncated = true;
                break;
            }
            final var token = new Token(this.nextToken.getAndIncrement(), value, List.of(this.source.size()),
                    List.of());
            tokens.add(token);
            this.source.add(token);
        }
        return tokens.stream();
    }

    private static List<Integer> range(final Station station) {
        final long from = station.number(Parameter.FROM);
        // one more than a recording takes, so that the rest is noticed
        final var to = Math.min(station.number(Parameter.TO), from + Values.MAX_COUNT + 1);
        return IntStream.range((int) from, (int) to).boxed().toList();
    }

    private Stream<Token> iterate(final Station station) {
        final var next = station.function().orElseThrow().mapper(station.argument());
        final var seed = new Token(this.nextToken.getAndIncrement(), station.number(Parameter.SEED), List.of(0),
                List.of());
        return Stream.iterate(seed, token -> new Token(this.nextToken.getAndIncrement(), next.apply(token.value()),
                List.of(token.origins().getFirst() + 1), List.of()));
    }

    private Stream<Token> append(final Stream<Token> stream, final Station station) {
        final var function = station.function();
        final var argument = station.argument();
        return switch (station.operation()) {
            case FILTER -> {
                final var condition = function.orElseThrow().predicate(argument);
                yield stream.filter(token -> condition.test(token.value()));
            }
            case MAP, MAP_TO_INT, MAP_TO_OBJ -> {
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
            // the recording itself looks at every element, and all of them are objects
            case PEEK, BOXED -> stream;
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
            case WINDOW_FIXED -> windows(stream, Gatherers.windowFixed(station.number(Parameter.SIZE)));
            case WINDOW_SLIDING -> windows(stream, Gatherers.windowSliding(station.number(Parameter.SIZE)));
            case SCAN -> stream.gather(Gatherers.scan(() -> initial(station), combiner(station)));
            case FOLD -> stream.gather(Gatherers.fold(() -> initial(station), combiner(station)));
            case MAP_CONCURRENT -> {
                final var mapper = function.orElseThrow().mapper(argument);
                final var size = station.number(Parameter.SIZE);
                final var started = new AtomicInteger();
                yield stream.gather(Gatherers.mapConcurrent(size, token -> {
                    if (started.getAndIncrement() < size) {
                        pause();
                    }
                    return derive(token, mapper.apply(token.value()));
                }));
            }
            default -> throw new IllegalArgumentException(station.operation() + " is no intermediate operation");
        };
    }

    private Stream<Token> windows(final Stream<Token> stream, final Gatherer<Token, ?, List<Token>> gatherer) {
        return stream.gather(gatherer).map(window -> merge(window, window.stream().map(Token::value).toList()));
    }

    private Token initial(final Station station) {
        return merge(List.of(), station.function().orElseThrow().identity());
    }

    private BiFunction<Token, Token, Token> combiner(final Station station) {
        final var operator = station.function().orElseThrow().operator();
        return (state, token) -> merge(List.of(state, token), operator.apply(state.value(), token.value()));
    }

    /// Adds to the events what the next station does with every element that leaves a station. A thread processes an
    /// element completely before it takes the next one, so its following event tells whether the station has passed the
    /// element on.
    ///
    /// @param complete whether the run came to its end; otherwise it is open what happens to the last element
    private List<Step> steps(final boolean complete) {
        final var steps = new ArrayList<Step>();
        final var following = followingEvents();
        final var emitted = emittedLater();
        for (var i = 0; i < this.events.size(); i++) {
            final var event = this.events.get(i);
            steps.add(event);
            if (event.kind() == Step.Kind.EMIT && event.station() + 1 < this.pipeline.stations().size()) {
                reaction(event, Optional.ofNullable(following.get(i)), emitted.get(event.station() + 1), complete)
                        .ifPresent(kind -> steps.add(new Step(kind, event.station() + 1, event.token(), event.lane(),
                                Step.NO_PART, Step.NO_PART)));
            }
        }
        return steps;
    }

    /// Returns what the next station does with an element, or empty if it passes it on at once.
    private Optional<Step.Kind> reaction(final Step event, final Optional<Step> following,
            final Set<Integer> emitted, final boolean complete) {
        final var index = event.station() + 1;
        final var station = this.pipeline.stations().get(index);
        if (station.operation().isTerminal()) {
            return this.pipeline.parallel() && isCombined(station) ? Optional.empty()
                    : Optional.of(Step.Kind.CONSUME);
        }
        if (isWaiting(index)) {
            return Optional.of(Step.Kind.HOLD);
        }
        final var id = event.token().orElseThrow().id();
        if (following.isPresent() ? isPassedOn(id, index, following.get()) : !complete) {
            return Optional.empty();
        }
        // in a parallel stream, the operations with a state collect everything before they pass anything on
        return Optional.of(emitted.contains(id) ? Step.Kind.HOLD : Step.Kind.DROP);
    }

    /// Tells whether a station always keeps its elements for a while.
    private boolean isWaiting(final int index) {
        return switch (this.pipeline.stations().get(index).operation()) {
            case SORTED -> !this.analysis.isAlreadySorted(this.pipeline, index);
            case WINDOW_FIXED, WINDOW_SLIDING, FOLD, MAP_CONCURRENT -> true;
            default -> false;
        };
    }

    private boolean isPassedOn(final int id, final int station, final Step following) {
        return following.kind() == Step.Kind.EMIT && following.station() == station
                && following.usedTokens(this.pipeline).contains(id);
    }

    /// Returns for the index of every event the next one of the same thread, if there is one.
    private Map<Integer, Step> followingEvents() {
        final var following = new HashMap<Integer, Step>();
        final var last = new HashMap<Integer, Step>();
        for (var i = this.events.size() - 1; i >= 0; i--) {
            final var event = this.events.get(i);
            final var next = last.put(event.lane(), event);
            if (next != null) {
                following.put(i, next);
            }
        }
        return following;
    }

    /// Returns for every station the ids of the elements it uses for those it passes on.
    private List<Set<Integer>> emittedLater() {
        final var emitted = new ArrayList<Set<Integer>>();
        this.pipeline.stations().forEach(_ -> emitted.add(new HashSet<>()));
        for (final var event : this.events) {
            if (event.kind() == Step.Kind.EMIT) {
                emitted.get(event.station()).addAll(event.usedTokens(this.pipeline));
            }
        }
        return emitted;
    }

    private synchronized SourcePart[] split(final SourcePart part, final int middle) {
        final var first = new SourcePart(this.parts.size(), part.id(), part.from(), middle);
        final var second = new SourcePart(this.parts.size() + 1, part.id(), middle, part.to());
        this.parts.add(first);
        this.parts.add(second);
        add(Step.Kind.SPLIT, 0, Optional.empty(), part.id(), Step.NO_PART);
        return new SourcePart[] {first, second};
    }

    /// Writes down how a parallel stream splits the source.
    private final class Splitting implements Spliterator<Token> {

        private final Spliterator<Token> elements;
        private SourcePart part;

        Splitting(final Spliterator<Token> elements, final SourcePart part) {
            this.elements = elements;
            this.part = part;
        }

        @Override
        public boolean tryAdvance(final Consumer<? super Token> action) {
            return this.elements.tryAdvance(action);
        }

        @Override
        public void forEachRemaining(final Consumer<? super Token> action) {
            this.elements.forEachRemaining(action);
        }

        @Override
        public Spliterator<Token> trySplit() {
            final var first = this.elements.trySplit();
            if (first == null) {
                return null;
            }
            final var halves = split(this.part, this.part.from() + (int) first.estimateSize());
            this.part = halves[1];
            return new Splitting(first, halves[0]);
        }

        @Override
        public long estimateSize() {
            return this.elements.estimateSize();
        }

        @Override
        public int characteristics() {
            return Recorder.this.analysis.stations().getFirst().characteristics().contains(Characteristic.SIZED)
                    ? this.elements.characteristics()
                    : this.elements.characteristics() & ~(Spliterator.SIZED | Spliterator.SUBSIZED);
        }
    }

    /// Ends an endless source after [Values#MAX_COUNT] elements.
    private final class Endless implements Spliterator<Token> {

        private final Spliterator<Token> elements;
        private int count;

        Endless(final Spliterator<Token> elements) {
            this.elements = elements;
        }

        @Override
        public boolean tryAdvance(final Consumer<? super Token> action) {
            if (this.count == Values.MAX_COUNT) {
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
