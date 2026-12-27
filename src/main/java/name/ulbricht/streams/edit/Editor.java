package name.ulbricht.streams.edit;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Problem;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.ValueType;

/// Changes pipelines. If a change gives the following stations elements of another type, those that cannot process them
/// get a function that can.
public final class Editor {

    /// A changed pipeline.
    ///
    /// @param pipeline the pipeline
    /// @param index    the index of the station that was changed
    public record Change(Pipeline pipeline, int index) {
    }

    private Editor() {
    }

    /// Adds an operation. A source or a terminal operation takes the place of the one there is.
    ///
    /// @param pipeline  the pipeline
    /// @param selected  the index of the station after which an intermediate operation is added; empty to add it at the
    ///                  end
    /// @param operation the operation
    /// @return the changed pipeline, or empty if the operation cannot be there
    public static Optional<Change> add(final Pipeline pipeline, final Optional<Integer> selected,
            final Operation operation) {
        final var stations = new ArrayList<>(pipeline.stations());
        final int index;
        if (operation.isSource()) {
            index = 0;
            if (pipeline.source().isPresent()) {
                stations.removeFirst();
            }
        } else if (operation.isTerminal()) {
            index = stations.size() - (pipeline.terminal().isPresent() ? 1 : 0);
            if (pipeline.terminal().isPresent()) {
                stations.removeLast();
            }
        } else {
            index = indexAfter(pipeline, selected);
        }
        if (stations.size() >= Pipeline.MAX_STATIONS) {
            return Optional.empty();
        }
        if (operation.isSource()) {
            stations.addFirst(new Station(operation));
            return Optional.of(new Change(adapt(new Pipeline(stations, pipeline.parallel())), index));
        }
        return typeBefore(pipeline, index).filter(type -> Analysis.accepts(operation, type)).map(type -> {
            stations.add(index, Station.fitting(operation, type));
            return new Change(adapt(new Pipeline(stations, pipeline.parallel())), index);
        });
    }

    /// Removes a station.
    ///
    /// @param pipeline the pipeline
    /// @param index    the index of the station
    /// @return the changed pipeline
    public static Pipeline remove(final Pipeline pipeline, final int index) {
        final var stations = new ArrayList<>(pipeline.stations());
        stations.remove(index);
        return adapt(new Pipeline(stations, pipeline.parallel()));
    }

    /// Moves a station; those in between move up. Only intermediate operations can be moved.
    ///
    /// @param pipeline the pipeline
    /// @param index    the index of the station
    /// @param distance the number of places: positive to move it towards the end, negative towards the beginning
    /// @return the changed pipeline, or empty if the station cannot be moved
    public static Optional<Change> move(final Pipeline pipeline, final int index, final int distance) {
        final var target = index + distance;
        if (!isIntermediate(pipeline, index) || !isIntermediate(pipeline, target)) {
            return Optional.empty();
        }
        final var stations = new ArrayList<>(pipeline.stations());
        stations.add(target, stations.remove(index));
        return Optional.of(new Change(adapt(new Pipeline(stations, pipeline.parallel())), target));
    }

    /// Replaces a station by one with other parameters.
    ///
    /// @param pipeline the pipeline
    /// @param index    the index of the station
    /// @param station  the new station
    /// @return the changed pipeline
    public static Pipeline replace(final Pipeline pipeline, final int index, final Station station) {
        final var stations = new ArrayList<>(pipeline.stations());
        stations.set(index, station);
        return adapt(new Pipeline(stations, pipeline.parallel()));
    }

    private static int indexAfter(final Pipeline pipeline, final Optional<Integer> selected) {
        final var end = pipeline.stations().size() - (pipeline.terminal().isPresent() ? 1 : 0);
        return selected.map(index -> Math.min(index + 1, end)).orElse(end);
    }

    private static Optional<ValueType> typeBefore(final Pipeline pipeline, final int index) {
        return index == 0 ? Optional.empty() : Analysis.of(pipeline).stations().get(index - 1).output();
    }

    private static boolean isIntermediate(final Pipeline pipeline, final int index) {
        return index >= 0 && index < pipeline.stations().size()
                && !pipeline.stations().get(index).operation().isSource()
                && !pipeline.stations().get(index).operation().isTerminal();
    }

    /// Adapts one station after the other, because each one changes the type for those behind it.
    private static Pipeline adapt(final Pipeline pipeline) {
        var adapted = pipeline;
        for (var i = 0; i < pipeline.stations().size(); i++) {
            final var finding = Analysis.of(adapted).stations().get(i);
            if (finding.problem().map(Problem::kind).filter(Problem.Kind.WRONG_TYPE::equals).isPresent()
                    && finding.input().isPresent()) {
                final var stations = new ArrayList<Station>(adapted.stations());
                stations.set(i, stations.get(i).adaptedTo(finding.input().get()));
                adapted = new Pipeline(List.copyOf(stations), pipeline.parallel());
            }
        }
        return adapted;
    }
}
