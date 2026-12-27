package name.ulbricht.streams.view;

import java.util.Optional;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

import name.ulbricht.streams.settings.Appearance;
import name.ulbricht.streams.settings.Settings;
import name.ulbricht.streams.settings.WindowState;

/// The state of the main window and its commands. It needs no running JavaFX.
public final class MainViewModel {

    private final ObjectProperty<Appearance> appearance =
            new SimpleObjectProperty<>(this, "appearance", Settings.DEFAULTS.appearance());

    /// Creates the state of a new window.
    public MainViewModel() {
        // the properties start with their defaults
    }

    /// The color scheme.
    ///
    /// @return the property, never `null`
    public ObjectProperty<Appearance> appearanceProperty() {
        return this.appearance;
    }

    /// Takes over the stored settings.
    ///
    /// @param settings the settings
    public void applySettings(final Settings settings) {
        this.appearance.set(settings.appearance());
    }

    /// Returns the settings to store.
    ///
    /// @param window position and size of the main window
    /// @return the settings
    public Settings getSettings(final WindowState window) {
        return new Settings(Optional.of(window), this.appearance.get());
    }
}
