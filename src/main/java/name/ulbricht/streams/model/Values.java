package name.ulbricht.streams.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/// Reads the elements the user types for a source.
public final class Values {

    /// The number of elements a pipeline takes from its source.
    public static final int MAX_COUNT = 200;

    private Values() {
    }

    /// Reads words, separated by commas.
    ///
    /// @param text the text, blanks around a word are ignored
    /// @return the words that are not empty
    public static List<String> words(final String text) {
        return Arrays.stream(text.split(",")).map(String::strip).filter(word -> !word.isEmpty()).toList();
    }

    /// Reads numbers, separated by commas.
    ///
    /// @param text the text, blanks around a number are ignored
    /// @return the numbers, or empty if one of the parts is no number
    public static Optional<List<Integer>> numbers(final String text) {
        final var numbers = new ArrayList<Integer>();
        for (final var word : words(text)) {
            final var number = Numbers.parse(word);
            if (number.isEmpty()) {
                return Optional.empty();
            }
            numbers.add(number.getAsInt());
        }
        return Optional.of(List.copyOf(numbers));
    }
}
