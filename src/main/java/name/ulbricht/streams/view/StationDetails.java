package name.ulbricht.streams.view;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.diagram.StationTexts;
import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Argument;
import name.ulbricht.streams.model.Block;
import name.ulbricht.streams.model.Blocks;
import name.ulbricht.streams.model.Characteristic;
import name.ulbricht.streams.model.Downstream;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Problem;
import name.ulbricht.streams.model.Species;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.ValueType;

/// Everything the properties show about a station.
///
/// @param operation       what the station does
/// @param fields          the parameters the user can change
/// @param problem         why the station cannot work, if so
/// @param characteristics what the stream knows about its elements after the station, empty if there is no stream
/// @param lost            tells which characteristics were lost at which station, possibly empty
/// @param types           the types before and after the station
public record StationDetails(Operation operation, List<Field> fields, Optional<String> problem,
        Optional<Set<Characteristic>> characteristics, String lost, String types) {

    /// A parameter.
    ///
    /// @param parameter the parameter
    /// @param label     its name for the user
    /// @param kind      how it is changed
    /// @param value     its value
    /// @param options   the values to choose from, empty if it is no choice
    /// @param wrong     whether the value cannot be used
    public record Field(Parameter parameter, String label, Kind kind, String value, List<Option> options,
            boolean wrong) {

        /// How a parameter is changed.
        public enum Kind {

            /// The user types it.
            TEXT,

            /// The user chooses one of the options.
            CHOICE,

            /// The user chooses a file.
            FILE
        }
    }

    /// A value to choose.
    ///
    /// @param value the value of the parameter
    /// @param label its name for the user
    public record Option(String value, String label) {
    }

    /// Describes a station.
    ///
    /// @param pipeline the pipeline
    /// @param analysis what is known about it
    /// @param index    the index of the station
    /// @return the description
    static StationDetails of(final Pipeline pipeline, final Analysis analysis, final int index) {
        final var station = pipeline.stations().get(index);
        final var operation = station.operation();
        final var finding = analysis.stations().get(index);
        final var input = operation.isSource() ? Optional.of(ValueType.INTEGER) : finding.input();
        final var fields = new ArrayList<Field>();
        for (final var parameter : station.parameters().keySet()) {
            if (parameter == Parameter.ARGUMENT && !needsArgument(station)) {
                continue;
            }
            final var options = options(station, parameter, input);
            fields.add(new Field(parameter, label(station, parameter), kind(parameter, options),
                    station.get(parameter), options,
                    finding.problem().flatMap(Problem::parameter).filter(parameter::equals).isPresent()));
        }
        return new StationDetails(operation, List.copyOf(fields),
                finding.problem().map(problem -> Messages.format("problem." + problem.kind().name(),
                        operation.javaName())),
                finding.output().map(_ -> finding.characteristics()), lost(pipeline, analysis, index),
                types(pipeline, analysis, index));
    }

    private static boolean needsArgument(final Station station) {
        return station.function().filter(block -> block.argument() != Argument.NONE).isPresent();
    }

    private static Field.Kind kind(final Parameter parameter, final List<Option> options) {
        if (parameter == Parameter.PATH) {
            return Field.Kind.FILE;
        }
        return options.isEmpty() ? Field.Kind.TEXT : Field.Kind.CHOICE;
    }

    private static String label(final Station station, final Parameter parameter) {
        final var operation = station.operation();
        if (parameter == Parameter.SIZE && operation == Operation.MAP_CONCURRENT) {
            return Messages.format("parameter.size.concurrent");
        }
        if (parameter != Parameter.FUNCTION) {
            return Messages.format("parameter." + parameter.id());
        }
        if (operation.isComparing()) {
            return Messages.format("parameter.function.comparing");
        }
        if (operation == Operation.GROUPING_BY || operation == Operation.TO_MAP) {
            return Messages.format("parameter.function.key");
        }
        return Messages.format("parameter.function." + operation.functionKind().orElseThrow().name());
    }

    /// Returns the values to choose from: those that fit the elements, and the current one even if it does not.
    private static List<Option> options(final Station station, final Parameter parameter,
            final Optional<ValueType> input) {
        final var current = station.get(parameter);
        return switch (parameter) {
            case FUNCTION -> Blocks.all().stream()
                    .filter(block -> block.kind() == station.operation().functionKind().orElseThrow())
                    .filter(block -> block.id().equals(current)
                            || fits(input, type -> Analysis.accepts(station.operation(), block, type)))
                    .map(block -> option(block, station.operation().isComparing())).toList();
            case VALUE_FUNCTION -> Blocks.all().stream()
                    .filter(block -> block.kind() == Block.Kind.MAPPER && block.argument() == Argument.NONE)
                    .filter(block -> block.id().equals(current) || fits(input, block::accepts))
                    .map(block -> option(block, false)).toList();
            case DOWNSTREAM_FUNCTION -> Blocks.all().stream().filter(Block::isDownstreamFunction)
                    .filter(block -> block.id().equals(current) || fits(input, block::accepts))
                    .map(StationDetails::downstreamOption).toList();
            case DOWNSTREAM, SECOND_DOWNSTREAM -> Arrays.stream(Downstream.values())
                    .filter(downstream -> downstream.id().equals(current)
                            || fits(input, type -> downstream.accepts(station.downstreamInput(type))))
                    .map(downstream -> new Option(downstream.id(), Messages.format("downstream." + downstream.id())))
                    .toList();
            case DESCENDING -> Stream.of(new Option("false", Messages.format("order.ascending")),
                    new Option("true", Messages.format("order.descending")))
                    // an IntStream sorts only in one direction
                    .filter(option -> !input.equals(Optional.of(ValueType.INT)) || station.isDescending()
                            || option.value().equals("false")).toList();
            case ARGUMENT -> station.function().orElseThrow().argument() != Argument.SPECIES ? List.of()
                    : Arrays.stream(Species.values())
                            .map(species -> new Option(species.name(), StationTexts.species(species))).toList();
            default -> List.of();
        };
    }

    /// Tells whether something accepts the elements. As long as their type is unknown, everything does.
    private static boolean fits(final Optional<ValueType> input, final Predicate<ValueType> accepts) {
        return input.isEmpty() || accepts.test(input.get());
    }

    private static Option option(final Block block, final boolean comparing) {
        return new Option(block.id(), comparing && block.id().equals(Blocks.IDENTITY)
                ? Messages.format("station.natural") : StationTexts.block(block, "…"));
    }

    /// Several kinds of blocks can be chosen here, and each belongs to a collector of its own.
    private static Option downstreamOption(final Block block) {
        final var option = option(block, false);
        return block.id().equals(Blocks.IDENTITY) ? option
                : new Option(option.value(), Downstream.methodOf(block) + ": " + option.label());
    }

    private static String lost(final Pipeline pipeline, final Analysis analysis, final int index) {
        if (analysis.stations().get(index).output().isEmpty()) {
            return "";
        }
        final Map<Characteristic, String> places = new EnumMap<>(Characteristic.class);
        for (var i = 1; i <= index; i++) {
            final var before = analysis.stations().get(i - 1).characteristics();
            final var after = analysis.stations().get(i).characteristics();
            for (final var characteristic : Characteristic.values()) {
                if (after.contains(characteristic)) {
                    places.remove(characteristic);
                } else if (before.contains(characteristic)) {
                    places.put(characteristic, pipeline.stations().get(i).operation().javaName());
                }
            }
        }
        return String.join("\n", places.entrySet().stream().map(place ->
                Messages.format("characteristic.lost", place.getKey().name(), place.getValue())).toList());
    }

    private static String types(final Pipeline pipeline, final Analysis analysis, final int index) {
        final var finding = analysis.stations().get(index);
        final var operation = pipeline.stations().get(index).operation();
        final var before = operation.isSource() ? ""
                : finding.input().map(ValueType::streamName).orElse("?") + " ";
        final var after = operation.isTerminal() ? analysis.resultType(pipeline)
                : finding.output().map(ValueType::streamName);
        return before + "→ " + after.orElse("?");
    }
}
