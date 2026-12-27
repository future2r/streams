package name.ulbricht.streams.diagram;

/// Measures texts.
@FunctionalInterface
public interface TextMeasure {

    /// Returns the width of a text in a single line.
    ///
    /// @param text  the text
    /// @param style its font
    /// @return the width in pixels
    double width(String text, TextStyle style);
}
