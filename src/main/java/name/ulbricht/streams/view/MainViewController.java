package name.ulbricht.streams.view;

import java.util.Map;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Dialog;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.layout.BorderPane;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.settings.Appearance;
import name.ulbricht.streams.settings.Settings;
import name.ulbricht.streams.settings.WindowState;

/// Binds the main window to its [MainViewModel] and passes on what the user does.
public final class MainViewController {

    @FXML
    private MainViewModel viewModel;
    @FXML
    private BorderPane rootPane;
    @FXML
    private RadioMenuItem systemMenuItem;
    @FXML
    private RadioMenuItem lightMenuItem;
    @FXML
    private RadioMenuItem darkMenuItem;

    /// Creates the controller; the FXML loader calls this.
    public MainViewController() {
        // the FXML loader sets the fields
    }

    @FXML
    private void initialize() {
        initializeAppearance();
    }

    /// Returns the state of the window.
    ///
    /// @return the view model
    public MainViewModel getViewModel() {
        return this.viewModel;
    }

    /// Takes over the stored settings.
    ///
    /// @param settings the settings
    public void applySettings(final Settings settings) {
        this.viewModel.applySettings(settings);
    }

    /// Returns the settings to store.
    ///
    /// @param window position and size of the main window
    /// @return the settings
    public Settings getSettings(final WindowState window) {
        return this.viewModel.getSettings(window);
    }

    @FXML
    private void handleExit() {
        Platform.exit();
    }

    @FXML
    private void handleAbout() {
        final var dialog = new Dialog<Void>();
        dialog.initOwner(this.rootPane.getScene().getWindow());
        dialog.setTitle(Messages.format("about.title"));
        dialog.setDialogPane(new AboutPane(AboutInfo.ofRuntime()));
        dialog.getDialogPane().getScene().getPreferences().setColorScheme(colorScheme());
        dialog.showAndWait();
    }

    private void initializeAppearance() {
        final var items = Map.of(Appearance.SYSTEM, this.systemMenuItem, Appearance.LIGHT, this.lightMenuItem,
                Appearance.DARK, this.darkMenuItem);
        items.forEach((appearance, item) ->
                item.setOnAction(_ -> this.viewModel.appearanceProperty().set(appearance)));
        this.viewModel.appearanceProperty().subscribe(appearance -> {
            items.get(appearance).setSelected(true);
            showAppearance();
        });
        this.rootPane.sceneProperty().subscribe(scene -> {
            if (scene != null) {
                // the style sheet belongs to the scene, so that the dialogs take it over
                scene.getStylesheets().add(MainView.getStylesheet());
                showAppearance();
            }
        });
    }

    private void showAppearance() {
        final var scene = this.rootPane.getScene();
        if (scene != null) {
            scene.getPreferences().setColorScheme(colorScheme());
        }
    }

    /// Returns the color scheme to use, or `null` for that of the operating system.
    private ColorScheme colorScheme() {
        return switch (this.viewModel.appearanceProperty().get()) {
            case SYSTEM -> null;
            case LIGHT -> ColorScheme.LIGHT;
            case DARK -> ColorScheme.DARK;
        };
    }
}
