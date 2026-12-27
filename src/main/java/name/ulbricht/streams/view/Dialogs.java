package name.ulbricht.streams.view;

import java.nio.file.Path;
import java.util.Optional;

/// The dialogs the view models need. The view shows them as JavaFX windows; tests answer them in code.
public interface Dialogs {

    /// The answer to the question whether to save changes.
    enum Answer {

        /// Save the changes first.
        SAVE,

        /// Go on without saving.
        DISCARD,

        /// Do not go on.
        CANCEL
    }

    /// Lets the user choose a pipeline to open.
    ///
    /// @return the file, or empty if the user cancelled
    Optional<Path> chooseFileToOpen();

    /// Lets the user choose where to save a pipeline.
    ///
    /// @param suggestedName the file name to suggest
    /// @return the file, or empty if the user cancelled
    Optional<Path> chooseFileToSave(String suggestedName);

    /// Lets the user choose the file whose content a source supplies.
    ///
    /// @return the file, or empty if the user cancelled
    Optional<Path> chooseSourceFile();

    /// Asks whether to save the changes of a pipeline before it is closed.
    ///
    /// @param name the name of the pipeline
    /// @return the answer
    Answer askToSave(String name);

    /// Shows an error.
    ///
    /// @param message the text for the user
    void showError(String message);
}
