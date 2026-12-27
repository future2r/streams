package name.ulbricht.streams.diagram;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

import name.ulbricht.streams.model.Person;
import name.ulbricht.streams.model.Pet;

/// Writes values for the user: persons and pets by their names, and everything only up to a length.
public final class ValueTexts {

    /// The length of a text that fits an element.
    private static final int SHORT_LENGTH = 100;

    private ValueTexts() {
    }

    /// Writes a value as short as an element needs it.
    ///
    /// @param value the value
    /// @return a single line
    public static String shortText(final Object value) {
        return text(value, SHORT_LENGTH);
    }

    /// Writes a value.
    ///
    /// @param value     the value
    /// @param maxLength the number of characters after which the text ends with an ellipsis
    /// @return a single line
    public static String text(final Object value, final int maxLength) {
        final var text = new StringBuilder();
        append(text, value, maxLength);
        return shorten(text.toString().replaceAll("\\R", "↵").replace('\t', ' '), maxLength);
    }

    /// Cuts off a text.
    ///
    /// @param text      the text
    /// @param maxLength the number of characters after which it ends with an ellipsis
    /// @return the text, shortened if it is longer
    static String shorten(final String text, final int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }
        // do not cut a character in two
        final var end = Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
        return text.substring(0, end) + "…";
    }

    /// Stops as soon as the text is long enough: nested lists can be very large.
    private static void append(final StringBuilder text, final Object value, final int maxLength) {
        switch (value) {
            case final Person person -> text.append(person.name());
            case final Pet pet -> text.append(pet.name());
            case final Collection<?> collection -> appendCollection(text, collection, maxLength);
            case final Map<?, ?> map -> appendMap(text, map, maxLength);
            case final Optional<?> optional -> {
                text.append(optional.isPresent() ? "Optional[" : "Optional.empty");
                if (optional.isPresent()) {
                    append(text, optional.get(), maxLength);
                    text.append(']');
                }
            }
            // an empty text would be invisible
            case final String string when string.isBlank() -> text.append('"').append(string).append('"');
            case final String string -> text.append(string, 0, Math.min(string.length(), maxLength + 1));
            default -> text.append(value);
        }
    }

    private static void appendCollection(final StringBuilder text, final Collection<?> collection,
            final int maxLength) {
        text.append('[');
        var separator = "";
        for (final var element : collection) {
            if (text.length() > maxLength) {
                return;
            }
            text.append(separator);
            append(text, element, maxLength);
            separator = ", ";
        }
        text.append(']');
    }

    private static void appendMap(final StringBuilder text, final Map<?, ?> map, final int maxLength) {
        text.append('{');
        var separator = "";
        for (final var entry : map.entrySet()) {
            if (text.length() > maxLength) {
                return;
            }
            text.append(separator);
            append(text, entry.getKey(), maxLength);
            text.append('=');
            append(text, entry.getValue(), maxLength);
            separator = ", ";
        }
        text.append('}');
    }
}
