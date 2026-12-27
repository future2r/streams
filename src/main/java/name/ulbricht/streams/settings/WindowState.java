package name.ulbricht.streams.settings;

/// Position and size of the main window.
///
/// @param x         the left edge on the screen
/// @param y         the upper edge on the screen
/// @param width     the width
/// @param height    the height
/// @param maximized whether the window is maximized; the other values then describe it before that
public record WindowState(double x, double y, double width, double height, boolean maximized) {
}
