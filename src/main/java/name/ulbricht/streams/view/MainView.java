package name.ulbricht.streams.view;

import java.io.IOException;

import javafx.fxml.FXMLLoader;

import name.ulbricht.streams.Messages;

/// Loads the content of the main window.
public final class MainView {

    private MainView() {
    }

    /// Loads the main view from its FXML file.
    ///
    /// @return the loader, which holds the root node and the [MainViewController]
    /// @throws IOException if the FXML file cannot be loaded
    public static FXMLLoader load() throws IOException {
        final var loader = new FXMLLoader(MainView.class.getResource("MainView.fxml"), Messages.getBundle());
        loader.load();
        return loader;
    }

    /// Returns the style sheet of the application.
    static String getStylesheet() {
        return MainView.class.getResource("MainView.css").toExternalForm();
    }
}
