package name.ulbricht.streams.diagram;

/// A rectangle.
///
/// @param x      the left edge
/// @param y      the upper edge
/// @param width  the width
/// @param height the height
public record Box(double x, double y, double width, double height) {

    /// Returns the right edge.
    ///
    /// @return the coordinate
    public double right() {
        return this.x + this.width;
    }

    /// Returns the lower edge.
    ///
    /// @return the coordinate
    public double bottom() {
        return this.y + this.height;
    }

    /// Returns the horizontal center.
    ///
    /// @return the coordinate
    public double centerX() {
        return this.x + this.width / 2;
    }

    /// Returns the vertical center.
    ///
    /// @return the coordinate
    public double centerY() {
        return this.y + this.height / 2;
    }

    /// Tells whether two rectangles share an area; touching edges do not count.
    ///
    /// @param other the other rectangle
    /// @return `true` if they overlap
    public boolean overlaps(final Box other) {
        return this.x < other.right() && other.x < right() && this.y < other.bottom() && other.y < bottom();
    }

    /// Tells whether a rectangle lies completely in this one.
    ///
    /// @param other the other rectangle
    /// @return `true` if it does
    public boolean contains(final Box other) {
        return this.x <= other.x && other.right() <= right() && this.y <= other.y && other.bottom() <= bottom();
    }
}
