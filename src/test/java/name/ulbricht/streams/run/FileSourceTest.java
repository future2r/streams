package name.ulbricht.streams.run;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.SampleFiles;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.Values;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileSourceTest {

    @TempDir
    private Path folder;

    @ParameterizedTest
    @ValueSource(strings = {"", "a", "a\n", "a\nb", "a\r\nb\r\n", "a\rb\n\rc", "\n", "\n\n", "\r\r\n\n", "ä😀\n"})
    void readsLinesLikeJava(final String text) throws Exception {
        final var file = Files.writeString(this.folder.resolve("a.txt"), text);

        assertEquals(Files.readAllLines(file), FileSource.lines(file.toString(), 10, 100));
    }

    @Test
    void readsNoMoreThanNeeded() throws Exception {
        final var file = Files.writeString(this.folder.resolve("a.txt"), "x".repeat(100_000) + "\ny");

        assertEquals(List.of("x".repeat(20)), FileSource.lines(file.toString(), 10, 20));
        assertEquals(List.of(120, 120), FileSource.bytes(file.toString(), 2));
    }

    @Test
    void aLongFileIsCutOff() throws Exception {
        final var file = Files.writeString(this.folder.resolve("a.txt"), IntStream.range(0, 500)
                .mapToObj(String::valueOf).collect(Collectors.joining("\n")));
        for (final var operation : List.of(Operation.TEXT_FILE, Operation.BINARY_FILE)) {
            final var recording = Recorder.record(new Pipeline(new Station(operation)
                    .with(Parameter.PATH, file.toString()), new Station(Operation.TO_LIST)));

            assertEquals(Values.MAX_COUNT, recording.source().size());
            assertTrue(recording.truncated());
        }
    }

    @Test
    void bytesAreNumbersWithoutSign() throws Exception {
        assertEquals(List.of(0x89, 0x50, 0x4e, 0x47), FileSource.bytes("", 1000).subList(0, 4));
        assertEquals(SampleFiles.TEXT.lines().toList(), FileSource.lines("", 1000, 1000));
    }

    @Test
    void aFileThatCannotBeReadEndsTheRun() throws Exception {
        final var binary = Files.write(this.folder.resolve("a.bin"), new byte[] {(byte) 0xff, 0});
        for (final var path : List.of(this.folder.resolve("missing"), this.folder, binary)) {
            for (final var parallel : List.of(false, true)) {
                final var recording = Recorder.record(new Pipeline(List.of(new Station(Operation.TEXT_FILE)
                        .with(Parameter.PATH, path.toString()), new Station(Operation.TO_LIST)), parallel));

                assertEquals(Recording.Ending.FAILED, recording.ending());
                assertEquals(List.of(), recording.steps());
                assertFalse(recording.failure().orElseThrow().isBlank());
            }
        }
    }

    /// The number of lines is not known before, so `count` has to look at them.
    @Test
    void theLinesAreCounted() {
        assertEquals(16, Recorder.record(new Pipeline(new Station(Operation.TEXT_FILE),
                new Station(Operation.COUNT))).steps().size() + 1);
        assertEquals(1, Recorder.record(new Pipeline(new Station(Operation.BINARY_FILE),
                new Station(Operation.COUNT))).steps().size());
    }
}
