package name.ulbricht.streams.settings;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.prefs.Preferences;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsStoreTest {

    @BeforeEach
    void clearPreferences() {
        InMemoryPreferencesFactory.reset();
    }

    @Test
    void firstStartUsesTheDefaults() {
        assertEquals(Settings.DEFAULTS, new SettingsStore().load());
    }

    @Test
    void loadsWhatWasSaved() {
        final var settings = new Settings(Optional.of(new WindowState(-100, 20, 900, 600, true)), Appearance.DARK,
                Speed.FAST, List.of(Path.of("b.streams"), Path.of("a.streams")));
        // the longer list before must not leave anything
        new SettingsStore().save(new Settings(Optional.empty(), Appearance.DARK, Speed.FAST,
                Collections.nCopies(Settings.MAX_RECENT_FILES + 1, Path.of("c.streams"))));
        new SettingsStore().save(settings);

        assertEquals(settings, new SettingsStore().load());
    }

    @Test
    void damagedValuesAreReplacedByDefaults() {
        final var node = Preferences.userRoot().node("name/ulbricht/streams");
        node.put("appearance", "PINK");
        node.put("speed", "");
        node.node("window").put("width", "900");

        assertEquals(Settings.DEFAULTS, new SettingsStore().load());
    }

    @Test
    void aWindowWithoutSizeIsIgnored() {
        final var window = Preferences.userRoot().node("name/ulbricht/streams/window");
        window.putDouble("x", 10);
        window.putDouble("y", 10);
        window.putDouble("width", 0);
        window.putDouble("height", 600);

        assertEquals(Optional.empty(), new SettingsStore().load().window());
    }
}
