package name.ulbricht.streams.diagram;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/// The picture of a pipeline at a step.
///
/// @param width  the width
/// @param height the height
/// @param items  everything in it; an area comes before what is in it
public record Diagram(double width, double height, List<Item> items) {

    private static final double MARK_DISTANCE = 10;

    /// Copies the items.
    public Diagram {
        items = List.copyOf(items);
    }

    /// Returns where a station gets when the user drops it.
    ///
    /// @param index   the index of a movable station
    /// @param centerX the place of its center
    /// @return its new index, which is that of a movable station
    public int targetOf(final int index, final double centerX) {
        final var movable = this.movableStations().toList();
        return movable.getFirst().index() + (int) movable.stream().filter(station -> station.index() != index
                && station.box().centerX() < centerX).count();
    }

    /// Returns where a station comes in between if it moves.
    ///
    /// @param index  the index of a movable station
    /// @param target its new index
    /// @return a line across the chain, or empty if the station stays where it is
    public Optional<Item.Connection> markOf(final int index, final int target) {
        return this.movableStations().filter(station -> station.index() == target && target != index).findFirst()
                .map(station -> {
                    final var box = station.box();
                    final var x = target > index ? box.right() + MARK_DISTANCE : box.x() - MARK_DISTANCE;
                    return new Item.Connection(x, box.y() - MARK_DISTANCE, x, box.bottom() + MARK_DISTANCE, false,
                            false);
                });
    }

    private Stream<Item.Station> movableStations() {
        return this.items.stream().filter(Item.Station.class::isInstance).map(Item.Station.class::cast)
                .filter(Item.Station::movable);
    }
}
