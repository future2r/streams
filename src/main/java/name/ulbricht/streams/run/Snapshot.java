package name.ulbricht.streams.run;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Pipeline;

/// The state of a pipeline after some steps of a recording.
///
/// @param stations       the state of every station
/// @param collected      the elements the terminal operation has taken
/// @param result         the result of the terminal operation, or the intermediate one from the elements so far; empty
///                       if there is none
/// @param partialResults the partial results of a parallel stream by their number, in the order they were started
/// @param splitParts     the parts of the source that have been split
public record Snapshot(List<StationState> stations, List<Token> collected, Optional<Object> result,
        Map<Integer, PartialResult> partialResults, List<Integer> splitParts) {

    /// The state of a station.
    ///
    /// @param received the number of elements that have arrived
    /// @param passed   the number of elements it has passed on
    /// @param leaving  the elements it has passed on that have not arrived at the next station
    /// @param held     the elements it keeps for later
    /// @param dropped  the elements that ended here
    public record StationState(int received, int passed, List<Token> leaving, List<Token> held,
            List<Token> dropped) {

        /// Copies the lists.
        public StationState {
            leaving = List.copyOf(leaving);
            held = List.copyOf(held);
            dropped = List.copyOf(dropped);
        }
    }

    /// A partial result of a parallel stream.
    ///
    /// @param lane   the number of the thread that has changed it last
    /// @param tokens its elements
    /// @param result the result for these elements
    public record PartialResult(int lane, List<Token> tokens, Optional<Object> result) {

        /// Copies the list.
        public PartialResult {
            tokens = List.copyOf(tokens);
        }
    }

    /// Copies the lists.
    public Snapshot {
        stations = List.copyOf(stations);
        collected = List.copyOf(collected);
        splitParts = List.copyOf(splitParts);
    }

    /// Calculates the state after some steps.
    ///
    /// @param recording the recording
    /// @param count     the number of steps that have been done, from 0 to all
    /// @return the state
    public static Snapshot of(final Recording recording, final int count) {
        final var state = new State(recording);
        recording.steps().subList(0, count).forEach(state::apply);
        return state.toSnapshot(count > 0 && count == recording.steps().size());
    }

    /// The counters and lists that change with every step.
    private static final class Counters {

        private int received;
        private int passed;
        private final List<Token> leaving = new ArrayList<>();
        private final List<Token> held = new ArrayList<>();
        private final List<Token> dropped = new ArrayList<>();

        StationState toState() {
            return new StationState(this.received, this.passed, this.leaving, this.held, this.dropped);
        }
    }

    /// The state of all stations while the steps are done one after the other.
    private static final class State {

        private final Recording recording;
        private final List<Counters> stations = new ArrayList<>();
        private final List<Token> collected = new ArrayList<>();
        private final Map<Integer, List<Token>> partialResults = new LinkedHashMap<>();
        private final Map<Integer, Integer> lanes = new LinkedHashMap<>();
        private final List<Integer> splitParts = new ArrayList<>();

        State(final Recording recording) {
            this.recording = recording;
            recording.pipeline().stations().forEach(_ -> this.stations.add(new Counters()));
        }

        void apply(final Step step) {
            final var station = this.stations.get(step.station());
            switch (step.kind()) {
                case SPLIT -> this.splitParts.add(step.part());
                case EMIT -> {
                    if (step.station() > 0) {
                        take(step);
                        release(step);
                    }
                    station.passed++;
                    station.leaving.add(step.token().orElseThrow());
                }
                case DROP -> {
                    take(step);
                    station.dropped.add(step.token().orElseThrow());
                }
                case HOLD -> {
                    take(step);
                    station.held.add(step.token().orElseThrow());
                }
                case CONSUME -> {
                    final var token = step.token().orElseThrow();
                    take(step);
                    this.collected.add(token);
                    if (step.part() != Step.NO_PART) {
                        addToPartialResult(step, List.of(token));
                    }
                }
                case COMBINE -> {
                    // a thread that got no element has made its partial result unnoticed
                    final var other = Optional.ofNullable(this.partialResults.remove(step.other()));
                    addToPartialResult(step, other.orElse(List.of()));
                }
                default -> this.stations.forEach(counters -> {
                    counters.leaving.clear();
                    counters.held.clear();
                });
            }
        }

        private void addToPartialResult(final Step step, final List<Token> tokens) {
            this.partialResults.computeIfAbsent(step.part(), _ -> new ArrayList<>()).addAll(tokens);
            this.lanes.put(step.part(), step.lane());
        }

        /// Takes the element, or those it was made from, from the way between the station before and this one.
        private void take(final Step step) {
            final var used = step.usedTokens(this.recording.pipeline());
            final var before = this.stations.get(step.station() - 1).leaving;
            final var size = before.size();
            before.removeIf(waiting -> used.contains(waiting.id()));
            this.stations.get(step.station()).received += size - before.size();
        }

        /// Removes from the elements a station keeps those it does not need any more after passing one on.
        private void release(final Step step) {
            final var used = step.usedTokens(this.recording.pipeline());
            final var held = this.stations.get(step.station()).held;
            switch (this.recording.pipeline().stations().get(step.station()).operation()) {
                case Operation.WINDOW_SLIDING -> held.removeIf(waiting -> waiting.id() == used.getFirst());
                case Operation.FOLD -> held.clear();
                default -> held.removeIf(waiting -> used.contains(waiting.id()));
            }
        }

        Snapshot toSnapshot(final boolean finished) {
            final var results = new LinkedHashMap<Integer, PartialResult>();
            this.partialResults.forEach((id, tokens) -> results.put(id,
                    new PartialResult(this.lanes.get(id), tokens, evaluate(tokens, Terminals::evaluatePart))));
            final var result = finished ? this.recording.result() : evaluate(this.collected, Terminals::evaluate);
            return new Snapshot(this.stations.stream().map(Counters::toState).toList(), this.collected, result,
                    results, this.splitParts);
        }

        private Optional<Object> evaluate(final List<Token> tokens,
                final BiFunction<Pipeline, List<?>, Optional<Object>> evaluation) {
            if (this.recording.pipeline().terminal().isEmpty()) {
                return Optional.empty();
            }
            try {
                return evaluation.apply(this.recording.pipeline(), tokens.stream().map(Token::value).toList());
            } catch (IllegalStateException _) {
                // the element that ends a failed run, such as a duplicate key
                return Optional.empty();
            }
        }
    }
}
