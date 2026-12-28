package name.ulbricht.streams.diagram;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Person;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.run.Recorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NarrationTest {

    private static final Station NUMBERS = new Station(Operation.NUMBERS).with(Parameter.VALUES, "1, 2");

    private Locale defaultLocale;

    @BeforeEach
    void useEnglish() {
        this.defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(this.defaultLocale);
    }

    @Test
    void tellsEveryStep() {
        assertEquals(List.of(
                "Nothing has happened yet: only the terminal operation makes the stream run.",
                "The source supplies 1, because the end of the pipeline has asked for an element.",
                "filter does not pass on 1.",
                "The source supplies 2, because the end of the pipeline has asked for an element.",
                "2 passes filter.",
                "map makes 4 from 2.",
                "toList takes 4.",
                "The stream is finished. [4]"),
                tell(new Pipeline(NUMBERS, new Station(Operation.FILTER), new Station(Operation.MAP),
                        new Station(Operation.TO_LIST))));
    }

    @Test
    void tellsThatASetAlreadyContainsAnElement() {
        final var texts = tell(new Pipeline(NUMBERS.with(Parameter.VALUES, "1, 1"), new Station(Operation.TO_SET)));

        assertEquals("toSet takes 1.", texts.get(2));
        assertEquals("toSet does not add 1: the set already contains an equal element.", texts.get(4));
    }

    @Test
    void tellsWhyNothingHappens() {
        assertEquals(List.of("There is no terminal operation, so nothing happens: streams are lazy."),
                tell(new Pipeline(NUMBERS)));
    }

    @Test
    void tellsHowARunFails() {
        final var texts = tell(new Pipeline(new Station(Operation.WORDS).with(Parameter.VALUES, "a, a"),
                new Station(Operation.TO_MAP)));

        assertTrue(texts.getLast().contains("The stream ends with an exception: Duplicate key"), texts.getLast());
    }

    @Test
    void aValueWithAFullStopEndsTheSentence() {
        final var texts = tell(new Pipeline(new Station(Operation.WORDS).with(Parameter.VALUES, "Once."),
                new Station(Operation.MAP).with(Parameter.FUNCTION, "upperCase"), new Station(Operation.TO_LIST)));

        assertTrue(texts.contains("map makes ONCE. from Once."), texts::toString);
    }

    @Test
    void namesTheThreadsOfAParallelStream() {
        final var texts = tell(new Pipeline(List.of(NUMBERS, new Station(Operation.TO_LIST)), true));

        assertTrue(texts.stream().skip(1).limit(texts.size() - 2).allMatch(text -> text.startsWith("Thread ")));
    }

    @Test
    void writesValuesBriefly() {
        assertEquals("[Anna, Ben]", ValueTexts.shortText(Person.SAMPLES.subList(0, 2)));
        assertEquals("\"\"", ValueTexts.shortText(""));
        assertEquals("abc…", ValueTexts.text("abcdef", 3));
        assertEquals("a…", ValueTexts.shorten("a😀b", 2));
        assertEquals("a↵b", ValueTexts.shortText("a\nb"));
    }

    private static List<String> tell(final Pipeline pipeline) {
        final var recording = Recorder.record(pipeline);
        return IntStream.rangeClosed(0, recording.steps().size()).mapToObj(step -> Narration.of(recording, step))
                .toList();
    }
}
