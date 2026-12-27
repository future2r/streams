package name.ulbricht.streams.model;

import java.util.List;
import java.util.Optional;

/// A chain of stations. The source, if there is one, is the first station, and the terminal operation the last.
///
/// @param stations the stations in their order
/// @param parallel whether several threads process the elements
public record Pipeline(List<Station> stations, boolean parallel) {

    /// The number of stations the application allows.
    public static final int MAX_STATIONS = 50;

    /// Copies the stations.
    ///
    /// @throws IllegalArgumentException if a source is not the first or a terminal operation not the last station
    public Pipeline {
        stations = List.copyOf(stations);
        for (var i = 0; i < stations.size(); i++) {
            final var operation = stations.get(i).operation();
            if (operation.isSource() && i > 0 || operation.isTerminal() && i < stations.size() - 1) {
                throw new IllegalArgumentException(operation + " cannot be station " + i);
            }
        }
    }

    /// Creates a sequential pipeline.
    ///
    /// @param stations the stations in their order
    public Pipeline(final Station... stations) {
        this(List.of(stations), false);
    }

    /// Returns the source.
    ///
    /// @return the first station if it is a source
    public Optional<Station> source() {
        return this.stations.stream().findFirst().filter(station -> station.operation().isSource());
    }

    /// Returns the terminal operation.
    ///
    /// @return the last station if it is a terminal operation
    public Optional<Station> terminal() {
        return this.stations.isEmpty() ? Optional.empty()
                : Optional.of(this.stations.getLast()).filter(station -> station.operation().isTerminal());
    }
}
