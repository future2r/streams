package name.ulbricht.streams.diagram;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;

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

    /// Returns the width of the widest of some texts.
    double widest(final TextStyle style, final Stream<String> texts) {
        return texts.mapToDouble(text -> width(text, style)).max().orElse(0);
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

    /// Makes an element at a place where it does not move.
    Element element(final Token token, final double x, final double y, final ElementStyle style) {
        final var width = elementWidth(token);
        return new Element(new Box(x, y, width, ELEMENT_HEIGHT), OptionalInt.of(token.id()),
                fit(ValueTexts.shortText(token.value()), TextStyle.STRONG, width - ELEMENT_PADDING + 2),
                ValueTexts.text(token.value(), 1000), style.look(), style.hue(), style.current(), trackingOf(token),
                Optional.empty());
    }

    private Element.Tracking trackingOf(final Token token) {
        if (this.track.isEmpty()) {
            return Element.Tracking.NONE;
        }
        return this.track.get().tokens().contains(token.id()) ? Element.Tracking.RELATED : Element.Tracking.UNRELATED;
    }

    /// Adds a text that starts at a place and returns its box.
    Box caption(final StyledText text, final double x, final double y) {
        final var box = new Box(x, y, width(text.text(), text.style()), LINE_HEIGHT);
        add(new Caption(box, text.text(), text.style(), Caption.Alignment.LEFT, text.muted()));
        return box;
    }

    /// Adds a text in the middle of a line, shortened if it does not fit.
    void centered(final StyledText text, final double x, final double y, final double width) {
        add(new Caption(new Box(x, y, width, LINE_HEIGHT), fit(text.text(), text.style(), width), text.style(),
                Caption.Alignment.CENTER, text.muted()));
    }

    /// Returns the text for elements that are not shown.
    static String more(final int count) {
        return Messages.format("diagram.more", String.valueOf(count));
    }
}
