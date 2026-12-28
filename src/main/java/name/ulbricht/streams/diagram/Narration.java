package name.ulbricht.streams.diagram;

import java.util.List;
import java.util.stream.Collectors;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.run.Recording;
import name.ulbricht.streams.run.Step;
import name.ulbricht.streams.run.Token;

/// Tells in a sentence what happens in a step.
public final class Narration {

    private static final int MAX_VALUE_LENGTH = 40;
    private static final int MAX_INPUTS = 5;

    private Narration() {
    }

    /// Describes a step.
    ///
    /// @param recording the run
    /// @param count     the number of steps that have been done; the last of them is described
    /// @return one or two sentences
    public static String of(final Recording recording, final int count) {
        if (recording.ending() == Recording.Ending.NOT_STARTED) {
            return Messages.format("narration.notStarted");
        }
        if (recording.ending() == Recording.Ending.FAILED && recording.steps().isEmpty()) {
            return Messages.format("narration.unreadable", recording.failure().orElse(""));
        }
        final var text = count == 0 ? Messages.format("narration.start") : describe(recording, count - 1);
        if (count < recording.steps().size()) {
            return text;
        }
        return switch (recording.ending()) {
            case STOPPED -> text + " " + Messages.format("narration.stopped");
            case FAILED -> text + " " + Messages.format("narration.failed",
                    ValueTexts.shorten(recording.failure().orElse(""), 200));
            default -> text;
        };
    }

    private static String describe(final Recording recording, final int index) {
        final var step = recording.steps().get(index);
        final var operation = recording.pipeline().stations().get(step.station()).operation();
        final var name = operation.javaName();
        final var value = step.token().map(Narration::value).orElse("");
        final var text = switch (step.kind()) {
            case SPLIT -> {
                final var part = recording.parts().get(step.part());
                yield Messages.format("narration.split", String.valueOf(part.from() + 1), String.valueOf(part.to()));
            }
            case EMIT -> emitted(recording, step, operation);
            case DROP -> Messages.format(switch (operation) {
                case DISTINCT -> "narration.drop.distinct";
                case FLAT_MAP, MAP_MULTI -> "narration.drop.flat";
                default -> "narration.drop";
            }, value, name);
            case HOLD -> Messages.format("narration.hold", value, name);
            case CONSUME -> Messages.format(operation == Operation.TO_SET && isInSet(recording, index)
                    ? "narration.consume.duplicate" : "narration.consume", value, name);
            case COMBINE -> Messages.format("narration.combine");
            case RESULT -> Messages.format("narration.result",
                    recording.result().map(result -> ValueTexts.text(result, 200)).orElse(""));
        };
        // a value at the end can bring its own full stop
        final var sentence = text.endsWith("..") ? text.substring(0, text.length() - 1) : text;
        return recording.pipeline().parallel() && step.kind() != Step.Kind.RESULT
                ? Messages.format("diagram.thread", String.valueOf(step.lane() + 1)) + ": " + sentence : sentence;
    }

    /// Tells whether the set already contains the element of a step. Every partial result of a parallel stream is a set
    /// of its own.
    private static boolean isInSet(final Recording recording, final int index) {
        final var step = recording.steps().get(index);
        return recording.steps().subList(0, index).stream().anyMatch(other -> other.kind() == Step.Kind.CONSUME
                && other.part() == step.part() && other.token().equals(step.token()));
    }

    private static String emitted(final Recording recording, final Step step, final Operation operation) {
        final var token = step.token().orElseThrow();
        if (operation.isSource()) {
            return Messages.format("narration.supply", value(token));
        }
        if (!operation.isTransforming()) {
            return Messages.format(operation == Operation.SORTED ? "narration.pass.sorted" : "narration.pass",
                    value(token), operation.javaName());
        }
        final var inputs = recording.steps().stream().flatMap(other -> other.token().stream())
                .filter(other -> token.inputs().contains(other.id())).distinct().toList();
        return inputs.isEmpty() ? Messages.format("narration.make", value(token), operation.javaName())
                : Messages.format("narration.transform", value(token), operation.javaName(), values(inputs));
    }

    private static String values(final List<Token> tokens) {
        final var text = tokens.stream().limit(MAX_INPUTS).map(Narration::value).collect(Collectors.joining(", "));
        return tokens.size() > MAX_INPUTS ? text + ", …" : text;
    }

    private static String value(final Token token) {
        return ValueTexts.text(token.value(), MAX_VALUE_LENGTH);
    }
}
