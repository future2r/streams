package name.ulbricht.streams.view;

import java.util.List;
import java.util.Locale;

import javafx.application.ColorScheme;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.RadioMenuItem;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import name.ulbricht.streams.settings.Appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Operates the content of the main window.
class MainViewTest {

    private static final int WIDTH = 1440;
    private static final int HEIGHT = 860;

    private static Locale defaultLocale;

    @BeforeAll
    static void useEnglish() {
        defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
    }

    @AfterAll
    static void restoreLocale() {
        Locale.setDefault(defaultLocale);
    }

    @Test
    void theAppearanceAppliesToTheScene() throws Exception {
        final var window = Window.open();
        assertTrue(window.<RadioMenuItem>control("systemMenuItem").isSelected());

        Fx.run(() -> window.<RadioMenuItem>control("darkMenuItem").fire());
        assertEquals(Appearance.DARK, window.viewModel().appearanceProperty().get());
        assertEquals(ColorScheme.DARK, Fx.call(() -> window.scene().getPreferences().getColorScheme()));

        Fx.run(() -> window.viewModel().appearanceProperty().set(Appearance.LIGHT));
        assertTrue(window.<RadioMenuItem>control("lightMenuItem").isSelected());
        assertEquals(ColorScheme.LIGHT, Fx.call(() -> window.scene().getPreferences().getColorScheme()));
    }

    @Test
    void theAboutDialogBringsItsStylesheet() throws Exception {
        assertEquals(List.of(MainView.getStylesheet()),
                Fx.call(() -> List.copyOf(new AboutPane(AboutInfo.ofRuntime()).getStylesheets())));
    }

    /// The content of a main window.
    private record Window(FXMLLoader loader, Scene scene) {

        static Window open() throws Exception {
            return Fx.call(() -> {
                final var loader = MainView.load();
                return new Window(loader, new Scene(loader.<Parent>getRoot(), WIDTH, HEIGHT));
            });
        }

        MainViewModel viewModel() {
            return this.loader.<MainViewController>getController().getViewModel();
        }

        @SuppressWarnings("unchecked")
        <T> T control(final String id) {
            return (T) this.loader.getNamespace().get(id);
        }
    }
}
