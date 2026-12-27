package name.ulbricht.streams.diagram;

import java.util.List;

/// The picture of a pipeline at a step.
///
/// @param width  the width
/// @param height the height
/// @param items  everything in it; an area comes before what is in it
public record Diagram(double width, double height, List<Item> items) {

    /// Copies the items.
    public Diagram {
        items = List.copyOf(items);
    }
}
