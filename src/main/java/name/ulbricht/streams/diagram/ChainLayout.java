package name.ulbricht.streams.diagram;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Stream;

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

    /// The steps after which an element is below the station.
    private static final Set<Step.Kind> STAYING = Set.of(Step.Kind.DROP, Step.Kind.HOLD, Step.Kind.CONSUME);

    /// The texts of a station.
    ///
    /// @param title    the name of the operation
    /// @param subtitle its parameters
    private record Label(String title, String subtitle) {

        static Label of(final Station station) {
            return new Label(station.operation().javaName(), StationTexts.parameters(station));
        }
    }

    /// The place of a station.
    ///
    /// @param label   the texts of the station
    /// @param column  the space for the station and everything below it
    /// @param station the station itself
    /// @param tokens  the elements that are ever below it
    private record Place(Label label, Box column, Box station, List<Token> tokens) {
    }

    /// What is shown at the moment.
    ///
    /// @param count    the number of steps that have been done
    /// @param step     the last of them, empty at the beginning
    /// @param snapshot the state after them, empty if the pipeline cannot run
    /// @param selected the index of the selected station
    private record Moment(int count, Optional<Step> step, Optional<Snapshot> snapshot, OptionalInt selected) {

        boolean isAt(final int station) {
            return this.step.filter(done -> done.station() == station).isPresent();
        }

        boolean isSelected(final int station) {
            return this.selected.equals(OptionalInt.of(station));
        }

        /// Returns the id of the element of the current step.
        OptionalInt token() {
            return this.step.flatMap(Step::token).stream().mapToInt(Token::id).findFirst();
        }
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
            final var textWidth = this.measure.widest(TextStyle.SMALL, Stream.of(note(i), longestHeading(i)));
            final var place = place(Label.of(this.pipeline.stations().get(i)), tokensEverBelow(i), left, top,
                    2 * NOTE_HEIGHT, textWidth);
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
            final var place = place(inputLabel(i), own, Canvas.MARGIN, top, Canvas.GAP, 0);
            this.inputs.add(place);
            top = place.column().bottom() + Canvas.MARGIN;
        }
    }

    /// Reserves the place of a station.
    ///
    /// @param label      the texts of the station
    /// @param tokens     the elements that are ever below it
    /// @param left       the left edge
    /// @param top        the upper edge
    /// @param textHeight the height of the texts between the station and the elements
    /// @param textWidth  the width of these texts
    private Place place(final Label label, final List<Token> tokens, final double left, final double top,
            final double textHeight, final double textWidth) {
        final var stationWidth = stationWidth(label);
        final var width = Math.max(Math.max(stationWidth, columnWidth(tokens)), textWidth);
        final var column = new Box(left, top, width, STATION_HEIGHT + textHeight
                + new ElementArea(this.measure, width).heightFor(tokens));
        this.bottom = Math.max(this.bottom, column.bottom());
        final var station = new Box(left + (width - stationWidth) / 2, top, stationWidth, STATION_HEIGHT);
        return new Place(label, column, station, List.copyOf(tokens));
    }

    private double stationWidth(final Label label) {
        final var textWidth = Math.max(this.measure.width(label.title(), TextStyle.CODE_TITLE),
                this.measure.width(label.subtitle(), TextStyle.BODY));
        return Math.clamp(textWidth + STATION_PADDING, MIN_STATION_WIDTH, MAX_STATION_WIDTH);
    }

    private double columnWidth(final List<Token> tokens) {
        final var widest = tokens.stream().mapToDouble(this.measure::elementWidth).max().orElse(0);
        return tokens.size() > 1 ? Math.max(widest, AREA_WIDTH) : widest;
    }

    /// Returns the length of the line behind a station.
    private double lineWidth(final int index) {
        final var emissions = this.withElements ? emissionsOf(index) : List.<Token>of();
        final var widest = emissions.stream().mapToDouble(this.measure::elementWidth).max().orElse(0);
        final var typeWidth = this.measure.width(typeAfter(index), TextStyle.CODE);
        final var counterWidth = this.measure.width(Messages.format("diagram.passed", longestCounter(index)),
                TextStyle.SMALL);
        return 2 * LINE_PADDING + Math.max(widest, Math.max(typeWidth, counterWidth));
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
        return contentOf(station, this.recording.orElseThrow().steps().stream()
                .filter(step -> step.station() == index && STAYING.contains(step.kind()))
                .map(step -> step.token().orElseThrow()).toList());
    }

    /// Returns the elements that a station contains after some have arrived: a set keeps only the first of equal ones.
    private static List<Token> contentOf(final Station station, final List<Token> arrived) {
        return station.operation() == Operation.TO_SET ? arrived.stream().distinct().toList() : arrived;
    }

    void draw(final Canvas canvas, final int count, final Optional<Snapshot> snapshot, final OptionalInt selected) {
        final var step = count == 0 ? Optional.<Step>empty()
                : this.recording.map(run -> run.steps().get(count - 1));
        final var moment = new Moment(count, step, snapshot, selected);
        drawInputs(canvas, moment);
        for (var i = 0; i < this.places.size(); i++) {
            final var place = this.places.get(i);
            canvas.add(station(canvas, place, i, moment.isAt(i), moment.isSelected(i)));
            final var column = place.column();
            canvas.centered(StyledText.muted(note(i), TextStyle.SMALL), column.x(), place.station().bottom() + 4,
                    column.width());
            if (this.withElements) {
                final var state = snapshot.orElseThrow();
                canvas.centered(StyledText.of(heading(i, state), TextStyle.SMALL), column.x(),
                        place.station().bottom() + 4 + NOTE_HEIGHT, column.width());
                drawElements(canvas, i, state, moment.token());
            }
            if (i + 1 < this.places.size()) {
                drawLine(canvas, i, moment);
            }
        }
    }

    private void drawInputs(final Canvas canvas, final Moment moment) {
        for (final var place : this.inputs) {
            final var concat = this.places.getFirst().station();
            canvas.add(Item.Connection.curvedArrow(place.station().right(), place.station().centerY(), concat.x(),
                    concat.centerY()));
            // they stand for the station of concat, but every step happens there
            final var current = false;
            canvas.add(station(canvas, place, 0, current, moment.isSelected(0)));
            moment.snapshot().ifPresent(state -> drawSource(canvas, place, place.station().bottom() + Canvas.GAP,
                    state.stations().getFirst().passed()));
        }
    }

    private Item.Station station(final Canvas canvas, final Place place, final int index, final boolean current,
            final boolean selected) {
        final var label = place.label();
        final var textWidth = place.station().width() - STATION_PADDING / 2;
        final var operation = this.pipeline.stations().get(index).operation();
        final var movable = !operation.isSource() && !operation.isTerminal();
        final var wrong = this.analysis.stations().get(index).problem().isPresent();
        return new Item.Station(place.station(), index, canvas.fit(label.title(), TextStyle.CODE_TITLE, textWidth),
                canvas.fit(label.subtitle(), TextStyle.BODY, textWidth), label.subtitle(), operation.group(), movable,
                current, selected, wrong);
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
        final var station = this.pipeline.stations().get(index);
        final var tokens = new ArrayList<>(state.held());
        tokens.addAll(state.dropped());
        if (!place.tokens().isEmpty() && station.operation().isTerminal()) {
            tokens.addAll(contentOf(station, snapshot.collected()));
        }
        var important = tokens.size() - 1;
        var current = token;
        if (station.operation() == Operation.TO_SET && !tokens.isEmpty()) {
            // a tracked element that has arrived is shown instead of the equal one, so that its way ends in the set
            canvas.track().ifPresent(track -> snapshot.collected().stream()
                    .filter(arrived -> track.tokens().contains(arrived.id()))
                    .forEach(arrived -> tokens.replaceAll(shown -> shown.equals(arrived)
                            && !track.tokens().contains(shown.id()) ? arrived : shown)));
            // for an element that the set already contains, the equal one is shown
            final var last = snapshot.collected().getLast();
            important = tokens.indexOf(last);
            if (token.equals(OptionalInt.of(last.id()))) {
                current = OptionalInt.of(tokens.get(important).id());
            }
        }
        new ElementArea(canvas, place.column().width()).draw(tokens, important, place.column().x(), top,
                _ -> Element.Look.PRESENT, current);
    }

    private static void drawSource(final Canvas canvas, final Place place, final double top, final int supplied) {
        if (!place.tokens().isEmpty()) {
            final var before = place.tokens().getFirst().origins().getFirst();
            new ElementArea(canvas, place.column().width()).draw(place.tokens(), supplied - before,
                    place.column().x(), top, element -> element.origins().getFirst() < supplied
                            ? Element.Look.GONE : Element.Look.PRESENT, OptionalInt.empty());
        }
    }

    /// Draws the line behind a station, with the type and the number of the elements and the last one on its way.
    private void drawLine(final Canvas canvas, final int index, final Moment moment) {
        final var from = this.places.get(index);
        final var to = this.places.get(index + 1);
        final var middle = from.station().centerY();
        final var tracked = canvas.track().filter(track -> track.hasPassed(index, moment.count())).isPresent();
        canvas.add(Item.Connection.arrow(from.station().right(), middle, to.station().x(), middle)
                .withTracked(tracked));
        final var left = from.column().right();
        final var width = to.column().x() - left;
        canvas.centered(StyledText.muted(typeAfter(index), TextStyle.CODE), left, middle - STATION_HEIGHT / 2 - 4,
                width);
        if (moment.snapshot().isEmpty()) {
            return;
        }
        final var state = moment.snapshot().get().stations().get(index);
        final var passed = Messages.format("diagram.passed", String.valueOf(state.passed()));
        canvas.centered(StyledText.muted(passed, TextStyle.SMALL), left, middle + Canvas.LINE_HEIGHT, width);
        if (this.withElements && !state.leaving().isEmpty()) {
            final var token = state.leaving().getLast();
            final var size = canvas.elementWidth(token);
            final var top = middle - Canvas.ELEMENT_HEIGHT / 2;
            final var moving = moment.step().filter(step -> step.kind() == Step.Kind.EMIT && step.station() == index)
                    .isPresent();
            final var element = canvas.element(token, left + (width - size) / 2, top,
                    ElementStyle.present(token, moving ? moment.token() : OptionalInt.empty()));
            canvas.add(moving ? element.movingFrom(new Box(from.station().right(), top, size, Canvas.ELEMENT_HEIGHT))
                    : element);
        }
    }

    private String typeAfter(final int index) {
        return this.analysis.stations().get(index).output().map(ValueType::javaName).orElse("?");
    }

    private String note(final int index) {
        return Messages.format("group." + this.pipeline.stations().get(index).operation().group().name());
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
                    yield Messages.format("diagram.collected",
                            String.valueOf(contentOf(station, snapshot.collected()).size()));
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

    private Label inputLabel(final int index) {
        final var values = this.pipeline.stations().getFirst()
                .get(index == 0 ? Parameter.VALUES : Parameter.MORE_VALUES);
        return new Label(Operation.NUMBERS.javaName(), StationTexts.elements(Values.words(values).size()));
    }
}
