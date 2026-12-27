package name.ulbricht.streams.run;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import name.ulbricht.streams.model.Operation;

/// The way of an element through the whole run: everything it was made from, and everything that was made of it.
///
/// @param token  the element
/// @param tokens the ids of all elements that belong to it, including itself
/// @param stops  what the stations did with them, in the order of the pipeline; empty if the source never supplied it
public record Track(Token token, Set<Integer> tokens, List<Stop> stops) {

    /// What a station did.
    ///
    /// @param station the index of the station
    /// @param passed  the elements it passed on
    /// @param dropped the elements it let disappear
    /// @param kept    the elements it did not give away again; for a terminal operation, those it took
    /// @param since   the number of steps after which the first one was passed on; larger than every number of steps if
    ///                there is none
    public record Stop(int station, List<Token> passed, List<Token> dropped, List<Token> kept, int since) {

        /// Copies the lists.
        public Stop {
            passed = List.copyOf(passed);
            dropped = List.copyOf(dropped);
            kept = List.copyOf(kept);
        }
    }

    /// Copies the collections.
    public Track {
        tokens = Set.copyOf(tokens);
        stops = List.copyOf(stops);
    }

    /// Follows an element.
    ///
    /// @param recording the run
    /// @param id        the id of the element
    /// @return its way, or empty if there is no such element
    public static Optional<Track> of(final Recording recording, final int id) {
        final var known = new HashMap<Integer, Token>();
        recording.source().forEach(token -> known.put(token.id(), token));
        recording.steps().stream().flatMap(step -> step.token().stream())
                .forEach(token -> known.putIfAbsent(token.id(), token));
        if (!known.containsKey(id)) {
            return Optional.empty();
        }
        final var parents = parents(recording);
        final var children = new HashMap<Integer, List<Integer>>();
        parents.forEach((child, all) ->
                all.forEach(parent -> children.computeIfAbsent(parent, _ -> new ArrayList<>()).add(child)));
        final var family = reachable(id, parents);
        family.addAll(reachable(id, children));
        return Optional.of(new Track(known.get(id), family, stops(recording, family, parents)));
    }

    /// Tells whether one of the elements has left a station.
    ///
    /// @param station the index of the station
    /// @param count   the number of steps that have been done
    /// @return `true` if it was passed on in one of these steps
    public boolean hasPassed(final int station, final int count) {
        return this.stops.stream().anyMatch(stop -> stop.station() == station && stop.since() <= count);
    }

    /// Returns for every element that a station made the ids of those it used. The states in between of `fold` never
    /// leave it, so its result belongs to everything it has kept.
    private static Map<Integer, List<Integer>> parents(final Recording recording) {
        final var parents = new HashMap<Integer, List<Integer>>();
        for (final var step : recording.steps()) {
            if (step.kind() != Step.Kind.EMIT) {
                continue;
            }
            final var operation = recording.pipeline().stations().get(step.station()).operation();
            if (operation.isTransforming()) {
                parents.put(step.token().orElseThrow().id(), operation == Operation.FOLD
                        ? heldBy(step.station(), recording) : step.usedTokens(recording.pipeline()));
            }
        }
        return parents;
    }

    /// Returns the ids of the elements that a station has kept.
    private static List<Integer> heldBy(final int station, final Recording recording) {
        return recording.steps().stream()
                .filter(step -> step.kind() == Step.Kind.HOLD && step.station() == station)
                .map(step -> step.token().orElseThrow().id()).toList();
    }

    private static Set<Integer> reachable(final int start, final Map<Integer, List<Integer>> next) {
        final var found = new HashSet<>(Set.of(start));
        final var open = new ArrayDeque<>(found);
        while (!open.isEmpty()) {
            next.getOrDefault(open.remove(), List.of()).stream().filter(found::add).forEach(open::add);
        }
        return found;
    }

    private static List<Stop> stops(final Recording recording, final Set<Integer> family,
            final Map<Integer, List<Integer>> parents) {
        final var stops = new TreeMap<Integer, Collected>();
        for (var i = 0; i < recording.steps().size(); i++) {
            final var step = recording.steps().get(i);
            final var token = step.token().filter(element -> family.contains(element.id()));
            if (token.isEmpty()) {
                continue;
            }
            final var stop = stops.computeIfAbsent(step.station(), _ -> new Collected());
            switch (step.kind()) {
                case EMIT -> {
                    stop.since = Math.min(stop.since, i + 1);
                    stop.passed.add(token.get());
                    final var used = step.usedTokens(recording.pipeline());
                    final var made = used.contains(token.get().id()) ? used
                            : parents.getOrDefault(token.get().id(), List.of());
                    stop.kept.removeIf(element -> made.contains(element.id()));
                }
                case DROP -> stop.dropped.add(token.get());
                default -> stop.kept.add(token.get());
            }
        }
        return stops.entrySet().stream().map(entry -> entry.getValue().toStop(entry.getKey())).toList();
    }

    /// What is known about a station so far.
    private static final class Collected {

        private final List<Token> passed = new ArrayList<>();
        private final List<Token> dropped = new ArrayList<>();
        private final List<Token> kept = new ArrayList<>();
        private int since = Integer.MAX_VALUE;

        Stop toStop(final int station) {
            return new Stop(station, this.passed, this.dropped, this.kept, this.since);
        }
    }
}
