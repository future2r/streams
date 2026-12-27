package name.ulbricht.streams.diagram;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.run.Token;
import name.ulbricht.streams.run.Track;

/// Tells which way an element takes.
public final class TrackTexts {

    private static final int MAX_VALUES = 8;
    private static final int MAX_VALUE_LENGTH = 40;

    private TrackTexts() {
    }

    /// Returns the heading.
    ///
    /// @param track the way of an element
    /// @return a single line
    public static String title(final Track track) {
        return Messages.format("track.title", ValueTexts.text(track.token().value(), MAX_VALUE_LENGTH));
    }

    /// Describes the way.
    ///
    /// @param pipeline the pipeline
    /// @param track    the way of an element
    /// @return a line for everything that a station did
    public static List<String> lines(final Pipeline pipeline, final Track track) {
        if (track.stops().isEmpty()) {
            return List.of(Messages.format("track.never"));
        }
        final var lines = new ArrayList<String>();
        for (final var stop : track.stops()) {
            final var operation = pipeline.stations().get(stop.station()).operation();
            add(lines, "track.passed", operation, stop.passed());
            add(lines, operation == Operation.FLAT_MAP || operation == Operation.MAP_MULTI ? "track.dropped.flat"
                    : "track.dropped", operation, stop.dropped());
            add(lines, operation.isTerminal() ? "track.taken" : "track.kept", operation, stop.kept());
        }
        return lines;
    }

    private static void add(final List<String> lines, final String key, final Operation operation,
            final List<Token> tokens) {
        if (!tokens.isEmpty()) {
            final var values = tokens.stream().limit(MAX_VALUES)
                    .map(token -> ValueTexts.text(token.value(), MAX_VALUE_LENGTH)).collect(Collectors.joining(", "));
            lines.add(Messages.format(key, operation.javaName(), tokens.size() > MAX_VALUES
                    ? values + " " + Canvas.more(tokens.size() - MAX_VALUES) : values));
        }
    }
}
