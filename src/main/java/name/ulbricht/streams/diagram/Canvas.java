package name.ulbricht.streams.diagram;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.diagram.Item.Caption;
import name.ulbricht.streams.diagram.Item.Element;
import name.ulbricht.streams.run.Token;
import name.ulbricht.streams.run.Track;

/// Collects the items of a picture and knows the sizes of texts and elements.
final class Canvas {

    static final double MARGIN = 24;
    static final double GAP = 6;
    static final double ELEMENT_HEIGHT = 28;
    static final double LINE_HEIGHT = 18;

    /// The widest element; a longer text is shortened.
    static final double MAX_ELEMENT_WIDTH = 120;

    private static final double ELEMENT_PADDING = 20;

    /// The number of different colors.
    private static final int HUES = 8;

    private final TextMeasure measure;
    private final Optional<Track> track;
    private final List<Item> items = new ArrayList<>();

    Canvas(final TextMeasure measure) {
        this(measure, Optional.empty());
    }

    Canvas(final TextMeasure measure, final Optional<Track> track) {
        this.measure = measure;
        this.track = track;
    }

    /// Returns the way of the tracked element.
    Optional<Track> track() {
        return this.track;
    }

    void add(final Item item) {
        this.items.add(item);
    }

    /// Finishes the picture. Its size includes all items.
    Diagram toDiagram() {
        final var width = this.items.stream().mapToDouble(item -> item.box().right()).max().orElse(0);
        final var height = this.items.stream().mapToDouble(item -> item.box().bottom()).max().orElse(0);
        return new Diagram(width + MARGIN, height + MARGIN, this.items);
    }

    double width(final String text, final TextStyle style) {
        // one more, so that rounding never cuts off a text
        return Math.ceil(this.measure.width(text, style)) + 1;
    }

    /// Shortens a text until it fits a width.
    String fit(final String text, final TextStyle style, final double maxWidth) {
        if (width(text, style) <= maxWidth) {
            return text;
        }
        var fitting = 0;
        var tooLong = text.length();
        while (tooLong - fitting > 1) {
            final var middle = (fitting + tooLong) / 2;
            if (width(ValueTexts.shorten(text, middle), style) <= maxWidth) {
                fitting = middle;
            } else {
                tooLong = middle;
            }
        }
        return fitting == 0 ? "…" : ValueTexts.shorten(text, fitting);
    }

    double elementWidth(final Object value) {
        return Math.clamp(width(ValueTexts.shortText(value), TextStyle.STRONG) + ELEMENT_PADDING, ELEMENT_HEIGHT,
                MAX_ELEMENT_WIDTH);
    }

    double elementWidth(final Token token) {
        return elementWidth(token.value());
    }

    /// Makes an element at a place.
    Element element(final Token token, final double x, final double y, final Element.Look look,
            final OptionalInt hue, final boolean current, final Optional<Box> start) {
        final var width = elementWidth(token);
        return new Element(new Box(x, y, width, ELEMENT_HEIGHT), OptionalInt.of(token.id()),
                fit(ValueTexts.shortText(token.value()), TextStyle.STRONG, width - ELEMENT_PADDING + 2),
                ValueTexts.text(token.value(), 1000), look, hue, current,
                this.track.map(way -> way.tokens().contains(token.id()) ? Element.Tracking.RELATED
                        : Element.Tracking.UNRELATED).orElse(Element.Tracking.NONE), start);
    }

    /// Returns the color of an element: that of the element of the source it was made from.
    static OptionalInt hueOf(final Token token) {
        return token.origins().size() == 1 ? OptionalInt.of(token.origins().getFirst() % HUES) : OptionalInt.empty();
    }

    /// Adds a text that starts at a place and returns its box.
    Box caption(final String text, final TextStyle style, final double x, final double y, final boolean muted) {
        final var box = new Box(x, y, width(text, style), LINE_HEIGHT);
        add(new Caption(box, text, style, Caption.Alignment.LEFT, muted));
        return box;
    }

    /// Adds a text in the middle of a line, shortened if it does not fit.
    void centered(final String text, final TextStyle style, final double x, final double y, final double width,
            final boolean muted) {
        add(new Caption(new Box(x, y, width, LINE_HEIGHT), fit(text, style, width), style, Caption.Alignment.CENTER,
                muted));
    }

    /// Returns the text for elements that are not shown.
    static String more(final int count) {
        return Messages.format("diagram.more", String.valueOf(count));
    }
}
