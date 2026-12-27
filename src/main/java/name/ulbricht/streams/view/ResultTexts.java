package name.ulbricht.streams.view;

import java.util.Comparator;
import java.util.stream.Collectors;

import name.ulbricht.streams.diagram.ValueTexts;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.run.Recording;
import name.ulbricht.streams.run.Snapshot;

/// Writes the result of a run as text.
final class ResultTexts {

    /// The length of the shown result; the rest is cut off.
    private static final int MAX_LENGTH = 3000;

    private ResultTexts() {
    }

    /// Returns the result so far. While threads have partial results that are not combined yet, these are shown.
    ///
    /// @param recording the run
    /// @param count     the number of steps that have been done
    /// @return the text, empty if there is no result
    static String of(final Recording recording, final int count) {
        final var snapshot = Snapshot.of(recording, count);
        final var completed = count == recording.steps().size()
                && recording.ending() == Recording.Ending.COMPLETED;
        if (!completed && !snapshot.partialResults().isEmpty()) {
            return partialResults(snapshot);
        }
        if (recording.pipeline().terminal().filter(station -> station.operation() == Operation.FOR_EACH).isPresent()) {
            return printedLines(snapshot);
        }
        return snapshot.result().map(value -> ValueTexts.text(value, MAX_LENGTH)).orElse("");
    }

    /// Returns the partial results, each in a line of its own, in the order of the elements.
    private static String partialResults(final Snapshot snapshot) {
        return snapshot.partialResults().values().stream()
                .sorted(Comparator.comparingInt(ResultTexts::firstOrigin))
                .flatMap(partial -> partial.result().stream())
                .map(value -> ValueTexts.text(value, MAX_LENGTH)).collect(Collectors.joining("\n"));
    }

    private static int firstOrigin(final Snapshot.PartialResult partial) {
        return partial.tokens().stream().flatMap(token -> token.origins().stream()).findFirst()
                .orElse(Integer.MAX_VALUE);
    }

    /// Returns a line for every element that `forEach` has printed.
    private static String printedLines(final Snapshot snapshot) {
        return snapshot.collected().stream().map(token -> ValueTexts.shortText(token.value()))
                .collect(Collectors.joining("\n"));
    }
}
