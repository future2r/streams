package name.ulbricht.streams.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/// The parameters a [Station] can have. Their values are kept as text, as the user types them.
public enum Parameter {

    /// The elements of a source, separated by commas.
    VALUES,

    /// The elements of the second source that is appended to the first.
    MORE_VALUES,

    /// The first number of a range.
    FROM,

    /// The number after the last one of a range.
    TO,

    /// The first element of an endless source.
    SEED,

    /// The path of a file; empty for the one of [SampleFiles].
    PATH,

    /// The id of the [Block] the station applies.
    FUNCTION,

    /// The argument of the block.
    ARGUMENT,

    /// `true` to sort from the largest to the smallest.
    DESCENDING,

    /// A number of elements, possibly 0.
    COUNT,

    /// The size of a window, or how many elements are processed at the same time; from 1 to
    /// [Values#MAX_COUNT].
    SIZE,

    /// The text between two joined strings.
    SEPARATOR,

    /// The id of the mapper that makes the values of a map.
    VALUE_FUNCTION,

    /// The id of the block that is applied to the elements of a group: a mapper, a predicate or a flattener.
    DOWNSTREAM_FUNCTION,

    /// The id of the [Downstream] collector.
    DOWNSTREAM,

    /// The id of the other [Downstream] collector of `teeing`.
    SECOND_DOWNSTREAM;

    private final String id;

    Parameter() {
        final var words = name().toLowerCase(Locale.ROOT).split("_");
        this.id = words[0] + Arrays.stream(words).skip(1)
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1)).collect(Collectors.joining());
    }

    /// Finds a parameter.
    ///
    /// @param id its id
    /// @return the parameter, or empty if there is none
    public static Optional<Parameter> find(final String id) {
        return Arrays.stream(values()).filter(parameter -> parameter.id.equals(id)).findFirst();
    }

    /// Returns the name in files and in the keys of the texts.
    ///
    /// @return the id
    public String id() {
        return this.id;
    }
}
