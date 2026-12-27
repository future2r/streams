package name.ulbricht.streams.run;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import name.ulbricht.streams.diagram.TrackTexts;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrackTest {

    private static final Station TO_LIST = new Station(Operation.TO_LIST);

    private Locale defaultLocale;

    @BeforeEach
    void rememberLocale() {
        this.defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(this.defaultLocale);
    }

    @Test
    void followsAPersonToTheirPets() {
        final var pipeline = new Pipeline(new Station(Operation.PERSONS),
                new Station(Operation.FLAT_MAP).with(Parameter.FUNCTION, "pets"),
                new Station(Operation.FILTER).with(Parameter.FUNCTION, "isSpecies").with(Parameter.ARGUMENT, "CAT"),
                TO_LIST);
        final var recording = Recorder.record(pipeline);

        assertEquals(List.of("List.stream passes on: David", "flatMap passes on: Luna, Bello, Coco",
                "filter passes on: Luna", "filter drops: Bello, Coco", "toList takes: Luna"),
                lines(recording, recording.source().get(3)));
        assertEquals(List.of("List.stream passes on: Clara", "flatMap makes nothing of: Clara"),
                lines(recording, recording.source().get(2)));

        // from a pet back to its person, but not to the other pets
        final var track = Track.of(recording, recording.source().get(3).id()).orElseThrow();
        final var luna = track.stops().get(1).passed().getFirst();
        assertEquals(List.of("List.stream passes on: David", "flatMap passes on: Luna", "filter passes on: Luna",
                "toList takes: Luna"), lines(recording, luna));
    }

    @Test
    void followsAnElementThroughWindows() {
        final var recording = record("1, 2, 3, 4", new Station(Operation.WINDOW_SLIDING).with(Parameter.SIZE, "2"),
                TO_LIST);

        assertEquals(List.of("Stream.of passes on: 2", "windowSliding passes on: [1, 2], [2, 3]",
                "toList takes: [1, 2], [2, 3]"), lines(recording, recording.source().get(1)));
    }

    @Test
    void theResultOfFoldBelongsToAllElements() {
        final var recording = record("1, 2, 3", new Station(Operation.FOLD), TO_LIST);

        assertEquals(List.of("Stream.of passes on: 1", "fold passes on: 6", "toList takes: 6"),
                lines(recording, recording.source().getFirst()));
        final var sum = recording.steps().stream().flatMap(step -> step.token().stream())
                .filter(token -> token.value().equals(6)).findFirst().orElseThrow();
        assertEquals(4, Track.of(recording, sum.id()).orElseThrow().tokens().size());
    }

    @Test
    void tellsWhereAnElementStays() {
        final var recording = record("3, 1, 2", new Station(Operation.SORTED),
                new Station(Operation.LIMIT).with(Parameter.COUNT, "1"), TO_LIST);

        assertEquals(List.of("Stream.of passes on: 3", "sorted keeps: 3"),
                lines(recording, recording.source().getFirst()));
    }

    @Test
    void anElementCanStayInTheSource() {
        final var recording = record("3, 1, 2", new Station(Operation.FIND_FIRST));

        assertEquals(List.of("The source never supplies this element."),
                lines(recording, recording.source().getLast()));
        assertEquals(Optional.empty(), Track.of(recording, 1000));
    }

    @Test
    void knowsWhenItLeavesAStation() {
        final var recording = record("3, 1", TO_LIST);
        final var track = Track.of(recording, recording.source().getLast().id()).orElseThrow();

        // the steps are: supply, collect, supply, collect
        assertFalse(track.hasPassed(0, 2));
        assertTrue(track.hasPassed(0, 3));
        assertFalse(track.hasPassed(1, recording.steps().size()));
    }

    private static List<String> lines(final Recording recording, final Token token) {
        return TrackTexts.lines(recording.pipeline(), Track.of(recording, token.id()).orElseThrow());
    }

    private static Recording record(final String numbers, final Station... stations) {
        final var all = new ArrayList<>(List.of(stations));
        all.addFirst(new Station(Operation.NUMBERS).with(Parameter.VALUES, numbers));
        return Recorder.record(new Pipeline(all, false));
    }
}
