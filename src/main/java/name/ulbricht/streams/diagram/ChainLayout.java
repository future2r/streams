package name.ulbricht.streams.diagram;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.diagram.Item.Element;
import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.ValueType;
import name.ulbricht.streams.model.Values;
import name.ulbricht.streams.run.Recording;
import name.ulbricht.streams.run.Snapshot;
import name.ulbricht.streams.run.Step;
import name.ulbricht.streams.run.Token;

/// Arranges the stations side by side, with the elements on the lines between them and those that wait or ended below
/// their station. For a parallel stream, only the stations are shown.
final class ChainLayout {

    private static final double STATION_HEIGHT = 64;
    private static final double MIN_STATION_WIDTH = 96;
    private static final double MAX_STATION_WIDTH = 180;
    private static final double STATION_PADDING = 24;

    /// Enough for three short elements in a row.
    private static final double AREA_WIDTH = 116;

    private static final double LINE_PADDING = 12;
    private static final double NOTE_HEIGHT = Canvas.LINE_HEIGHT + 4;

    /// The place of a station.
    ///
    /// @param column  the space for the station and everything below it
    /// @param station the station itself
    /// @param tokens  the elements that are ever below it
    private record Place(Box column, Box station, List<Token> tokens) {
    }

    private final Pipeline pipeline;
    private final Analysis analysis;
    private final Optional<Recording> recording;
    private final boolean withElements;
    private final Canvas measure;
    private final List<Place> inputs = new ArrayList<>();
    private final List<Place> places = new ArrayList<>();
    private double bottom;

    ChainLayout(final Pipeline pipeline, final Analysis analysis, final Optional<Recording> recording,
            final Canvas measure) {
        this.pipeline = pipeline;
        this.analysis = analysis;
        this.recording = recording;
        this.withElements = recording.isPresent() && !pipeline.parallel();
        this.measure = measure;
        this.bottom = Canvas.MARGIN;
        arrange();
    }

    /// Returns the lower edge of everything in the chain.
    double bottom() {
        return this.bottom;
    }

    double centerOf(final int station) {
        return this.places.get(station).station().centerX();
    }

    private void arrange() {
        var left = Canvas.MARGIN;
        var top = Canvas.MARGIN + Canvas.LINE_HEIGHT;
        if (this.pipeline.source().filter(ChainLayout::isConcat).isPresent()) {
            arrangeInputs();
            left = Math.max(this.inputs.getFirst().column().right(), this.inputs.getLast().column().right())
                    + 5 * LINE_PADDING;
            top = (this.inputs.getFirst().station().y() + this.inputs.getLast().station().y()) / 2;
        }
        for (var i = 0; i < this.pipeline.stations().size(); i++) {
            final var tokens = tokensEverBelow(i);
            final var stationWidth = stationWidth(this.pipeline.stations().get(i).operation().javaName(),
                    StationTexts.parameters(this.pipeline.stations().get(i)));
            final var width = Math.max(Math.max(stationWidth, columnWidth(tokens)), Math.max(
                    this.measure.width(note(i), TextStyle.SMALL),
                    this.measure.width(longestHeading(i), TextStyle.SMALL)));
            final var place = place(left, top, width, stationWidth, tokens, 2 * NOTE_HEIGHT);
            this.places.add(place);
            left = place.column().right() + lineWidth(i);
        }
    }

    /// Arranges the two sources of `concat` below each other.
    private void arrangeInputs() {
        final var source = this.pipeline.stations().getFirst();
        final var first = Math.min(Values.words(source.get(Parameter.VALUES)).size(), Values.MAX_COUNT);
        var top = Canvas.MARGIN + Canvas.LINE_HEIGHT;
        for (var i = 0; i < 2; i++) {
            final var tokens = this.withElements ? this.recording.orElseThrow().source() : List.<Token>of();
            final var split = Math.min(first, tokens.size());
            final var own = i == 0 ? tokens.subList(0, split) : tokens.subList(split, tokens.size());
            final var stationWidth = stationWidth(inputTitle(), inputText(i));
            final var place = place(Canvas.MARGIN, top, Math.max(stationWidth, columnWidth(own)), stationWidth, own,
                    Canvas.GAP);
            this.inputs.add(place);
            top = place.column().bottom() + Canvas.MARGIN;
        }
    }

    private Place place(final double left, final double top, final double width, final double stationWidth,
            final List<Token> tokens, final double headerHeight) {
        final var column = new Box(left, top, width, STATION_HEIGHT + headerHeight
                + new ElementArea(this.measure, width).heightFor(tokens));
        this.bottom = Math.max(this.bottom, column.bottom());
        return new Place(column, new Box(left + (width - stationWidth) / 2, top, stationWidth, STATION_HEIGHT),
                List.copyOf(tokens));
    }

    private double stationWidth(final String title, final String subtitle) {
        return Math.clamp(Math.max(this.measure.width(title, TextStyle.CODE_TITLE),
                this.measure.width(subtitle, TextStyle.BODY)) + STATION_PADDING, MIN_STATION_WIDTH, MAX_STATION_WIDTH);
    }

    private double columnWidth(final List<Token> tokens) {
        final var widest = tokens.stream().mapToDouble(this.measure::elementWidth).max().orElse(0);
        return tokens.size() > 1 ? Math.max(widest, AREA_WIDTH) : widest;
    }

    /// Returns the length of the line behind a station.
    private double lineWidth(final int index) {
        final var widest = this.withElements ? emissionsOf(index).stream().mapToDouble(this.measure::elementWidth)
                .max().orElse(0) : 0;
        return 2 * LINE_PADDING + Math.max(widest, Math.max(this.measure.width(typeAfter(index), TextStyle.CODE),
                this.measure.width(Messages.format("diagram.passed", longestCounter(index)), TextStyle.SMALL)));
    }

    /// Returns a number that is as long as the number of elements that leave a station can become.
    private String longestCounter(final int index) {
        return "9".repeat(String.valueOf(this.recording.isEmpty() ? 0 : emissionsOf(index).size()).length());
    }

    private List<Token> emissionsOf(final int station) {
        return this.recording.orElseThrow().steps().stream()
                .filter(step -> step.kind() == Step.Kind.EMIT && step.station() == station)
                .map(step -> step.token().orElseThrow()).toList();
    }

    private List<Token> tokensEverBelow(final int index) {
        if (!this.withElements) {
            return List.of();
        }
        final var station = this.pipeline.stations().get(index);
        if (station.operation().isSource()) {
            return isConcat(station) ? List.of() : this.recording.orElseThrow().source();
        }
        // the elements are in the groups of the details
        if (DetailsLayout.isBranching(station.operation())) {
            return List.of();
        }
        return this.recording.orElseThrow().steps().stream().filter(step -> step.station() == index
                && (step.kind() == Step.Kind.DROP || step.kind() == Step.Kind.HOLD
                || step.kind() == Step.Kind.CONSUME)).map(step -> step.token().orElseThrow()).toList();
    }

    void draw(final Canvas canvas, final int count, final Optional<Snapshot> snapshot, final OptionalInt selected) {
        final var step = count == 0 ? Optional.<Step>empty()
                : this.recording.map(run -> run.steps().get(count - 1));
        final var token = step.flatMap(Step::token).stream().mapToInt(Token::id).findFirst();
        drawInputs(canvas, snapshot, selected);
        for (var i = 0; i < this.places.size(); i++) {
            final var index = i;
            final var station = this.pipeline.stations().get(i);
            final var place = this.places.get(i);
            canvas.add(station(canvas, place.station(), i, station.operation().javaName(),
                    StationTexts.parameters(station), step.filter(done -> done.station() == index).isPresent(),
                    selected.isPresent() && selected.getAsInt() == i));
            final var column = place.column();
            canvas.centered(note(i), TextStyle.SMALL, column.x(), place.station().bottom() + 4, column.width(), true);
            if (this.withElements) {
                final var state = snapshot.orElseThrow();
                canvas.centered(heading(i, state), TextStyle.SMALL, column.x(),
                        place.station().bottom() + 4 + NOTE_HEIGHT, column.width(), false);
                drawElements(canvas, i, state, token);
            }
            if (i + 1 < this.places.size()) {
                drawLine(canvas, i, count, snapshot, step);
            }
        }
    }

    private void drawInputs(final Canvas canvas, final Optional<Snapshot> snapshot, final OptionalInt selected) {
        for (var i = 0; i < this.inputs.size(); i++) {
            final var place = this.inputs.get(i);
            final var concat = this.places.getFirst().station();
            canvas.add(new Item.Connection(place.station().right(), place.station().centerY(), concat.x(),
                    concat.centerY(), true, true));
            canvas.add(station(canvas, place.station(), 0, inputTitle(), inputText(i), false,
                    selected.isPresent() && selected.getAsInt() == 0));
            if (snapshot.isPresent()) {
                drawSource(canvas, place, place.station().bottom() + Canvas.GAP,
                        snapshot.get().stations().getFirst().passed());
            }
        }
    }

    private Item.Station station(final Canvas canvas, final Box box, final int index, final String title,
            final String subtitle, final boolean current, final boolean selected) {
        final var textWidth = box.width() - STATION_PADDING / 2;
        final var operation = this.pipeline.stations().get(index).operation();
        return new Item.Station(box, index, canvas.fit(title, TextStyle.CODE_TITLE, textWidth),
                canvas.fit(subtitle, TextStyle.BODY, textWidth), subtitle,
                operation.group(), !operation.isSource() && !operation.isTerminal(), current, selected,
                this.analysis.stations().get(index).problem().isPresent());
    }

    private void drawElements(final Canvas canvas, final int index, final Snapshot snapshot,
            final OptionalInt token) {
        final var place = this.places.get(index);
        final var top = place.station().bottom() + 2 * NOTE_HEIGHT;
        if (this.pipeline.stations().get(index).operation().isSource()) {
            drawSource(canvas, place, top, snapshot.stations().get(index).passed());
            return;
        }
        final var state = snapshot.stations().get(index);
        final var tokens = new ArrayList<>(state.held());
        tokens.addAll(state.dropped());
        if (!place.tokens().isEmpty() && this.pipeline.stations().get(index).operation().isTerminal()) {
            tokens.addAll(snapshot.collected());
        }
        new ElementArea(canvas, place.column().width()).draw(tokens, tokens.size() - 1, place.column().x(), top,
                _ -> Element.Look.PRESENT, token);
    }

    private static void drawSource(final Canvas canvas, final Place place, final double top, final int supplied) {
        if (!place.tokens().isEmpty()) {
            final var before = place.tokens().getFirst().origins().getFirst();
            new ElementArea(canvas, place.column().width()).draw(place.tokens(), supplied - before,
                    place.column().x(), top, element -> element.origins().getFirst() < supplied
                            ? Element.Look.GONE : Element.Look.PRESENT, OptionalInt.empty());
        }
    }

    private void drawLine(final Canvas canvas, final int index, final int count,
            final Optional<Snapshot> snapshot, final Optional<Step> step) {
        final var from = this.places.get(index);
        final var to = this.places.get(index + 1);
        final var middle = from.station().centerY();
        canvas.add(new Item.Connection(from.station().right(), middle, to.station().x(), middle, false, true,
                canvas.track().filter(track -> track.hasPassed(index, count)).isPresent()));
        final var left = from.column().right();
        final var width = to.column().x() - left;
        canvas.centered(typeAfter(index), TextStyle.CODE, left, middle - STATION_HEIGHT / 2 - 4, width, true);
        if (snapshot.isEmpty()) {
            return;
        }
        final var state = snapshot.get().stations().get(index);
        canvas.centered(passed(state.passed()), TextStyle.SMALL, left, middle + Canvas.LINE_HEIGHT, width, true);
        if (this.withElements && !state.leaving().isEmpty()) {
            final var token = state.leaving().getLast();
            final var moving = step.filter(done -> done.kind() == Step.Kind.EMIT && done.station() == index)
                    .isPresent();
            final var size = canvas.elementWidth(token);
            canvas.add(canvas.element(token, left + (width - size) / 2, middle - Canvas.ELEMENT_HEIGHT / 2,
                    Element.Look.PRESENT, Canvas.hueOf(token), moving,
                    moving ? Optional.of(new Box(from.station().right(), middle - Canvas.ELEMENT_HEIGHT / 2, size,
                            Canvas.ELEMENT_HEIGHT)) : Optional.empty()));
        }
    }

    private String typeAfter(final int index) {
        return this.analysis.stations().get(index).output().map(ValueType::javaName).orElse("?");
    }

    private String note(final int index) {
        return Messages.format("group." + this.pipeline.stations().get(index).operation().group().name());
    }

    private static String passed(final int count) {
        return Messages.format("diagram.passed", String.valueOf(count));
    }

    /// Returns the line above the elements of a station.
    private String heading(final int index, final Snapshot snapshot) {
        final var station = this.pipeline.stations().get(index);
        final var state = snapshot.stations().get(index);
        final var source = this.recording.orElseThrow().source().size();
        return switch (station.operation()) {
            case LIMIT -> Messages.format("diagram.free",
                    String.valueOf(station.number(Parameter.COUNT) - state.passed()), station.get(Parameter.COUNT));
            case ITERATE -> Messages.format("diagram.suppliedEndless", String.valueOf(state.passed()));
            default -> {
                if (station.operation().isSource()) {
                    yield Messages.format("diagram.supplied", String.valueOf(state.passed()), String.valueOf(source));
                }
                if (station.operation().isTerminal()) {
                    yield Messages.format("diagram.collected", String.valueOf(snapshot.collected().size()));
                }
                if (this.places.get(index).tokens().isEmpty()) {
                    yield "";
                }
                yield state.held().isEmpty() && !isHolding(index)
                        ? Messages.format("diagram.dropped", String.valueOf(state.dropped().size()))
                        : Messages.format("diagram.held", String.valueOf(state.held().size()));
            }
        };
    }

    private boolean isHolding(final int index) {
        return this.recording.orElseThrow().steps().stream()
                .anyMatch(step -> step.station() == index && step.kind() == Step.Kind.HOLD);
    }

    private String longestHeading(final int index) {
        if (!this.withElements) {
            return "";
        }
        final var most = longestCounter(Math.max(index - 1, 0));
        final var station = this.pipeline.stations().get(index);
        return switch (station.operation()) {
            case LIMIT -> Messages.format("diagram.free", station.get(Parameter.COUNT), station.get(Parameter.COUNT));
            case ITERATE -> Messages.format("diagram.suppliedEndless", most);
            default -> {
                if (station.operation().isSource()) {
                    yield Messages.format("diagram.supplied", most,
                            String.valueOf(this.recording.orElseThrow().source().size()));
                }
                yield Messages.format(station.operation().isTerminal() ? "diagram.collected" : "diagram.dropped", most);
            }
        };
    }

    private static boolean isConcat(final Station station) {
        return station.operation() == Operation.CONCAT_NUMBERS || station.operation() == Operation.CONCAT_WORDS;
    }

    private static String inputTitle() {
        return Operation.NUMBERS.javaName();
    }

    private String inputText(final int index) {
        final var values = this.pipeline.stations().getFirst()
                .get(index == 0 ? Parameter.VALUES : Parameter.MORE_VALUES);
        return StationTexts.elements(Values.words(values).size());
    }
}
