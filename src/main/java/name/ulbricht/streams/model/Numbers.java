package name.ulbricht.streams.model;

import java.util.OptionalInt;

/// Reads the numbers in the parameters of the stations.
public final class Numbers {

    private Numbers() {
    }

    /// Reads a whole number.
    ///
    /// @param text the text, blanks around the number are ignored
    /// @return the number, or empty if the text is none or does not fit an `int`
    public static OptionalInt parse(final String text) {
        try {
            return OptionalInt.of(Integer.parseInt(text.strip()));
        } catch (NumberFormatException _) {
            return OptionalInt.empty();
        }
    }
}
