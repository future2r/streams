package name.ulbricht.streams.run;

import java.util.List;
import java.util.Optional;

import name.ulbricht.streams.model.Pipeline;

/// One step of a recording.
///
/// @param kind    what happens
/// @param station the index of the station where it happens
/// @param token   the element it happens to, empty for [Kind#SPLIT], [Kind#COMBINE] and [Kind#RESULT]
/// @param lane    the number of the thread that does it, 0 for a sequential stream
/// @param part    for [Kind#SPLIT], the [SourcePart] that is split; for [Kind#CONSUME] and [Kind#COMBINE], the partial
///                result that changes; otherwise [#NO_PART]
/// @param other   for [Kind#COMBINE], the partial result that is added to the other one; otherwise [#NO_PART]
public record Step(Kind kind, int station, Optional<Token> token, int lane, int part, int other) {

    /// Stands for no part.
    public static final int NO_PART = -1;

    /// What can happen.
    public enum Kind {

        /// A part of the source is split in two, so that another thread can take over one half.
        SPLIT,

        /// The station passes the element on.
        EMIT,

        /// The station lets the element disappear.
        DROP,

        /// The station keeps the element for later.
        HOLD,

        /// The terminal operation takes the element.
        CONSUME,

        /// Two partial results of different threads become one.
        COMBINE,

        /// The terminal operation returns.
        RESULT
    }

    /// Returns the elements that a station has used for the one of this step: the element itself, or those it was made
    /// from if the station makes new ones.
    ///
    /// @param pipeline the pipeline of the recording
    /// @return the ids of the tokens
    List<Integer> usedTokens(final Pipeline pipeline) {
        final var element = this.token.orElseThrow();
        return this.kind == Kind.EMIT && pipeline.stations().get(this.station).operation().isTransforming()
                ? element.inputs() : List.of(element.id());
    }
}
