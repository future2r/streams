package name.ulbricht.streams.model;

import java.util.Arrays;

/// The kinds of arguments a [Block] can take. Arguments are kept as text, as the user types them.
public enum Argument {

    /// No argument.
    NONE,

    /// A whole number.
    NUMBER,

    /// A whole number from 1.
    POSITIVE,

    /// Any text.
    TEXT,

    /// The name of a [Species].
    SPECIES;

    /// Tells whether a text is a valid argument.
    ///
    /// @param text the text
    /// @return `true` if it can be used
    public boolean isValid(final String text) {
        return switch (this) {
            case NONE, TEXT -> true;
            case NUMBER -> Numbers.parse(text).isPresent();
            case POSITIVE -> Numbers.parse(text).orElse(0) > 0;
            case SPECIES -> Arrays.stream(Species.values()).anyMatch(species -> species.name().equals(text));
        };
    }

    /// Returns a valid argument as Java code.
    ///
    /// @param text the argument
    /// @return the literal, empty for [#NONE]
    String code(final String text) {
        return switch (this) {
            case NONE -> "";
            case NUMBER, POSITIVE -> String.valueOf(Numbers.parse(text).orElseThrow());
            case TEXT -> Literals.quote(text);
            case SPECIES -> "Species." + text;
        };
    }
}
