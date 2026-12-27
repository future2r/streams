package name.ulbricht.streams.run;

import java.util.List;
import java.util.Optional;

import name.ulbricht.streams.model.Pipeline;

/// What happened when a pipeline ran.
///
/// @param pipeline  the pipeline
/// @param source    the elements of the source, whether they were used or not; empty for an endless source
/// @param steps     the steps in the order they happened
/// @param ending    how it ended
/// @param result    what the terminal operation returned, empty if it returns nothing or was not reached
/// @param failure   the message of the exception of a failed run
/// @param truncated whether the source has more elements than a recording takes
public record Recording(Pipeline pipeline, List<Token> source, List<Step> steps, Ending ending,
        Optional<Object> result, Optional<String> failure, boolean truncated) {

    /// How a run can end.
    public enum Ending {

        /// The terminal operation returned.
        COMPLETED,

        /// There is no terminal operation, so nothing happened.
        NOT_STARTED,

        /// The recording was stopped, because it became too long.
        STOPPED,

        /// An operation threw an exception.
        FAILED
    }

    /// Copies the lists.
    public Recording {
        source = List.copyOf(source);
        steps = List.copyOf(steps);
    }
}
