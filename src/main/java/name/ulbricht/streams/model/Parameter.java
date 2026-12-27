package name.ulbricht.streams.model;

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

    /// The id of the [Block] the station applies.
    FUNCTION,

    /// The argument of the block.
    ARGUMENT,

    /// `true` to sort from the largest to the smallest.
    DESCENDING,

    /// A number of elements.
    COUNT
}
