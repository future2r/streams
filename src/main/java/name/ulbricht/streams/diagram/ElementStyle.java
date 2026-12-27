package name.ulbricht.streams.diagram;

import java.util.OptionalInt;

import name.ulbricht.streams.run.Token;

/// How an element looks at the moment.
///
/// @param look    how it is drawn
/// @param hue     the number of its color, or empty if it has none
/// @param current whether the current step is about it
record ElementStyle(Item.Element.Look look, OptionalInt hue, boolean current) {

    /// The number of different colors.
    private static final int HUES = 8;

    /// Returns the style of an element that is where it is drawn.
    ///
    /// @param token   the element
    /// @param current the id of the element of the current step
    static ElementStyle present(final Token token, final OptionalInt current) {
        return of(token, Item.Element.Look.PRESENT, current);
    }

    /// Returns the style of an element in the color of the element of the source it was made from.
    ///
    /// @param token   the element
    /// @param look    how it is drawn
    /// @param current the id of the element of the current step
    static ElementStyle of(final Token token, final Item.Element.Look look, final OptionalInt current) {
        final var hue = token.origins().size() == 1 ? OptionalInt.of(token.origins().getFirst() % HUES)
                : OptionalInt.empty();
        return new ElementStyle(look, hue, current.equals(OptionalInt.of(token.id())));
    }
}
