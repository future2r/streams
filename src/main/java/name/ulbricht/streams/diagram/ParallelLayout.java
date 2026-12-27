package name.ulbricht.streams.diagram;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.diagram.Item.Element;
import name.ulbricht.streams.diagram.Item.Panel;
import name.ulbricht.streams.model.Values;
import name.ulbricht.streams.run.Recording;
import name.ulbricht.streams.run.SourcePart;
import name.ulbricht.streams.run.Step;
import name.ulbricht.streams.run.Terminals;
import name.ulbricht.streams.run.Token;

/// Shows below the chain of a parallel stream how the source is split into blocks, which thread processes them and how
/// their results are combined.
final class ParallelLayout {

    private static final int MAX_ELEMENTS = 4;
    private static final double ROW_HEIGHT = 34;
    private static final double NODE_HEIGHT = 24;
    private static final double BRANCH = 22;
    private static final double PADDING = 10;
    private static final double MIN_RESULT_WIDTH = 44;
    private static final double MAX_RESULT_WIDTH = 110;

    /// Stands for an endless source, which is not split.
    private static final SourcePart WHOLE = new SourcePart(0, Step.NO_PART, 0, Values.MAX_COUNT);

    /// A partial result or the combination of two.
    ///
    /// @param first  the first part of a combination
    /// @param second the second part of a combination
    /// @param id     the number of the partial result
    /// @param step   the index of the step that makes a combination; -1 for a partial result of a single thread
    private record Result(Optional<Result> first, Optional<Result> second, int id, int step) {

        boolean isSingle() {
            return this.first.isEmpty();
        }

        int height() {
            return isSingle() ? 0 : 1 + Math.max(this.first.get().height(), this.second.orElseThrow().height());
        }
    }

    private final Recording recording;
    private final Canvas measure;
    private final List<Result> results;
    private final double elementsWidth;
    private final double arrivedWidth;
    private final double nodeWidth;
    private final double stateWidth;
    private final double resultWidth;

    ParallelLayout(final Recording recording, final Canvas measure) {
        this.recording = recording;
        this.measure = measure;
        this.results = findResults(recording.steps());
        final var arrived = recording.steps().stream().filter(step -> step.kind() == Step.Kind.CONSUME)
                .map(step -> step.token().orElseThrow()).toList();
        final var blocks = blocksOf(recording);
        final var mostElements = blocks.stream().mapToInt(part -> part.to() - part.from()).max().orElse(0);
        final var mostArrived = blocks.stream().mapToInt(part -> (int) arrived.stream()
                .filter(token -> isFrom(token, part)).count()).max().orElse(0);
        final var elements = new ArrayList<>(recording.source());
        recording.steps().stream().filter(step -> step.kind() == Step.Kind.EMIT && step.station() == 0)
                .forEach(step -> elements.add(step.token().orElseThrow()));
        this.elementsWidth = widest(elements, mostElements);
        this.arrivedWidth = widest(arrived, mostArrived);
        this.nodeWidth = measure.widest(TextStyle.STRONG, recording.parts().stream().map(ParallelLayout::range))
                + 2 * PADDING;
        final var most = String.valueOf(mostElements);
        this.stateWidth = measure.widest(TextStyle.SMALL, Stream.of(Messages.format("diagram.block.waiting"),
                Messages.format("diagram.block.supplied", most, most),
                Messages.format("diagram.suppliedEndless", most))) + Canvas.GAP;
        final var tokens = arrivedAt(recording.steps());
        final var widestResult = this.results.stream().mapToDouble(result -> widestResult(result, tokens)).max()
                .orElse(0);
        this.resultWidth = Math.clamp(Math.max(measure.width(Messages.format("diagram.open"), TextStyle.STRONG),
                widestResult) + PADDING, MIN_RESULT_WIDTH, MAX_RESULT_WIDTH);
    }

    /// Returns the width for the elements of a block.
    ///
    /// @param tokens all elements that can be in one
    /// @param most   the largest number of elements in a block
    private double widest(final List<Token> tokens, final int most) {
        return tokens.stream().mapToDouble(this.measure::elementWidth).boxed().sorted(Comparator.reverseOrder())
                .limit(Math.min(most, MAX_ELEMENTS)).mapToDouble(width -> width + Canvas.GAP).sum()
                + (most > MAX_ELEMENTS ? this.measure.width(Canvas.more(most), TextStyle.SMALL) + Canvas.GAP : 0);
    }

    private double widestResult(final Result result, final Map<Integer, List<Token>> tokens) {
        final var width = this.measure.width(ValueTexts.shortText(resultOf(elementsOf(result, tokens))),
                TextStyle.STRONG);
        if (result.isSingle()) {
            return width;
        }
        return Math.max(width, Math.max(widestResult(result.first().orElseThrow(), tokens),
                widestResult(result.second().orElseThrow(), tokens)));
    }

    /// Returns the parts of the source that are not split again.
    private static List<SourcePart> blocksOf(final Recording recording) {
        final var parts = recording.parts();
        if (parts.isEmpty()) {
            return List.of(WHOLE);
        }
        return parts.stream().filter(part -> parts.stream().noneMatch(other -> other.parent() == part.id())).toList();
    }

    private static boolean isFrom(final Token token, final SourcePart part) {
        return !token.origins().isEmpty() && token.origins().getFirst() >= part.from()
                && token.origins().getFirst() < part.to();
    }

    /// Returns the elements of every partial result.
    private static Map<Integer, List<Token>> arrivedAt(final List<Step> steps) {
        final var tokens = new HashMap<Integer, List<Token>>();
        steps.stream().filter(step -> step.kind() == Step.Kind.CONSUME).forEach(step ->
                tokens.computeIfAbsent(step.part(), _ -> new ArrayList<>()).add(step.token().orElseThrow()));
        return tokens;
    }

    private static List<Token> elementsOf(final Result result, final Map<Integer, List<Token>> tokens) {
        if (result.isSingle()) {
            return tokens.getOrDefault(result.id(), List.of());
        }
        final var elements = new ArrayList<>(elementsOf(result.first().orElseThrow(), tokens));
        elements.addAll(elementsOf(result.second().orElseThrow(), tokens));
        return elements;
    }

    private Object resultOf(final List<Token> elements) {
        try {
            return Terminals.evaluatePart(this.recording.pipeline(),
                    elements.stream().map(Token::value).toList()).orElse("");
        } catch (final IllegalStateException e) {
            // such as a duplicate key, which ends the run
            return e.getMessage();
        }
    }

    /// Builds the tree of the partial results from the steps that combine them.
    private static List<Result> findResults(final List<Step> steps) {
        final var results = new HashMap<Integer, Result>();
        final var order = new ArrayList<Integer>();
        for (var i = 0; i < steps.size(); i++) {
            final var step = steps.get(i);
            if (step.kind() == Step.Kind.CONSUME && step.part() != Step.NO_PART && !results.containsKey(step.part())) {
                results.put(step.part(), single(step.part()));
                order.add(step.part());
            } else if (step.kind() == Step.Kind.COMBINE) {
                final var first = results.getOrDefault(step.part(), single(step.part()));
                final var second = results.getOrDefault(step.other(), single(step.other()));
                if (!order.contains(step.part())) {
                    order.add(step.part());
                }
                order.remove(Integer.valueOf(step.other()));
                results.remove(step.other());
                results.put(step.part(), new Result(Optional.of(first), Optional.of(second), step.part(), i));
            }
        }
        // several only if the run did not come to its end
        return order.stream().map(results::get).toList();
    }

    private static Result single(final int id) {
        return new Result(Optional.empty(), Optional.empty(), id, -1);
    }

    void draw(final Canvas canvas, final int count, final double chain) {
        final var steps = this.recording.steps().subList(0, count);
        final var top = chain + Canvas.MARGIN;
        final var legend = drawLegend(canvas, top);
        final var tree = new SourceTree();
        final var headings = legend + Canvas.GAP;
        final var first = headings + Canvas.LINE_HEIGHT + Canvas.GAP;
        final var blocks = Canvas.MARGIN + tree.depth() * (this.nodeWidth + BRANCH);
        final var blockWidth = 2 * PADDING + this.elementsWidth + this.stateWidth + Canvas.GAP + this.arrivedWidth;
        if (tree.depth() > 0) {
            // the heading may be wider than the tree
            final var width = blocks - Canvas.MARGIN - Canvas.GAP;
            canvas.add(new Item.Caption(new Box(Canvas.MARGIN, headings, width, Canvas.LINE_HEIGHT),
                    canvas.fit(Messages.format("diagram.split"), TextStyle.SMALL, width), TextStyle.SMALL,
                    Item.Caption.Alignment.LEFT, true));
        }
        canvas.centered(StyledText.muted(Messages.format("diagram.blocks"), TextStyle.SMALL), blocks, headings,
                blockWidth);
        tree.draw(canvas, steps, new Box(blocks, first, blockWidth, ROW_HEIGHT));
        drawResults(canvas, steps, headings, first, blocks + blockWidth + BRANCH);
    }

    private static Optional<Step> last(final List<Step> steps) {
        return steps.isEmpty() ? Optional.empty() : Optional.of(steps.getLast());
    }

    /// Returns how to draw something that is finished at some time.
    ///
    /// @param active whether the current step is about it
    /// @param done   whether it is finished
    private static Panel.Kind kindOf(final boolean active, final boolean done) {
        if (active) {
            return Panel.Kind.ACTIVE;
        }
        return done ? Panel.Kind.RESULT : Panel.Kind.OPEN;
    }

    private double drawLegend(final Canvas canvas, final double top) {
        final var lanes = this.recording.steps().stream().mapToInt(Step::lane).max().orElse(0) + 1;
        var left = Canvas.MARGIN;
        for (var lane = 0; lane < lanes; lane++) {
            final var text = Messages.format("diagram.thread", String.valueOf(lane + 1));
            final var width = canvas.width(text, TextStyle.STRONG) + 2 * PADDING;
            final var box = new Box(left, top, width, Canvas.ELEMENT_HEIGHT);
            canvas.add(new Element(box, OptionalInt.empty(), text, text, Element.Look.PRESENT,
                    OptionalInt.of(lane), false, Element.Tracking.NONE, Optional.empty()));
            left = box.right() + Canvas.GAP;
        }
        return top + Canvas.ELEMENT_HEIGHT;
    }

    private static String range(final SourcePart part) {
        return part.to() - part.from() == 1 ? String.valueOf(part.to()) : part.from() + 1 + "–" + part.to();
    }

    private void drawResults(final Canvas canvas, final List<Step> steps, final double headings, final double top,
            final double left) {
        if (this.results.isEmpty()) {
            return;
        }
        final var columns = this.results.stream().mapToInt(Result::height).max().orElse(0) + 1;
        final var width = columns * (this.resultWidth + BRANCH) - BRANCH;
        final var heading = Messages.format("diagram.combine");
        // nothing follows on the right, so the heading may be wider than the tree
        canvas.centered(StyledText.muted(heading, TextStyle.SMALL), left, headings,
                Math.max(width, canvas.width(heading, TextStyle.SMALL)));
        final var painter = new ResultPainter(canvas, steps, top, left);
        this.results.forEach(result -> painter.draw(result, false));
    }

    /// Draws the partial results; every result of a single thread gets the next row.
    private final class ResultPainter {

        private final Canvas canvas;
        private final Map<Integer, List<Token>> tokens;
        private final int count;
        private final Optional<Step> current;
        private final double top;
        private final double left;
        private int rows;

        ResultPainter(final Canvas canvas, final List<Step> steps, final double top, final double left) {
            this.canvas = canvas;
            this.tokens = arrivedAt(steps);
            this.count = steps.size();
            this.current = last(steps);
            this.top = top;
            this.left = left;
        }

        /// Draws a result and everything it was made from.
        ///
        /// @param result the result
        /// @param used   whether it has become a part of another one, which can also happen without any elements
        /// @return the place of the result
        Box draw(final Result result, final boolean used) {
            return result.isSingle() ? drawSingle(result, used) : drawCombination(result);
        }

        private Box drawSingle(final Result result, final boolean used) {
            final var box = new Box(this.left, this.top + this.rows * ROW_HEIGHT + (ROW_HEIGHT - NODE_HEIGHT) / 2,
                    ParallelLayout.this.resultWidth, NODE_HEIGHT);
            this.rows++;
            final var active = this.current.filter(step -> step.kind() == Step.Kind.CONSUME
                    && step.part() == result.id()).isPresent();
            drawNode(result, box, active, used || !elementsOf(result, this.tokens).isEmpty());
            return box;
        }

        private Box drawCombination(final Result result) {
            final var width = ParallelLayout.this.resultWidth;
            final var x = this.left + result.height() * (width + BRANCH);
            final var combined = result.step() < this.count;
            final var first = draw(result.first().orElseThrow(), combined);
            final var second = draw(result.second().orElseThrow(), combined);
            final var box = new Box(x, (first.y() + second.y()) / 2, width, NODE_HEIGHT);
            this.canvas.add(Item.Connection.curve(first.right(), first.centerY(), x, box.centerY()));
            this.canvas.add(Item.Connection.curve(second.right(), second.centerY(), x, box.centerY()));
            drawNode(result, box, result.step() == this.count - 1, combined);
            return box;
        }

        private void drawNode(final Result result, final Box box, final boolean active, final boolean done) {
            this.canvas.add(new Panel(box, kindOf(active, done), OptionalInt.empty()));
            final var text = done ? ValueTexts.shortText(resultOf(elementsOf(result, this.tokens)))
                    : Messages.format("diagram.open");
            this.canvas.centered(new StyledText(text, TextStyle.STRONG, !done), box.x() + 4,
                    box.centerY() - Canvas.LINE_HEIGHT / 2, box.width() - 8);
        }
    }

    /// The parts of the source.
    private final class SourceTree {

        private final Map<Integer, List<SourcePart>> children = new HashMap<>();
        private final SourcePart root;
        private int rows;

        SourceTree() {
            final var parts = ParallelLayout.this.recording.parts();
            this.root = parts.isEmpty() ? WHOLE : parts.getFirst();
            parts.stream().skip(1).forEach(part ->
                    this.children.computeIfAbsent(part.parent(), _ -> new ArrayList<>()).add(part));
        }

        int depth() {
            return depth(this.root);
        }

        private int depth(final SourcePart part) {
            return this.children.getOrDefault(part.id(), List.of()).stream().mapToInt(child -> 1 + depth(child))
                    .max().orElse(0);
        }

        /// Draws the tree.
        ///
        /// @param canvas   takes the items
        /// @param steps    the steps that have been done
        /// @param firstRow the row of the first block; the others follow below it
        void draw(final Canvas canvas, final List<Step> steps, final Box firstRow) {
            draw(this.root, 0, new Painter(canvas, steps, firstRow));
        }

        /// What all parts of the tree need to be drawn.
        private record Painter(Canvas canvas, List<Step> steps, Box firstRow) {

            Optional<Step> current() {
                return last(this.steps);
            }
        }

        private Box draw(final SourcePart part, final int depth, final Painter painter) {
            final var halves = this.children.getOrDefault(part.id(), List.of());
            if (halves.isEmpty()) {
                final var first = painter.firstRow();
                final var box = new Box(first.x(), first.y() + this.rows * ROW_HEIGHT + 2, first.width(),
                        ROW_HEIGHT - 4);
                this.rows++;
                drawBlock(part, box, painter);
                return box;
            }
            final var x = Canvas.MARGIN + depth * (ParallelLayout.this.nodeWidth + BRANCH);
            final var places = halves.stream().map(half -> draw(half, depth + 1, painter)).toList();
            final var center = (places.getFirst().centerY() + places.getLast().centerY()) / 2;
            final var box = new Box(x, center - NODE_HEIGHT / 2, ParallelLayout.this.nodeWidth, NODE_HEIGHT);
            places.forEach(place -> painter.canvas().add(Item.Connection.curve(box.right(), center, place.x(),
                    place.centerY())));
            final var active = painter.current().filter(step -> isSplitOf(step, part)).isPresent();
            final var split = painter.steps().stream().anyMatch(step -> isSplitOf(step, part));
            painter.canvas().add(new Panel(box, kindOf(active, split), OptionalInt.empty()));
            painter.canvas().centered(new StyledText(range(part), TextStyle.STRONG, !split), x + 2,
                    center - Canvas.LINE_HEIGHT / 2, ParallelLayout.this.nodeWidth - 4);
            return box;
        }

        private static boolean isSplitOf(final Step step, final SourcePart part) {
            return step.kind() == Step.Kind.SPLIT && step.part() == part.id();
        }

        /// Draws the elements of a block, how many of them are supplied, and those that arrived at the end.
        private void drawBlock(final SourcePart part, final Box box, final Painter painter) {
            final var supplied = painter.steps().stream().filter(step -> step.kind() == Step.Kind.EMIT
                    && step.station() == 0 && isFrom(step, part)).toList();
            final var active = painter.current().filter(step -> isFrom(step, part)).isPresent();
            final var started = supplied.isEmpty() ? Panel.Kind.OPEN : Panel.Kind.GROUP;
            final var lane = supplied.isEmpty() ? OptionalInt.empty() : OptionalInt.of(supplied.getLast().lane());
            painter.canvas().add(new Panel(box, active ? Panel.Kind.ACTIVE : started, lane));

            final var elementsLeft = box.x() + PADDING;
            final var stateLeft = elementsLeft + ParallelLayout.this.elementsWidth;
            final var arrivedLeft = stateLeft + ParallelLayout.this.stateWidth;
            final var top = box.centerY() - Canvas.ELEMENT_HEIGHT / 2;
            drawSupplied(part, supplied, painter, elementsLeft, top);
            painter.canvas().caption(StyledText.muted(stateOf(part, supplied.size()), TextStyle.SMALL), stateLeft,
                    box.centerY() - Canvas.LINE_HEIGHT / 2);
            drawArrived(part, painter, arrivedLeft, top);
        }

        private void drawSupplied(final SourcePart part, final List<Step> supplied, final Painter painter,
                final double x, final double y) {
            final var gone = supplied.stream().map(step -> step.token().orElseThrow()).toList();
            final var goneIds = gone.stream().map(Token::id).collect(Collectors.toSet());
            final var source = ParallelLayout.this.recording.source();
            final var elements = source.isEmpty() ? gone : source.subList(part.from(), part.to());
            final var first = Math.clamp(supplied.size() - MAX_ELEMENTS / 2, 0,
                    Math.max(0, elements.size() - MAX_ELEMENTS));
            drawElements(painter, elements, first, x, y, token -> new ElementStyle(
                    goneIds.contains(token.id()) ? Element.Look.GONE : Element.Look.PRESENT, OptionalInt.empty(),
                    isCurrent(token, painter)));
        }

        private String stateOf(final SourcePart part, final int supplied) {
            if (supplied == 0) {
                return Messages.format("diagram.block.waiting");
            }
            if (ParallelLayout.this.recording.source().isEmpty()) {
                return Messages.format("diagram.suppliedEndless", String.valueOf(supplied));
            }
            return Messages.format("diagram.block.supplied", String.valueOf(supplied),
                    String.valueOf(part.to() - part.from()));
        }

        /// Draws the last elements that arrived at the end, in the colors of their threads.
        private static void drawArrived(final SourcePart part, final Painter painter, final double x, final double y) {
            final var arrived = painter.steps().stream().filter(step -> step.kind() == Step.Kind.CONSUME
                    && isFrom(step, part)).toList();
            final var lanes = new HashMap<Integer, Integer>();
            arrived.forEach(step -> lanes.put(step.token().orElseThrow().id(), step.lane()));
            drawElements(painter, arrived.stream().map(step -> step.token().orElseThrow()).toList(),
                    Math.max(0, arrived.size() - MAX_ELEMENTS), x, y, token -> new ElementStyle(
                            Element.Look.PRESENT, OptionalInt.of(lanes.get(token.id())), isCurrent(token, painter)));
        }

        private static boolean isCurrent(final Token token, final Painter painter) {
            return painter.current().flatMap(Step::token).filter(moved -> moved.id() == token.id()).isPresent();
        }

        private static boolean isFrom(final Step step, final SourcePart part) {
            return step.token().filter(token -> ParallelLayout.isFrom(token, part)).isPresent();
        }

        /// Draws some elements side by side, beginning with one of them, and the number of those that are not shown.
        private static void drawElements(final Painter painter, final List<Token> elements, final int first,
                final double x, final double y, final Function<Token, ElementStyle> style) {
            final var visible = elements.subList(first, Math.min(elements.size(), first + MAX_ELEMENTS));
            var left = x;
            for (final var token : visible) {
                final var element = painter.canvas().element(token, left, y, style.apply(token));
                painter.canvas().add(element);
                left = element.box().right() + Canvas.GAP;
            }
            if (elements.size() > visible.size()) {
                final var more = Canvas.more(elements.size() - visible.size());
                painter.canvas().caption(StyledText.muted(more, TextStyle.SMALL), left,
                        y + (Canvas.ELEMENT_HEIGHT - Canvas.LINE_HEIGHT) / 2);
            }
        }
    }
}
