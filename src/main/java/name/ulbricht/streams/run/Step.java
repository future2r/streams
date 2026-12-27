package name.ulbricht.streams.run;

import java.util.Optional;

/// One step of a recording.
///
/// @param kind    what happens
/// @param station the index of the station where it happens
/// @param token   the element it happens to, empty for [Kind#RESULT]
public record Step(Kind kind, int station, Optional<Token> token) {

    /// What can happen.
    public enum Kind {

        /// The station passes the element on.
        EMIT,

        /// The station lets the element disappear.
        DROP,

        /// The station keeps the element for later.
        HOLD,

        /// The terminal operation takes the element.
        CONSUME,

        /// The terminal operation returns.
        RESULT
    }
}
