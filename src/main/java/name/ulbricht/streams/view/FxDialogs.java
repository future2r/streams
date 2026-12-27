package name.ulbricht.streams.view;

import java.io.File;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.function.Supplier;

import javafx.application.ColorScheme;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import name.ulbricht.streams.Messages;

/// The [Dialogs] as JavaFX windows in front of the main window.
final class FxDialogs implements Dialogs {

    private final Supplier<Window> owner;
    private final Supplier<ColorScheme> colorScheme;
    private Optional<File> pipelineFolder = Optional.empty();
    private Optional<File> sourceFolder = Optional.empty();
    private Optional<File> pictureFolder = Optional.empty();

    /// Creates the dialogs.
    ///
    /// @param owner       the main window, once it exists
    /// @param colorScheme the color scheme to use, `null` for that of the operating system
    FxDialogs(final Supplier<Window> owner, final Supplier<ColorScheme> colorScheme) {
        this.owner = owner;
        this.colorScheme = colorScheme;
    }

    @Override
    public Optional<Path> chooseFileToOpen() {
        return rememberPipeline(pipelineChooser("dialog.open.title").showOpenDialog(this.owner.get()));
    }

    @Override
    public Optional<Path> chooseFileToSave(final String suggestedName) {
        final var chooser = pipelineChooser("dialog.save.title");
        chooser.setInitialFileName(suggestedName);
        return rememberPipeline(chooser.showSaveDialog(this.owner.get()));
    }

    @Override
    public Optional<PictureFile> chooseFileToExport(final String suggestedName) {
        final var chooser = chooser("dialog.export.title", this.pictureFolder);
        final var filters = new LinkedHashMap<FileChooser.ExtensionFilter, Picture.Format>();
        for (final var format : Picture.Format.values()) {
            filters.put(new FileChooser.ExtensionFilter(format.name(), "*" + format.extension()), format);
        }
        chooser.getExtensionFilters().setAll(filters.keySet());
        chooser.setInitialFileName(suggestedName);
        final var chosen = Optional.ofNullable(chooser.showSaveDialog(this.owner.get()));
        chosen.map(File::getParentFile).ifPresent(folder -> this.pictureFolder = Optional.of(folder));
        return chosen.map(file -> new PictureFile(file.toPath(),
                filters.getOrDefault(chooser.getSelectedExtensionFilter(), Picture.Format.PNG)));
    }

    @Override
    public Optional<Path> chooseSourceFile() {
        final var chosen = Optional.ofNullable(chooser("dialog.source.title", this.sourceFolder)
                .showOpenDialog(this.owner.get()));
        chosen.map(File::getParentFile).ifPresent(folder -> this.sourceFolder = Optional.of(folder));
        return chosen.map(File::toPath);
    }

    @Override
    public Answer askToSave(final String name) {
        final var save = new ButtonType(Messages.format("dialog.unsaved.save"), ButtonBar.ButtonData.YES);
        final var discard = new ButtonType(Messages.format("dialog.unsaved.discard"), ButtonBar.ButtonData.NO);
        final var alert = alert(Alert.AlertType.CONFIRMATION, Messages.format("dialog.unsaved.text", name), save,
                discard, ButtonType.CANCEL);
        alert.setHeaderText(Messages.format("dialog.unsaved.header"));
        final var answer = alert.showAndWait();
        if (answer.isEmpty() || answer.get() == ButtonType.CANCEL) {
            return Answer.CANCEL;
        }
        return answer.get() == save ? Answer.SAVE : Answer.DISCARD;
    }

    @Override
    public void showError(final String message) {
        final var alert = alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private Alert alert(final Alert.AlertType type, final String text, final ButtonType... buttons) {
        final var alert = new Alert(type, text, buttons);
        alert.initOwner(this.owner.get());
        alert.setTitle(Messages.format("application.title"));
        // on a scaled screen, the last line of the text would be cut off
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        alert.getDialogPane().getScene().getPreferences().setColorScheme(this.colorScheme.get());
        return alert;
    }

    private FileChooser pipelineChooser(final String title) {
        final var chooser = chooser(title, this.pipelineFolder);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Messages.format("dialog.filter"),
                "*" + FileViewModel.EXTENSION));
        return chooser;
    }

    private static FileChooser chooser(final String title, final Optional<File> folder) {
        final var chooser = new FileChooser();
        chooser.setTitle(Messages.format(title));
        folder.filter(File::isDirectory).ifPresent(chooser::setInitialDirectory);
        return chooser;
    }

    private Optional<Path> rememberPipeline(final File file) {
        final var chosen = Optional.ofNullable(file);
        chosen.map(File::getParentFile).ifPresent(folder -> this.pipelineFolder = Optional.of(folder));
        return chosen.map(File::toPath);
    }
}
