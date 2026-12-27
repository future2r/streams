package name.ulbricht.streams.view;

import java.io.IOException;
import java.io.UncheckedIOException;

import javafx.fxml.FXMLLoader;

import name.ulbricht.streams.Messages;

/// Loads the content of the controls that are defined by an FXML file.
final class Fxml {

    private Fxml() {
    }

    /// Fills a control with the content of the FXML file that has the name of its class. The control is both the
    /// root (`fx:root`) and the controller of the file.
    ///
    /// @param control the control to fill
    static void loadInto(final Object control) {
        final var type = control.getClass();
        final var loader = new FXMLLoader(type.getResource(type.getSimpleName() + ".fxml"), Messages.getBundle());
        loader.setRoot(control);
        loader.setController(control);
        try {
            loader.load();
        } catch (final IOException e) {
            // the file is part of the application
            throw new UncheckedIOException(e);
        }
    }
}
