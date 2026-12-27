package name.ulbricht.streams.diagram;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.function.ToIntFunction;

import name.ulbricht.streams.diagram.Item.Element;
import name.ulbricht.streams.run.Token;

/// Arranges elements in rows below each other. If there are too many, only those around the most important one are
/// shown, and a line tells how many are missing.
final class ElementArea {

    private static final int MAX_ROWS = 3;

    private final Canvas canvas;
    private final double width;

    ElementArea(final Canvas canvas, final double width) {
        this.canvas = canvas;
        this.width = width;
    }

    /// Returns the height for some elements. It is never less for more elements, so that the height for all elements
    /// that can ever be here is enough for every step.
    double heightFor(final List<Token> tokens) {
        final var rows = rows(tokens).size();
        return rows == 0 ? 0 : Math.min(rows, MAX_ROWS) * (Canvas.ELEMENT_HEIGHT + Canvas.GAP)
                + (rows > MAX_ROWS ? Canvas.LINE_HEIGHT : 0);
    }

    /// Draws the elements in the middle of the area.
    ///
    /// @param tokens    the elements
    /// @param important the index of the element that has to be visible
    /// @param look      returns how to draw an element
    /// @param current   the id of the element of the current step
    void draw(final List<Token> tokens, final int important, final double x, final double y,
            final Function<Token, Element.Look> look, final OptionalInt current) {
        final var rows = rows(tokens);
        final var first = Math.clamp(rowOf(rows, tokens, important) - MAX_ROWS / 2, 0,
                Math.max(0, rows.size() - MAX_ROWS));
        final var visible = rows.subList(first, Math.min(rows.size(), first + MAX_ROWS));
        var top = y;
        for (final var row : visible) {
            var left = x + (this.width - widthOf(row)) / 2;
            for (final var token : row) {
                final var element = this.canvas.element(token, left, top, look.apply(token), Canvas.hueOf(token),
                        current.isPresent() && current.getAsInt() == token.id(), Optional.empty());
                this.canvas.add(element);
                left = element.box().right() + Canvas.GAP;
            }
            top += Canvas.ELEMENT_HEIGHT + Canvas.GAP;
        }
        final ToIntFunction<List<List<Token>>> count = list -> list.stream().mapToInt(List::size).sum();
        final var hidden = tokens.size() - count.applyAsInt(visible);
        if (hidden > 0) {
            this.canvas.centered(Canvas.more(hidden), TextStyle.SMALL, x, top, this.width, true);
        }
    }

    private static int rowOf(final List<List<Token>> rows, final List<Token> tokens, final int index) {
        var end = 0;
        for (var i = 0; i < rows.size(); i++) {
            end += rows.get(i).size();
            if (Math.clamp(index, 0, tokens.size() - 1) < end) {
                return i;
            }
        }
        return 0;
    }

    private List<List<Token>> rows(final List<Token> tokens) {
        final var rows = new ArrayList<List<Token>>();
        var used = Double.POSITIVE_INFINITY;
        for (final var token : tokens) {
            final var size = this.canvas.elementWidth(token) + Canvas.GAP;
            if (used + size - Canvas.GAP > this.width) {
                rows.add(new ArrayList<>());
                used = 0;
            }
            rows.getLast().add(token);
            used += size;
        }
        return rows;
    }

    private double widthOf(final List<Token> row) {
        return row.stream().mapToDouble(token -> this.canvas.elementWidth(token) + Canvas.GAP).sum() - Canvas.GAP;
    }
}
