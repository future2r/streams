package name.ulbricht.streams.view;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import name.ulbricht.streams.settings.Appearance;
import name.ulbricht.streams.settings.Settings;
import name.ulbricht.streams.settings.WindowState;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MainViewModelTest {

    @Test
    void returnsTheSettingsItWasGiven() {
        final var window = new WindowState(1, 2, 900, 600, false);
        final var settings = new Settings(Optional.of(window), Appearance.DARK);
        final var viewModel = new MainViewModel();

        viewModel.applySettings(settings);

        assertEquals(settings, viewModel.getSettings(window));
    }
}
