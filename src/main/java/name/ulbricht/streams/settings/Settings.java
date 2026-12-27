package name.ulbricht.streams.settings;

import java.util.Optional;

/// The values the application remembers between two starts.
///
/// @param window     position and size of the main window, or empty before the first start
/// @param appearance the color scheme
/// @param speed      the speed of the playback
public record Settings(Optional<WindowState> window, Appearance appearance, Speed speed) {

    /// The values of the first start.
    public static final Settings DEFAULTS = new Settings(Optional.empty(), Appearance.SYSTEM, Speed.NORMAL);
}
