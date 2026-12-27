package name.ulbricht.streams.settings;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/// The values the application remembers between two starts.
///
/// @param window     position and size of the main window, or empty before the first start
/// @param appearance the color scheme
/// @param speed      the speed of the playback
/// @param recent     the files opened or saved last, the most recent first
public record Settings(Optional<WindowState> window, Appearance appearance, Speed speed, List<Path> recent) {

    /// How many recent files are remembered.
    public static final int MAX_RECENT_FILES = 8;

    /// The values of the first start.
    public static final Settings DEFAULTS = new Settings(Optional.empty(), Appearance.SYSTEM, Speed.NORMAL,
            List.of());

    /// Copies the list of recent files and limits it to [#MAX_RECENT_FILES].
    public Settings {
        recent = List.copyOf(recent.subList(0, Math.min(recent.size(), MAX_RECENT_FILES)));
    }
}
