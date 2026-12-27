package name.ulbricht.streams.library;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.ResourceBundle;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import name.ulbricht.streams.diagram.DiagramLayout;
import name.ulbricht.streams.io.PipelineWriter;
import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Person;
import name.ulbricht.streams.run.Recorder;
import name.ulbricht.streams.run.Recording;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExampleTest {

    /// The space for the picture in a window of the normal size, at the smallest scale that is chosen automatically.
    private static final double MAX_WIDTH = 960 / 0.7;
    private static final double MAX_HEIGHT = 510 / 0.7;

    /// Slightly more than the average width of a character.
    private static final double CHARACTER_WIDTH = 7.2;

    @ParameterizedTest
    @EnumSource
    void runsAndIsSmallEnough(final Example example) {
        final var pipeline = example.load();
        final var recording = Recorder.record(pipeline);

        assertEquals(example == Example.DUPLICATE_KEY ? Recording.Ending.FAILED : Recording.Ending.COMPLETED,
                recording.ending());
        assertFalse(recording.truncated());
        final var diagram = new DiagramLayout(pipeline, Analysis.of(pipeline), Optional.of(recording),
                (text, _) -> text.length() * CHARACTER_WIDTH).at(0, OptionalInt.empty());
        assertTrue(diagram.width() <= MAX_WIDTH, () -> "width " + diagram.width());
        assertTrue(diagram.height() <= MAX_HEIGHT, () -> "height " + diagram.height());
    }

    /// The explanations tell these results.
    @Test
    void theResultsAreAsExplained() {
        final var results = Map.of(
                Example.SECOND_PAGE, "Banana, Lime, Cherry",
                Example.INT_STREAM_AND_BACK, "4 + 5 + 6 + 3",
                Example.WATCHING, true,
                Example.NO_ELEMENTS, true,
                Example.SKIP_START, 4L,
                Example.YOUNGEST, Optional.of(Person.SAMPLES.get(5)),
                Example.UNIQUE_NUMBERS, Set.of(1, 2, 3, 4, 5, 6),
                Example.FACTORIAL, List.of(120));
        results.forEach((example, result) ->
                assertEquals(Optional.of(result), Recorder.record(example.load()).result(), example::id));
        // the first thread to find a match wins
        assertTrue(Set.of(Optional.of(4), Optional.of(8)).contains(
                Recorder.record(Example.PARALLEL_MATCH.load()).result().orElseThrow()));
    }

    @ParameterizedTest
    @EnumSource
    void isStoredAsTheApplicationWritesIt(final Example example) throws IOException {
        final var output = new ByteArrayOutputStream();
        PipelineWriter.write(example.load(), output);
        try (var input = Example.class.getResourceAsStream("/name/ulbricht/streams/examples/" + example.id()
                + ".streams")) {
            assertArrayEquals(input.readAllBytes(), output.toByteArray());
        }
    }

    @ParameterizedTest
    @EnumSource
    void isExplained(final Example example) {
        for (final var locale : List.of(Locale.ROOT, Locale.GERMAN)) {
            assertFalse(ResourceBundle.getBundle("name.ulbricht.streams.i18n.messages", locale)
                    .getString("exampleText." + example.id()).isBlank());
        }
    }

    /// The title is suggested as the name of the file; some characters are not allowed there.
    @ParameterizedTest
    @EnumSource
    void theTitleCanBeAFileName(final Example example) {
        for (final var locale : List.of(Locale.ROOT, Locale.GERMAN)) {
            final var title = ResourceBundle.getBundle("name.ulbricht.streams.i18n.messages", locale)
                    .getString("example." + example.id());
            assertTrue(title.matches("[^<>:\"/\\\\|?*]+"), title);
        }
    }
}
