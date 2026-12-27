package name.ulbricht.streams.diagram;

import java.util.Optional;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.model.Argument;
import name.ulbricht.streams.model.Block;
import name.ulbricht.streams.model.Blocks;
import name.ulbricht.streams.model.Downstream;
import name.ulbricht.streams.model.Numbers;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Species;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.Values;

/// Describes stations in the language of the user.
public final class StationTexts {

    private StationTexts() {
    }

    /// Describes the parameters of a station in a few words.
    ///
    /// @param station the station
    /// @return the text, empty if there is nothing to say
    public static String parameters(final Station station) {
        // a line break would need more space than a station has
        return describe(station).replaceAll("\\R", "↵");
    }

    private static String describe(final Station station) {
        return switch (station.operation()) {
            case NUMBERS, WORDS -> elements(Values.words(station.get(Parameter.VALUES)).size());
            case CONCAT_NUMBERS, CONCAT_WORDS -> Messages.format("station.concat");
            case TEXT_FILE, BINARY_FILE -> fileName(station.get(Parameter.PATH));
            case PERSONS -> Messages.format("station.persons");
            case RANGE -> Messages.format("station.range", station.get(Parameter.FROM), lastOfRange(station));
            case ITERATE -> Messages.format("station.iterate", station.get(Parameter.SEED), function(station));
            case LIMIT, SKIP -> station.get(Parameter.COUNT);
            case WINDOW_FIXED, WINDOW_SLIDING -> Messages.format("station.size", station.get(Parameter.SIZE));
            case MAP_CONCURRENT -> Messages.format("station.concurrent", function(station),
                    station.get(Parameter.SIZE));
            case SORTED -> station.isDescending() ? Messages.format("station.descending", function(station))
                    : function(station);
            case JOINING -> Messages.format("station.separator", station.get(Parameter.SEPARATOR));
            case TEEING -> downstream(station, Parameter.DOWNSTREAM) + ", "
                    + downstream(station, Parameter.SECOND_DOWNSTREAM);
            default -> station.operation().functionKind().isPresent() ? function(station) : "";
        };
    }

    /// Describes a block with its argument.
    ///
    /// @param block    the block
    /// @param argument the argument as text
    /// @return the text
    public static String block(final Block block, final String argument) {
        final var isSpecies = block.argument() == Argument.SPECIES && Argument.SPECIES.isValid(argument);
        return Messages.format("block." + block.id(), isSpecies ? species(Species.valueOf(argument)) : argument);
    }

    /// Returns the name of a species.
    ///
    /// @param species the species
    /// @return the text
    public static String species(final Species species) {
        return Messages.format("species." + species.name());
    }

    /// Returns a number of elements as text.
    ///
    /// @param count the number
    /// @return the text
    static String elements(final int count) {
        return Messages.format(count == 1 ? "station.element" : "station.elements", String.valueOf(count));
    }

    private static String fileName(final String path) {
        if (path.isEmpty()) {
            return Messages.format("station.sampleFile");
        }
        return path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
    }

    private static String function(final Station station) {
        final var function = station.function();
        if (function.isEmpty()) {
            return "?";
        }
        // a key that is the element itself needs no words, except that it is one
        return function.get().id().equals(Blocks.IDENTITY) && station.operation().isComparing()
                ? Messages.format("station.natural") : block(function.get(), station.argument());
    }

    private static String downstream(final Station station, final Parameter parameter) {
        return station.downstream(parameter).map(downstream -> Messages.format("downstream." + downstream.id()))
                .orElse("?");
    }

    /// Describes what happens to the elements inside a group.
    ///
    /// @param station the station
    /// @return the collector and its function, empty if the elements are collected as they are
    static Optional<String> insideGroup(final Station station) {
        if (station.operation() != Operation.GROUPING_BY && station.operation() != Operation.PARTITIONING_BY) {
            return Optional.empty();
        }
        final var collector = station.downstream(Parameter.DOWNSTREAM).orElseThrow();
        return station.downstreamFunction().filter(collector::isWrapped)
                .map(function -> Downstream.methodOf(function) + ": " + block(function, ""));
    }

    private static String lastOfRange(final Station station) {
        return Numbers.parse(station.get(Parameter.TO)).stream().mapToObj(to -> String.valueOf((long) to - 1))
                .findFirst().orElse("?");
    }
}
