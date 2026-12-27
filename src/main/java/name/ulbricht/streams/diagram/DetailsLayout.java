package name.ulbricht.streams.diagram;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.diagram.Item.Element;
import name.ulbricht.streams.diagram.Item.Panel;
import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Downstream;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.run.Recording;
import name.ulbricht.streams.run.Snapshot;
import name.ulbricht.streams.run.Step;
import name.ulbricht.streams.run.Terminals;
import name.ulbricht.streams.run.Token;

/// Shows below the chain what happens in one station: which elements become which, or how a collector branches.
final class DetailsLayout {

    private static final int MAX_ROWS = 5;
    private static final int MAX_ELEMENTS = 4;
    private static final double PADDING = 16;
    private static final double ROW_HEIGHT = Canvas.ELEMENT_HEIGHT + 6;
    private static final double RESULT_HEIGHT = 2 * Canvas.LINE_HEIGHT + 4;
    private static final double ARROW = 40;
    private static final double MAX_TEXT_WIDTH = 170;
    private static final double MIN_TEXT_WIDTH = 60;

    /// The distance between two groups.
    private static final double GROUP_GAP = 6;

    /// Elements that belong together.
    ///
    /// @param inputs  the elements that arrived
    /// @param outputs what was made of them
    /// @param open    whether the station still waits for more
    private record Row(List<Token> inputs, List<Token> outputs, boolean open) {
    }

    private final Recording recording;
    private final int station;
    private final Canvas canvas;
    private final Map<Integer, Token> tokens = new HashMap<>();

    DetailsLayout(final Recording recording, final int station, final Canvas canvas) {
        this.recording = recording;
        this.station = station;
        this.canvas = canvas;
        recording.steps().stream().flatMap(step -> step.token().stream())
                .forEach(token -> this.tokens.put(token.id(), token));
    }

    /// Returns the station to show: the selected one, or the first where one element does not simply become one other.
    static OptionalInt stationFor(final Pipeline pipeline, final OptionalInt selected) {
        final var stations = pipeline.stations();
        if (selected.isPresent() && selected.getAsInt() < stations.size()
                && (stations.get(selected.getAsInt()).operation().isTransforming()
                || isBranching(stations.get(selected.getAsInt()).operation()))) {
            return selected;
        }
        return IntStream.range(0, stations.size()).filter(index -> {
            final var operation = stations.get(index).operation();
            return isBranching(operation) || operation.isTransforming() && !isMap(operation);
        }).findFirst();
    }

    /// Tells whether an operation makes exactly one element of every other.
    private static boolean isMap(final Operation operation) {
        return operation == Operation.MAP || operation == Operation.MAP_TO_INT || operation == Operation.MAP_TO_OBJ;
    }

    /// Tells whether an operation distributes the elements to several containers.
    static boolean isBranching(final Operation operation) {
        return switch (operation) {
            case GROUPING_BY, PARTITIONING_BY, TO_MAP, TEEING -> true;
            default -> false;
        };
    }

    /// Draws the details.
    ///
    /// @param count    the number of steps that have been done
    /// @param snapshot the state after them
    /// @param centerX  the center of the station
    /// @param chain    the lower edge of the chain
    void draw(final int count, final Snapshot snapshot, final double centerX, final double chain) {
        final var top = chain + Canvas.MARGIN;
        this.canvas.add(new Item.Connection(centerX, chain, centerX, top, false, false));
        final var current = count == 0 ? OptionalInt.empty() : this.recording.steps().get(count - 1).token().stream()
                .mapToInt(Token::id).findFirst();
        final var operation = this.recording.pipeline().stations().get(this.station).operation();
        if (isBranching(operation)) {
            drawGroups(snapshot, centerX, top, current);
        } else {
            drawRows(count, snapshot, centerX, top, current);
        }
    }

    private String title() {
        final var shown = this.recording.pipeline().stations().get(this.station);
        final var operation = shown.operation();
        final var key = switch (operation) {
            case FLAT_MAP, MAP_MULTI -> "diagram.details.flat";
            case WINDOW_FIXED, WINDOW_SLIDING -> "diagram.details.window";
            case SCAN, FOLD -> "diagram.details.combine";
            case MAP, MAP_TO_INT, MAP_TO_OBJ, MAP_CONCURRENT -> "diagram.details.map";
            case TEEING -> "diagram.details.teeing";
            default -> "diagram.details.group";
        };
        return operation.javaName() + ": " + StationTexts.insideGroup(shown)
                .map(inside -> Messages.format("diagram.details.inside", inside))
                .orElseGet(() -> Messages.format(key));
    }

    /// Adds the area for the details below the station; it does not start left of the picture.
    private Box panel(final double centerX, final double top, final double contentWidth, final double contentHeight) {
        final var title = title();
        final var width = Math.max(contentWidth, this.canvas.width(title, TextStyle.STRONG)) + 2 * PADDING;
        final var box = new Box(Math.max(Canvas.MARGIN, centerX - width / 2), top, width,
                PADDING + Canvas.LINE_HEIGHT + Canvas.GAP + contentHeight + PADDING);
        this.canvas.add(new Panel(box, Panel.Kind.DETAILS, OptionalInt.empty()));
        this.canvas.caption(title, TextStyle.STRONG, box.x() + PADDING, top + PADDING, false);
        return new Box(box.x() + PADDING, top + PADDING + Canvas.LINE_HEIGHT + Canvas.GAP, width - 2 * PADDING,
                contentHeight);
    }

    private void drawRows(final int count, final Snapshot snapshot, final double centerX, final double top,
            final OptionalInt current) {
        final var all = rows(this.recording.steps(), List.of());
        final var inputWidth = Math.max(widest(all.stream().map(Row::inputs).toList()),
                widestPart(this.recording.steps().stream().filter(step -> step.kind() == Step.Kind.HOLD
                        && step.station() == this.station).map(step -> step.token().orElseThrow()).toList()));
        final var outputWidth = Math.max(
                // they arrive one after the other, so that others are visible in between
                all.stream().mapToDouble(row -> widestPart(row.outputs())).max().orElse(0), Math.max(
                this.canvas.width(Messages.format("diagram.nothing"), TextStyle.SMALL),
                this.canvas.width(Messages.format("diagram.open"), TextStyle.SMALL)));
        final var slots = Math.min(MAX_ROWS, all.size() + 1);
        final var more = all.size() + 1 > MAX_ROWS ? Canvas.LINE_HEIGHT : 0;
        final var area = panel(centerX, top, inputWidth + ARROW + 2 * Canvas.GAP + outputWidth,
                slots * ROW_HEIGHT + more);

        final var rows = rows(this.recording.steps().subList(0, count), snapshot.stations().get(this.station).held());
        final var visible = rows.subList(Math.max(0, rows.size() - slots), rows.size());
        var y = area.y();
        for (final var row : visible) {
            drawElements(row.inputs(), area.x() + inputWidth - widthOf(row.inputs()), y, current);
            final var middle = y + Canvas.ELEMENT_HEIGHT / 2;
            final var arrow = area.x() + inputWidth + Canvas.GAP;
            this.canvas.add(new Item.Connection(arrow, middle, arrow + ARROW, middle, false, true));
            final var outputs = arrow + ARROW + Canvas.GAP;
            if (row.outputs().isEmpty()) {
                this.canvas.caption(Messages.format(row.open() ? "diagram.open" : "diagram.nothing"),
                        TextStyle.SMALL, outputs, middle - Canvas.LINE_HEIGHT / 2, true);
            } else {
                drawElements(row.outputs(), outputs, y, current);
            }
            y += ROW_HEIGHT;
        }
        if (rows.size() > visible.size()) {
            this.canvas.centered(Canvas.more(rows.size() - visible.size()), TextStyle.SMALL, area.x(), y, area.width(),
                    true);
        }
    }

    /// Finds out which elements became which.
    private List<Row> rows(final List<Step> steps, final List<Token> held) {
        final var rows = new ArrayList<Row>();
        for (final var step : steps) {
            if (step.station() != this.station) {
                continue;
            }
            if (step.kind() == Step.Kind.DROP) {
                rows.add(new Row(List.of(step.token().orElseThrow()), List.of(), false));
            } else if (step.kind() == Step.Kind.EMIT) {
                final var output = step.token().orElseThrow();
                // the first state of scan and fold never moves through the pipeline
                final var inputs = output.inputs().stream().filter(this.tokens::containsKey).map(this.tokens::get)
                        .toList();
                if (!rows.isEmpty() && inputs.size() == 1 && isSame(rows.getLast().inputs(), inputs)) {
                    rows.getLast().outputs().add(output);
                } else {
                    rows.add(new Row(inputs, new ArrayList<>(List.of(output)), false));
                }
            }
        }
        if (!held.isEmpty()) {
            rows.add(new Row(held, List.of(), true));
        }
        return rows;
    }

    private static boolean isSame(final List<Token> some, final List<Token> others) {
        return some.stream().map(Token::id).toList().equals(others.stream().map(Token::id).toList());
    }

    private void drawGroups(final Snapshot snapshot, final double centerX, final double top,
            final OptionalInt current) {
        final var terminal = this.recording.pipeline().stations().get(this.station);
        final var everything = Terminals.groups(terminal, Snapshot.of(this.recording, this.recording.steps().size())
                .collected());
        final var keyWidth = everything.stream()
                .mapToDouble(group -> this.canvas.width(key(group), TextStyle.STRONG)).max().orElse(0);
        final var elementsWidth = everything.stream().mapToDouble(group -> widestPart(group.tokens())).max()
                .orElse(0);
        final var textWidth = Math.clamp(everything.stream().mapToDouble(group ->
                this.canvas.width(ValueTexts.shortText(group.result()), TextStyle.BODY)).max().orElse(0),
                MIN_TEXT_WIDTH, MAX_TEXT_WIDTH);
        final var groupWidth = keyWidth + elementsWidth + textWidth + 2 * PADDING + 2 * Canvas.GAP;
        final var slots = Math.clamp(everything.size(), 1, MAX_ROWS);
        final var hidden = everything.size() > MAX_ROWS ? Canvas.LINE_HEIGHT : 0;
        final var type = Analysis.of(this.recording.pipeline()).resultType(this.recording.pipeline()).orElse("");
        final var resultWidth = Math.clamp(this.canvas.width(type, TextStyle.CODE), 80, MAX_TEXT_WIDTH) + 2 * PADDING;
        final var area = panel(centerX, top, ARROW + groupWidth + ARROW + resultWidth, slots * (ROW_HEIGHT + GROUP_GAP)
                + hidden);

        final var groups = Terminals.groups(terminal, snapshot.collected());
        final var active = groups.stream().filter(group -> current.isPresent() && group.tokens().stream()
                .anyMatch(token -> token.id() == current.getAsInt())).findFirst();
        final var first = Math.clamp(active.map(groups::indexOf).orElse(groups.size()) - MAX_ROWS / 2, 0,
                Math.max(0, groups.size() - MAX_ROWS));
        final var visible = groups.subList(first, Math.min(groups.size(), first + MAX_ROWS));
        final var middle = area.y() + slots * (ROW_HEIGHT + GROUP_GAP) / 2;
        final var left = area.x() + ARROW;
        var y = area.y();
        for (final var group : visible) {
            final var box = new Box(left, y, groupWidth, ROW_HEIGHT);
            this.canvas.add(new Item.Connection(area.x(), middle, left, box.centerY(), true, false));
            this.canvas.add(new Item.Connection(box.right(), box.centerY(), box.right() + ARROW, middle, true, false));
            this.canvas.add(new Panel(box, active.filter(group::equals).isPresent() || active.isPresent()
                    && terminal.operation() == Operation.TEEING ? Panel.Kind.ACTIVE : Panel.Kind.GROUP,
                    OptionalInt.empty()));
            final var text = box.centerY() - Canvas.LINE_HEIGHT / 2;
            this.canvas.caption(key(group), TextStyle.STRONG, left + PADDING, text, false);
            final var elements = left + PADDING + keyWidth + Canvas.GAP;
            drawElements(group.tokens(), elements, box.centerY() - Canvas.ELEMENT_HEIGHT / 2, current);
            this.canvas.caption(this.canvas.fit(ValueTexts.shortText(group.result()), TextStyle.BODY, textWidth),
                    TextStyle.BODY, elements + elementsWidth + Canvas.GAP, text, false);
            y += ROW_HEIGHT + GROUP_GAP;
        }
        if (groups.size() > visible.size()) {
            this.canvas.centered(Canvas.more(groups.size() - visible.size()), TextStyle.SMALL, left, y, groupWidth,
                    true);
        }
        drawResult(new Box(left + groupWidth + ARROW, middle - RESULT_HEIGHT / 2, resultWidth, RESULT_HEIGHT), type,
                groups.size());
    }

    private void drawResult(final Box box, final String type, final int groups) {
        this.canvas.add(new Panel(box, Panel.Kind.RESULT, OptionalInt.empty()));
        this.canvas.centered(type, TextStyle.CODE, box.x() + 4, box.y() + 2, box.width() - 8, false);
        this.canvas.centered(Messages.format("diagram.groups", String.valueOf(groups)), TextStyle.SMALL, box.x() + 4,
                box.y() + 2 + Canvas.LINE_HEIGHT, box.width() - 8, true);
    }

    private String key(final Terminals.Group group) {
        final var text = group.key() instanceof final Downstream downstream
                ? Messages.format("downstream." + downstream.id()) : ValueTexts.shortText(group.key());
        return this.canvas.fit(text, TextStyle.STRONG, Canvas.MAX_ELEMENT_WIDTH);
    }

    /// Draws the last elements of a list, with the number of those before them.
    private void drawElements(final List<Token> elements, final double x, final double y, final OptionalInt current) {
        var left = x;
        final var hidden = elements.size() - MAX_ELEMENTS;
        if (hidden > 0) {
            left = this.canvas.caption(Canvas.more(hidden), TextStyle.SMALL, left,
                    y + (Canvas.ELEMENT_HEIGHT - Canvas.LINE_HEIGHT) / 2, true).right() + Canvas.GAP;
        }
        for (final var token : last(elements)) {
            final var element = this.canvas.element(token, left, y, Element.Look.PRESENT, Canvas.hueOf(token),
                    current.isPresent() && current.getAsInt() == token.id(), Optional.empty());
            this.canvas.add(element);
            left = element.box().right() + Canvas.GAP;
        }
    }

    private double widthOf(final List<Token> elements) {
        final var hidden = elements.size() - MAX_ELEMENTS;
        return (hidden > 0 ? this.canvas.width(Canvas.more(hidden), TextStyle.SMALL) + Canvas.GAP : 0)
                + last(elements).stream().mapToDouble(token -> this.canvas.elementWidth(token) + Canvas.GAP).sum();
    }

    private double widest(final List<List<Token>> lists) {
        return lists.stream().mapToDouble(this::widthOf).max().orElse(0);
    }

    /// Returns the width that is enough for any selection of some elements.
    private double widestPart(final List<Token> elements) {
        final var widest = elements.stream().mapToDouble(this.canvas::elementWidth).boxed()
                .sorted((a, b) -> Double.compare(b, a)).limit(MAX_ELEMENTS)
                .mapToDouble(width -> width + Canvas.GAP).sum();
        return widest + (elements.size() > MAX_ELEMENTS
                ? this.canvas.width(Canvas.more(elements.size()), TextStyle.SMALL) + Canvas.GAP : 0);
    }

    private static List<Token> last(final List<Token> elements) {
        return elements.subList(Math.max(0, elements.size() - MAX_ELEMENTS), elements.size());
    }
}
