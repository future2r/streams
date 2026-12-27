package name.ulbricht.streams.view;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/// Answers the questions of the view models in tests.
final class TestDialogs implements Dialogs {

    private Optional<Path> file = Optional.empty();
    private Picture.Format format = Picture.Format.PNG;
    private Answer answer = Answer.CANCEL;
    private int questions;
    private final List<String> errors = new ArrayList<>();

    /// Sets the file that is chosen from now on.
    void choose(final Path newFile) {
        this.file = Optional.of(newFile);
    }

    /// Sets the format that is selected for pictures from now on; at first, it is [Picture.Format#PNG].
    void select(final Picture.Format newFormat) {
        this.format = newFormat;
    }

    /// Sets the answer from now on; at first, it is [Answer#CANCEL].
    void answer(final Answer newAnswer) {
        this.answer = newAnswer;
    }

    /// Returns how often the user was asked whether to save.
    int questions() {
        return this.questions;
    }

    /// Returns the errors that were shown.
    List<String> errors() {
        return this.errors;
    }

    @Override
    public Optional<Path> chooseFileToOpen() {
        return this.file;
    }

    @Override
    public Optional<Path> chooseFileToSave(final String suggestedName) {
        return this.file;
    }

    @Override
    public Optional<PictureFile> chooseFileToExport(final String suggestedName) {
        return this.file.map(path -> new PictureFile(path, this.format));
    }

    @Override
    public Optional<Path> chooseSourceFile() {
        return this.file;
    }

    @Override
    public Answer askToSave(final String name) {
        this.questions++;
        return this.answer;
    }

    @Override
    public void showError(final String message) {
        this.errors.add(message);
    }
}
