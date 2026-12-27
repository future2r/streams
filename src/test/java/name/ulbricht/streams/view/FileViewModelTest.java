package name.ulbricht.streams.view;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.library.Example;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.settings.Settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileViewModelTest {

    private final TestDialogs dialogs = new TestDialogs();
    private final MainViewModel main = new MainViewModel(this.dialogs);
    private final FileViewModel files = this.main.files();

    @TempDir
    private Path folder;

    @Test
    void startsWithTheFirstExample() {
        assertTrue(this.files.titleProperty().get().startsWith(Messages.format("example.firstSteps") + " –"));
        assertFalse(this.files.dirtyProperty().get());
    }

    @Test
    void theDescriptionIsSavedWithThePipeline() {
        this.files.openExample(Example.PETS);
        final var texts = this.main.getPipeline().description();
        assertEquals(texts.text(Locale.getDefault()), this.main.descriptionProperty().get());

        this.main.add(Operation.COUNT);
        this.dialogs.choose(this.folder.resolve("a.streams"));
        assertTrue(this.files.save());
        this.files.newPipeline();
        assertEquals("", this.main.descriptionProperty().get());
        this.files.openRecent(this.folder.resolve("a.streams"));
        assertEquals(texts, this.main.getPipeline().description());

        this.main.setDescription("mine");
        assertTrue(this.files.dirtyProperty().get());
        this.main.undo();
        assertFalse(this.files.dirtyProperty().get());
    }

    @Test
    void savesAndOpens() {
        this.main.add(Operation.COUNT);
        final var saved = this.main.getPipeline();
        assertTrue(this.files.dirtyProperty().get());
        assertTrue(this.files.titleProperty().get().contains("*"));

        final var path = this.folder.resolve("a.streams");
        this.dialogs.choose(this.folder.resolve("a"));
        assertTrue(this.files.save());
        assertFalse(this.files.dirtyProperty().get());
        assertTrue(this.files.titleProperty().get().startsWith("a –"));
        assertEquals(List.of(path), this.files.getRecentFiles());

        this.files.newPipeline();
        assertEquals(new Pipeline(), this.main.getPipeline());
        assertFalse(this.main.undoableProperty().get());
        this.files.openRecent(path);
        assertEquals(saved, this.main.getPipeline());
        assertEquals(0, this.dialogs.questions());
    }

    @Test
    void theAddedExtensionReplacesNoOtherFile() throws IOException {
        final var other = Files.writeString(this.folder.resolve("a.streams"), "other");
        this.dialogs.choose(this.folder.resolve("a"));

        assertTrue(this.files.saveAs());
        assertEquals("other", Files.readString(other));
        assertTrue(Files.exists(this.folder.resolve("a")));
    }

    @Test
    void anExampleIsNotOverwritten() {
        this.files.openExample(Example.GROUPING);
        assertEquals(Example.GROUPING.load(), this.main.getPipeline());
        assertFalse(this.files.dirtyProperty().get());
        assertTrue(this.files.titleProperty().get().startsWith(Messages.format("example.grouping")));

        this.main.add(Operation.COUNT);
        this.files.openExample(Example.PETS);
        assertEquals(1, this.dialogs.questions());
        assertTrue(this.files.titleProperty().get().startsWith(Messages.format("example.grouping") + "*"));

        this.dialogs.answer(Dialogs.Answer.DISCARD);
        this.files.newPipeline();
        assertTrue(this.files.titleProperty().get().startsWith(Messages.format("file.untitled")));
    }

    @Test
    void undoingBackToTheSavedStateLeavesNothingToSave() {
        this.main.add(Operation.COUNT);
        this.main.undo();
        assertFalse(this.files.dirtyProperty().get());
        assertTrue(this.files.confirmClose());
    }

    @Test
    void asksBeforeChangesGetLost() {
        this.main.add(Operation.COUNT);
        final var changed = this.main.getPipeline();

        this.files.newPipeline();
        assertEquals(changed, this.main.getPipeline());

        // without a file, the changes are not saved
        this.dialogs.answer(Dialogs.Answer.SAVE);
        this.files.newPipeline();
        assertEquals(changed, this.main.getPipeline());

        this.dialogs.answer(Dialogs.Answer.DISCARD);
        this.files.newPipeline();
        assertEquals(new Pipeline(), this.main.getPipeline());
        assertEquals(3, this.dialogs.questions());
    }

    @Test
    void aFileThatCannotBeOpenedChangesNothing() throws Exception {
        final var before = this.main.getPipeline();
        final var damaged = Files.writeString(this.folder.resolve("damaged.streams"), "<streams");
        final var missing = this.folder.resolve("missing.streams");
        this.files.setRecentFiles(List.of(damaged, missing));

        this.files.openRecent(damaged);
        this.files.openRecent(missing);

        assertEquals(before, this.main.getPipeline());
        assertEquals(2, this.dialogs.errors().size());
        assertEquals(List.of(damaged), this.files.getRecentFiles());
    }

    @Test
    void aFailedSaveKeepsTheFile() throws Exception {
        this.main.add(Operation.COUNT);
        this.dialogs.choose(this.folder.resolve("missing").resolve("a.streams"));

        assertFalse(this.files.save());

        assertEquals(1, this.dialogs.errors().size());
        assertTrue(this.files.dirtyProperty().get());
        try (var content = Files.list(this.folder)) {
            assertEquals(0, content.count());
        }
    }

    @Test
    void theExtensionOfAPictureTellsItsFormat() throws Exception {
        final Picture picture = (format, output) -> output.write(format.name().getBytes(StandardCharsets.US_ASCII));
        for (final var name : List.of("a.svg", "b.PNG", "c", "d.x")) {
            this.dialogs.choose(this.folder.resolve(name));
            this.files.exportPicture(picture);
        }

        this.dialogs.select(Picture.Format.SVG);
        for (final var name : List.of("e", "f.png")) {
            this.dialogs.choose(this.folder.resolve(name));
            this.files.exportPicture(picture);
        }

        assertEquals("SVG", Files.readString(this.folder.resolve("e.svg")));
        assertEquals("PNG", Files.readString(this.folder.resolve("f.png")));
        assertEquals("SVG", Files.readString(this.folder.resolve("a.svg")));
        assertEquals("PNG", Files.readString(this.folder.resolve("b.PNG")));
        assertEquals("PNG", Files.readString(this.folder.resolve("c.png")));
        assertEquals("PNG", Files.readString(this.folder.resolve("d.x.png")));
        assertEquals(List.of(), this.files.getRecentFiles());
        assertEquals(List.of(), this.dialogs.errors());
    }

    @Test
    void aFailedExportKeepsTheFile() throws Exception {
        final var path = Files.writeString(this.folder.resolve("a.svg"), "before");
        this.dialogs.choose(path);
        this.files.exportPicture((_, output) -> {
            output.write(1);
            throw new IOException("full");
        });

        assertEquals("before", Files.readString(path));
        assertEquals(1, this.dialogs.errors().size());
        try (var content = Files.list(this.folder)) {
            assertEquals(1, content.count());
        }
    }

    @Test
    void remembersOnlyTheLastFiles() {
        for (var i = 0; i < Settings.MAX_RECENT_FILES + 2; i++) {
            this.dialogs.choose(this.folder.resolve(i + ".streams"));
            assertTrue(this.files.saveAs());
        }
        assertEquals(Settings.MAX_RECENT_FILES, this.files.getRecentFiles().size());
        assertEquals(this.folder.resolve(Settings.MAX_RECENT_FILES + 1 + ".streams"),
                this.files.getRecentFiles().getFirst());
    }
}
