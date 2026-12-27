package name.ulbricht.streams.view;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.io.FormatException;
import name.ulbricht.streams.io.PipelineReader;
import name.ulbricht.streams.io.PipelineWriter;
import name.ulbricht.streams.library.Example;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.settings.Settings;

/// The file of the pipeline and the commands that open and save it.
public final class FileViewModel {

    /// The extension of the files, with its dot.
    static final String EXTENSION = ".streams";

    /// What to write in a file.
    @FunctionalInterface
    private interface Content {

        void write(OutputStream output) throws IOException;
    }

    private final MainViewModel main;
    private final Dialogs dialogs;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(this, "title", "");
    private final ReadOnlyStringWrapper explanation = new ReadOnlyStringWrapper(this, "explanation", "");
    private final ReadOnlyBooleanWrapper dirty = new ReadOnlyBooleanWrapper(this, "dirty");
    private final ObservableList<Path> recentFiles = FXCollections.observableArrayList();
    private Optional<Path> file = Optional.empty();

    /// What is shown while there is no file; empty for a pipeline of the user.
    private Optional<Example> example = Optional.of(Example.FIRST_STEPS);
    private Pipeline savedPipeline;

    /// Creates the state of the first example.
    ///
    /// @param main    holds the pipeline
    /// @param dialogs asks the user
    FileViewModel(final MainViewModel main, final Dialogs dialogs) {
        this.main = main;
        this.dialogs = dialogs;
        this.savedPipeline = main.getPipeline();
        main.runProperty().subscribe(this::update);
        update();
    }

    /// The title of the window: the name of the file, with a star if there are unsaved changes.
    ///
    /// @return the property
    public ReadOnlyStringProperty titleProperty() {
        return this.title.getReadOnlyProperty();
    }

    /// What to look for in the example; empty as soon as it is changed, because that may no longer be true.
    ///
    /// @return the property
    public ReadOnlyStringProperty explanationProperty() {
        return this.explanation.getReadOnlyProperty();
    }

    /// Whether there are unsaved changes.
    ///
    /// @return the property
    public ReadOnlyBooleanProperty dirtyProperty() {
        return this.dirty.getReadOnlyProperty();
    }

    /// The files opened or saved last, the most recent first.
    ///
    /// @return the observable list; the view only reads it
    public ObservableList<Path> getRecentFiles() {
        return this.recentFiles;
    }

    /// Replaces the recent files by the stored ones.
    ///
    /// @param files the files, the most recent first
    void setRecentFiles(final List<Path> files) {
        this.recentFiles.setAll(files);
    }

    /// Starts an empty pipeline, after asking whether to save the changes.
    public void newPipeline() {
        if (confirmClose()) {
            this.example = Optional.empty();
            show(new Pipeline(), Optional.empty());
        }
    }

    /// Lets the user choose a pipeline and opens it, after asking whether to save the changes.
    public void open() {
        if (confirmClose()) {
            this.dialogs.chooseFileToOpen().ifPresent(this::load);
        }
    }

    /// Shows an example, after asking whether to save the changes. It is saved in a file of its own.
    ///
    /// @param chosen the example
    public void openExample(final Example chosen) {
        if (confirmClose()) {
            this.example = Optional.of(chosen);
            show(chosen.load(), Optional.empty());
        }
    }

    /// Opens a recent file, after asking whether to save the changes.
    ///
    /// @param path the file
    public void openRecent(final Path path) {
        if (confirmClose()) {
            load(path);
        }
    }

    /// Saves the pipeline in its file; without one, the user chooses it.
    ///
    /// @return `true` if saved
    public boolean save() {
        return this.file.isPresent() ? write(this.file.get()) : saveAs();
    }

    /// Lets the user choose a file and saves the pipeline in it.
    ///
    /// @return `true` if saved
    public boolean saveAs() {
        return this.dialogs.chooseFileToSave(name() + EXTENSION)
                .map(path -> path.getFileName().toString().endsWith(EXTENSION) ? path : extend(path, EXTENSION))
                .filter(this::write).isPresent();
    }

    /// Lets the user choose a file and saves the picture in it. The extension of the file determines the
    /// format; without one, it is the selected format.
    ///
    /// @param picture the picture
    public void exportPicture(final Picture picture) {
        this.dialogs.chooseFileToExport(name()).ifPresent(chosen -> {
            final var known = formatOf(chosen.path());
            final var format = known.orElse(chosen.format());
            final var path = known.isPresent() ? chosen.path() : extend(chosen.path(), format.extension());
            try {
                writeSafely(path, output -> picture.write(format, output));
            } catch (final IOException e) {
                showWriteError(path, e);
            }
        });
    }

    private static Optional<Picture.Format> formatOf(final Path path) {
        final var name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return Arrays.stream(Picture.Format.values()).filter(format -> name.endsWith(format.extension())).findFirst();
    }

    private static Path extend(final Path path, final String extension) {
        final var extended = path.resolveSibling(path.getFileName() + extension);
        // the dialog has not asked whether to replace a file with the longer name
        return Files.exists(extended) ? path : extended;
    }

    /// Asks whether to save unsaved changes before the pipeline is closed.
    ///
    /// @return `true` if it may be closed: it has no changes, they were saved, or the user discards them
    public boolean confirmClose() {
        if (!this.dirty.get()) {
            return true;
        }
        return switch (this.dialogs.askToSave(name())) {
            case SAVE -> save();
            case DISCARD -> true;
            case CANCEL -> false;
        };
    }

    private void load(final Path path) {
        try (var input = Files.newInputStream(path)) {
            show(PipelineReader.read(input), Optional.of(path));
            remember(path);
        } catch (final FormatException e) {
            this.dialogs.showError(Messages.format("file.formatError", path.getFileName(), String.valueOf(e.line()),
                    Messages.format("format." + e.problem().name(), e.arguments().toArray())));
        } catch (final IOException e) {
            this.recentFiles.remove(path);
            this.dialogs.showError(Messages.format("file.readError", path.getFileName(), e.toString()));
        }
    }

    private boolean write(final Path path) {
        final var pipeline = this.main.getPipeline();
        try {
            writeSafely(path, output -> PipelineWriter.write(pipeline, output));
        } catch (final IOException e) {
            showWriteError(path, e);
            return false;
        }
        this.file = Optional.of(path);
        this.savedPipeline = pipeline;
        remember(path);
        update();
        return true;
    }

    private void showWriteError(final Path path, final IOException exception) {
        this.dialogs.showError(Messages.format("file.writeError", path.getFileName(), exception.toString()));
    }

    /// Writes a new file next to the target first and then puts it in the target's place, so that a failed save leaves
    /// the file as it was.
    private static void writeSafely(final Path path, final Content content) throws IOException {
        final var temporary = Files.createTempFile(path.toAbsolutePath().getParent(), "." + path.getFileName(), ".tmp");
        try {
            try (var output = Files.newOutputStream(temporary)) {
                content.write(output);
            }
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException _) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void show(final Pipeline pipeline, final Optional<Path> newFile) {
        this.file = newFile;
        this.savedPipeline = pipeline;
        this.main.setPipeline(pipeline);
        update();
    }

    private void remember(final Path path) {
        final var files = new ArrayList<>(this.recentFiles);
        files.remove(path);
        files.addFirst(path);
        this.recentFiles.setAll(files.subList(0, Math.min(files.size(), Settings.MAX_RECENT_FILES)));
    }

    private String name() {
        final var name = this.file.map(path -> path.getFileName().toString())
                .orElseGet(() -> this.example.map(shown -> Messages.format("example." + shown.id()))
                        .orElseGet(() -> Messages.format("file.untitled")));
        return name.endsWith(EXTENSION) ? name.substring(0, name.length() - EXTENSION.length()) : name;
    }

    private void update() {
        this.dirty.set(!this.main.getPipeline().equals(this.savedPipeline));
        this.title.set(Messages.format("application.windowTitle", name() + (this.dirty.get() ? "*" : ""),
                Messages.format("application.title")));
        this.explanation.set(this.example.filter(_ -> this.file.isEmpty() && !this.dirty.get())
                .map(shown -> Messages.format("exampleText." + shown.id())).orElse(""));
    }
}
