package name.ulbricht.streams.diagram;

/// A text and how it looks.
///
/// @param text  the text
/// @param style its font
/// @param muted whether it stays in the background
record StyledText(String text, TextStyle style, boolean muted) {

    static StyledText of(final String text, final TextStyle style) {
        return new StyledText(text, style, false);
    }

    static StyledText muted(final String text, final TextStyle style) {
        return new StyledText(text, style, true);
    }
}
