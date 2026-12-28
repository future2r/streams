package name.ulbricht.streams.diagram;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.run.Recorder;
import name.ulbricht.streams.run.Recording;
import name.ulbricht.streams.run.Track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiagramLayoutTest {

    /// The number of steps of a recording to look at.
    private static final int SAMPLES = 12;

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

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 7, 250})
    void nothingOverlapsWhateverTheNumberOfElements(final int count) {
        final var values = IntStream.range(0, count).mapToObj(String::valueOf).collect(Collectors.joining(", "));
        final var words = IntStream.range(0, count).mapToObj(i -> "w".repeat(1 + i % 30)).collect(
                Collectors.joining(", "));
        for (final var source : List.of(new Station(Operation.NUMBERS).with(Parameter.VALUES, values),
                new Station(Operation.WORDS).with(Parameter.VALUES, words),
                new Station(Operation.CONCAT_WORDS).with(Parameter.VALUES, words).with(Parameter.MORE_VALUES,
                        words))) {
            checkEveryOperationAfter(source);
        }
    }

    @Test
    void nothingOverlapsWithPersonsAndEndlessSources() {
        checkEveryOperationAfter(new Station(Operation.PERSONS));
        check(new Pipeline(new Station(Operation.ITERATE), new Station(Operation.LIMIT),
                new Station(Operation.TO_LIST)));
        check(new Pipeline(new Station(Operation.ITERATE), new Station(Operation.TO_LIST)));
        check(new Pipeline(List.of(new Station(Operation.ITERATE), new Station(Operation.LIMIT),
                new Station(Operation.TO_LIST)), true));
    }

    @Test
    void nothingOverlapsWithVeryLongWords() {
        final var words = IntStream.range(0, 12).mapToObj(i -> i + "Donaudampfschifffahrt".repeat(20))
                .collect(Collectors.joining(", "));

        checkEveryOperationAfter(new Station(Operation.WORDS).with(Parameter.VALUES, words));
    }

    @Test
    void nothingOverlapsWithFifteenStations() {
        final var stations = new ArrayList<Station>();
        stations.add(new Station(Operation.RANGE).with(Parameter.TO, "40"));
        for (var i = 0; i < 13; i++) {
            stations.add(new Station(List.of(Operation.MAP, Operation.SORTED, Operation.PEEK, Operation.DISTINCT)
                    .get(i % 4)));
        }
        stations.add(new Station(Operation.TO_LIST));

        check(new Pipeline(stations, false));
        check(new Pipeline(stations, true));
    }

    /// The first four words are longer than the last four.
    @Test
    void nothingOverlapsWhileOneElementBecomesMany() {
        check(new Pipeline(new Station(Operation.WORDS).with(Parameter.VALUES, "Watermelons berries and some figs"),
                new Station(Operation.FLAT_MAP).with(Parameter.FUNCTION, "words"), new Station(Operation.TO_LIST)));
    }

    @Test
    void nothingOverlapsWithFiftyGroups() {
        final var range = new Station(Operation.RANGE).with(Parameter.TO, "200");
        final var groups = new Station(Operation.GROUPING_BY).with(Parameter.ARGUMENT, "50");

        check(new Pipeline(range, groups));
        check(new Pipeline(List.of(range, groups), true));
    }

    @Test
    void anUnfinishedPipelineIsShownToo() {
        check(new Pipeline());
        check(new Pipeline(new Station(Operation.NUMBERS)));
        check(new Pipeline(new Station(Operation.FILTER), new Station(Operation.TO_LIST)));
        final var wrong = new Pipeline(new Station(Operation.WORDS), new Station(Operation.FILTER),
                new Station(Operation.TO_LIST));
        check(wrong);

        final var stations = stationsOf(layout(wrong, Optional.empty()).at(0, OptionalInt.of(1)));
        assertEquals(List.of(false, true, false), stations.stream().map(Item.Station::wrong).toList());
        assertEquals(List.of(false, true, false), stations.stream().map(Item.Station::selected).toList());
    }

    @Test
    void theStationsStayWhereTheyAre() {
        final var pipeline = new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.SORTED),
                new Station(Operation.LIMIT), new Station(Operation.TO_LIST));
        final var recording = Recorder.record(pipeline);
        final var layout = layout(pipeline, Optional.of(recording));
        final var places = placesOf(layout.at(0, OptionalInt.empty()));

        for (var step = 1; step <= recording.steps().size(); step++) {
            assertEquals(places, placesOf(layout.at(step, OptionalInt.empty())));
        }
    }

    @Test
    void theElementOfTheStepMovesAwayFromItsStation() {
        final var pipeline = new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.TO_LIST));

        final var diagram = layout(pipeline, Optional.of(Recorder.record(pipeline))).at(1, OptionalInt.empty());

        final var moving = diagram.items().stream().filter(Item.Element.class::isInstance)
                .map(Item.Element.class::cast).filter(element -> element.start().isPresent()).toList();
        assertEquals(1, moving.size());
        assertTrue(moving.getFirst().start().orElseThrow().x() < moving.getFirst().box().x());
        assertTrue(stationsOf(diagram).getFirst().current());
    }

    @Test
    void aSetShowsEqualElementsOnlyOnce() {
        final var pipeline = new Pipeline(new Station(Operation.NUMBERS).with(Parameter.VALUES, "1, 2, 1"),
                new Station(Operation.TO_SET));
        final var recording = Recorder.record(pipeline);

        // the last step before the result takes the second 1
        final var diagram = layout(pipeline, Optional.of(recording)).at(recording.steps().size() - 1,
                OptionalInt.empty());

        final var station = stationsOf(diagram).getLast().box();
        final var elements = diagram.items().stream().filter(Item.Element.class::isInstance)
                .map(Item.Element.class::cast).filter(element -> element.box().y() > station.bottom()
                        && element.box().right() > station.x()).toList();
        assertEquals(List.of("1", "2"), elements.stream().map(Item.Element::text).toList());
        assertEquals(List.of(true, false), elements.stream().map(Item.Element::current).toList());
        assertTrue(textsOf(diagram).contains("collected: 2"), () -> textsOf(diagram).toString());
    }

    @Test
    void aSetShowsATrackedElementThatItAlreadyContains() {
        final var pipeline = new Pipeline(new Station(Operation.NUMBERS).with(Parameter.VALUES, "1, 2, 1"),
                new Station(Operation.TO_SET));
        final var recording = Recorder.record(pipeline);
        final var second = recording.source().getLast().id();
        final var layout = layout(pipeline, Optional.of(recording));
        final var end = recording.steps().size();

        // the second 1 arrives in the last step before the result
        for (var step = end - 2; step <= end; step++) {
            final var diagram = layout.at(step, OptionalInt.empty(), Track.of(recording, second));
            final var station = stationsOf(diagram).getLast().box();
            final var tracked = diagram.items().stream().filter(Item.Element.class::isInstance)
                    .map(Item.Element.class::cast).filter(element -> element.box().y() > station.bottom()
                            && element.box().right() > station.x())
                    .map(element -> element.tracking() == Item.Element.Tracking.RELATED).toList();
            assertEquals(List.of(step > end - 2, false), tracked);
        }
    }

    @Test
    void aCollectorShowsItsGroups() {
        final var pipeline = new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.GROUPING_BY));
        final var recording = Recorder.record(pipeline);

        final var diagram = layout(pipeline, Optional.of(recording)).at(recording.steps().size(),
                OptionalInt.empty());

        assertEquals(3, diagram.items().stream().filter(item -> item instanceof final Item.Panel panel
                && panel.kind() == Item.Panel.Kind.GROUP).count());
        assertTrue(textsOf(diagram).contains("[7, 4]"), textsOf(diagram).toString());
        assertTrue(textsOf(diagram).contains("Map<Integer, List<Integer>>")
                || textsOf(diagram).stream().anyMatch(text -> text.startsWith("Map<Int")));
    }

    @Test
    void theDetailsTellWhatHappensInsideTheGroups() {
        final var grouping = new Station(Operation.GROUPING_BY);

        assertTrue(finalTexts(new Pipeline(new Station(Operation.NUMBERS),
                grouping.with(Parameter.DOWNSTREAM_FUNCTION, "even"))).stream()
                .anyMatch(text -> text.contains("filtering: ")));
        // counting ignores what the elements are mapped to
        assertTrue(finalTexts(new Pipeline(new Station(Operation.NUMBERS),
                grouping.with(Parameter.DOWNSTREAM_FUNCTION, "square").with(Parameter.DOWNSTREAM, "counting")))
                .stream().noneMatch(text -> text.contains("mapping: ")));
    }

    @Test
    void thePartsOfAMeanShowSumAndCount() {
        final var numbers = new Station(Operation.NUMBERS).with(Parameter.VALUES, "1, 2, 6");
        for (final var pipeline : List.of(
                new Pipeline(List.of(numbers, new Station(Operation.MAP_TO_INT), new Station(Operation.AVERAGE)), true),
                new Pipeline(List.of(numbers, new Station(Operation.AVERAGING)), true))) {
            final var texts = finalTexts(pipeline);
            assertTrue(texts.contains("9 / 3"), texts::toString);
        }
    }

    private static List<String> finalTexts(final Pipeline pipeline) {
        final var recording = Recorder.record(pipeline);
        return textsOf(layout(pipeline, Optional.of(recording)).at(recording.steps().size(), OptionalInt.empty()));
    }

    @Test
    void theDetailsTellHowManyRowsAreMissing() {
        final var pipeline = new Pipeline(new Station(Operation.PERSONS),
                new Station(Operation.FLAT_MAP).with(Parameter.FUNCTION, "pets"), new Station(Operation.TO_LIST));
        final var recording = Recorder.record(pipeline);

        final var texts = textsOf(layout(pipeline, Optional.of(recording)).at(recording.steps().size(),
                OptionalInt.empty()));

        assertTrue(texts.contains("+ 3 more"), texts::toString);
    }

    @Test
    void theHeadingOfThePartialResultsIsNeverCutOff() {
        final var pipeline = new Pipeline(List.of(new Station(Operation.NUMBERS).with(Parameter.VALUES, "1, 2"),
                new Station(Operation.TO_LIST)), true);

        final var texts = textsOf(layout(pipeline, Optional.of(Recorder.record(pipeline))).at(0,
                OptionalInt.empty()));

        assertTrue(texts.contains(Messages.format("diagram.combine")), texts::toString);
    }

    @Test
    void theWayOfTheTrackedElementIsMarked() {
        final var pipeline = new Pipeline(new Station(Operation.NUMBERS).with(Parameter.VALUES, "1, 2"),
                new Station(Operation.MAP), new Station(Operation.TO_LIST));
        final var recording = Recorder.record(pipeline);
        final var track = Track.of(recording, recording.source().getFirst().id());
        final var layout = layout(pipeline, Optional.of(recording));
        final var end = layout.at(recording.steps().size(), OptionalInt.empty(), track);

        assertEquals(List.of(false, false), linesOf(layout.at(0, OptionalInt.empty(), track)));
        assertEquals(List.of(true, true), linesOf(end));
        assertEquals(List.of(false, false), linesOf(layout.at(recording.steps().size(), OptionalInt.empty())));
        final var tracking = end.items().stream().filter(Item.Element.class::isInstance)
                .map(Item.Element.class::cast).map(Item.Element::tracking).toList();
        assertTrue(tracking.contains(Item.Element.Tracking.RELATED));
        assertTrue(tracking.contains(Item.Element.Tracking.UNRELATED));
        assertFalse(tracking.contains(Item.Element.Tracking.NONE));
    }

    @Test
    void aStationIsDroppedBetweenItsNeighbors() {
        final var pipeline = new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.FILTER),
                new Station(Operation.MAP), new Station(Operation.SORTED), new Station(Operation.TO_LIST));
        final var diagram = layout(pipeline, Optional.empty()).at(0, OptionalInt.empty());
        final var boxes = placesOf(diagram);

        assertEquals(List.of(false, true, true, true, false), stationsOf(diagram).stream()
                .map(Item.Station::movable).toList());
        assertEquals(1, diagram.targetOf(1, boxes.get(1).centerX()));
        assertEquals(1, diagram.targetOf(3, 0));
        assertEquals(3, diagram.targetOf(1, 10_000));
        assertEquals(2, diagram.targetOf(1, boxes.get(2).centerX() + 1));
        assertEquals(Optional.empty(), diagram.markOf(2, 2));
        assertTrue(diagram.markOf(1, 3).orElseThrow().fromX() > boxes.get(3).right());
        assertTrue(diagram.markOf(3, 1).orElseThrow().fromX() < boxes.get(1).x());
    }

    private static List<Boolean> linesOf(final Diagram diagram) {
        return diagram.items().stream().filter(Item.Connection.class::isInstance).map(Item.Connection.class::cast)
                .map(Item.Connection::tracked).toList();
    }

    private static void checkEveryOperationAfter(final Station source) {
        final var type = Analysis.of(new Pipeline(source)).stations().getFirst().output().orElseThrow();
        for (final var operation : Operation.values()) {
            if (operation.isSource() || !Analysis.accepts(operation, type)) {
                continue;
            }
            final var stations = new ArrayList<>(List.of(source, Station.fitting(operation, type)));
            if (!operation.isTerminal()) {
                stations.add(new Station(Operation.TO_LIST));
            }
            check(new Pipeline(stations, false));
            check(new Pipeline(stations, true));
        }
    }

    private static void check(final Pipeline pipeline) {
        final var recording = Analysis.of(pipeline).isRunnable() ? Optional.of(Recorder.record(pipeline))
                : Optional.<Recording>empty();
        final var steps = recording.map(run -> run.steps().size()).orElse(0);
        for (final var language : List.of(Locale.US, Locale.GERMANY)) {
            Locale.setDefault(language);
            final var layout = layout(pipeline, recording);
            for (var sample = 0; sample <= SAMPLES; sample++) {
                final var selected = sample % 3 == 0 || pipeline.stations().isEmpty() ? OptionalInt.empty()
                        : OptionalInt.of(sample % pipeline.stations().size());
                final var step = steps * sample / SAMPLES;
                checkDiagram(layout.at(step, selected), () -> pipeline + " after step " + step + " of " + steps);
            }
        }
    }

    private static void checkDiagram(final Diagram diagram, final Supplier<String> description) {
        final var items = diagram.items().stream().filter(item -> !(item instanceof Item.Connection)).toList();
        final var picture = new Box(0, 0, diagram.width(), diagram.height());
        for (var i = 0; i < items.size(); i++) {
            final var item = items.get(i);
            assertTrue(picture.contains(item.box()), () -> item + " is outside: " + description.get());
            if (item instanceof final Item.Caption caption) {
                assertTrue(width(caption.text(), caption.style()) <= caption.box().width(),
                        () -> caption + " is cut off: " + description.get());
            }
            for (final var other : items.subList(i + 1, items.size())) {
                if (item.box().overlaps(other.box())) {
                    assertTrue(item instanceof Item.Panel && item.box().contains(other.box()),
                            () -> item + " overlaps " + other + ": " + description.get());
                }
            }
        }
        assertFalse(Double.isNaN(diagram.width() + diagram.height()));
    }

    private static DiagramLayout layout(final Pipeline pipeline, final Optional<Recording> recording) {
        return new DiagramLayout(pipeline, Analysis.of(pipeline), recording, DiagramLayoutTest::width);
    }

    private static double width(final String text, final TextStyle style) {
        return text.length() * switch (style) {
            case CODE_TITLE -> 8.5;
            case CODE, STRONG -> 7.5;
            case BODY -> 7;
            case SMALL -> 6.5;
        };
    }

    private static List<Item.Station> stationsOf(final Diagram diagram) {
        return diagram.items().stream().filter(Item.Station.class::isInstance).map(Item.Station.class::cast).toList();
    }

    private static List<Box> placesOf(final Diagram diagram) {
        return stationsOf(diagram).stream().map(Item.Station::box).toList();
    }

    private static List<String> textsOf(final Diagram diagram) {
        return diagram.items().stream().filter(Item.Caption.class::isInstance)
                .map(item -> ((Item.Caption) item).text()).toList();
    }
}
