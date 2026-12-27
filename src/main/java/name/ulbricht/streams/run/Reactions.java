package name.ulbricht.streams.run;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Pipeline;

/// Finds out what the next station does with every element that leaves a station. The stream reports only the elements
/// that are passed on. But a thread processes an element completely before it takes the next one, so its following
/// event tells whether the station has passed the element on.
final class Reactions {

    private final Pipeline pipeline;
    private final Analysis analysis;
    private final List<Step> events;

    /// Creates the reactions to the events of a run.
    ///
    /// @param pipeline the pipeline
    /// @param analysis what is known about it
    /// @param events   what the stream has reported
    Reactions(final Pipeline pipeline, final Analysis analysis, final List<Step> events) {
        this.pipeline = pipeline;
        this.analysis = analysis;
        this.events = events;
    }

    /// Returns the events, each followed by what the next station does with its element.
    ///
    /// @param complete whether the run came to its end; otherwise it is open what happens to the last element
    /// @return a new list
    List<Step> stepsWithReactions(final boolean complete) {
        final var steps = new ArrayList<Step>();
        final var following = followingEvents();
        final var emitted = emittedLater();
        for (var i = 0; i < this.events.size(); i++) {
            final var event = this.events.get(i);
            final var next = event.station() + 1;
            steps.add(event);
            if (event.kind() == Step.Kind.EMIT && next < this.pipeline.stations().size()) {
                reaction(event, Optional.ofNullable(following.get(i)), emitted.get(next), complete)
                        .ifPresent(kind -> steps.add(new Step(kind, next, event.token(), event.lane(),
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
            // the threads have reported themselves what they add to their partial results
            return this.pipeline.parallel() && Recorder.isCombined(station) ? Optional.empty()
                    : Optional.of(Step.Kind.CONSUME);
        }
        if (isWaiting(index)) {
            return Optional.of(Step.Kind.HOLD);
        }
        final var id = event.token().orElseThrow().id();
        final var isOpen = following.isEmpty() && !complete;
        if (isOpen || following.filter(next -> isPassedOn(id, index, next)).isPresent()) {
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
}
