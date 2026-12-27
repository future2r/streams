package name.ulbricht.streams.model;

import java.util.Optional;

/// Why a pipeline cannot run.
///
/// @param kind      what is wrong
/// @param parameter the parameter it is about, empty if it is about the station itself
public record Problem(Kind kind, Optional<Parameter> parameter) {

    /// What can be wrong with a station.
    public enum Kind {

        /// The pipeline does not start with a source.
        NO_SOURCE,

        /// The value of a parameter cannot be used.
        INVALID_VALUE,

        /// The function or the operation does not fit the type of the elements.
        WRONG_TYPE,

        /// The operation does not exist for an `IntStream`.
        NOT_FOR_INT_STREAM,

        /// The operation exists only for an `IntStream`.
        ONLY_FOR_INT_STREAM
    }
}
