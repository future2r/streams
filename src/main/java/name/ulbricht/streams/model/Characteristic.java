package name.ulbricht.streams.model;

/// What a stream knows about its elements. The stream uses it to leave out work.
public enum Characteristic {

    /// The elements have a defined order.
    ORDERED,

    /// The number of elements is known before the first one is processed.
    SIZED,

    /// The elements are sorted by their natural order.
    SORTED,

    /// No element occurs twice.
    DISTINCT
}
