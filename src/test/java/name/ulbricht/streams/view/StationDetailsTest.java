package name.ulbricht.streams.view;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Characteristic;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationDetailsTest {

    @Test
    void everyOperationIsExplained() {
        for (final var operation : Operation.values()) {
            final var pipeline = operation.isSource() ? new Pipeline(new Station(operation))
                    : new Pipeline(new Station(Operation.NUMBERS), new Station(operation));
            final var details = details(pipeline, pipeline.stations().size() - 1);

            assertFalse(Messages.format("explanation." + operation.id()).isBlank());
            assertFalse(details.types().isBlank());
            for (final var field : details.fields()) {
                assertFalse(field.label().isBlank());
                assertEquals(field.kind() == StationDetails.Field.Kind.CHOICE, field.options().stream()
                        .anyMatch(option -> option.value().equals(field.value())), field.toString());
            }
        }
    }

    @Test
    void offersOnlyWhatFits() {
        final var filter = details(new Pipeline(new Station(Operation.PERSONS),
                new Station(Operation.FILTER).with(Parameter.FUNCTION, "ageAtLeast")), 1).fields();

        assertEquals(List.of("ageAtLeast", "livesIn", "hasPets"), filter.getFirst().options().stream()
                .map(StationDetails.Option::value).toList());
        assertEquals(StationDetails.Field.Kind.TEXT, filter.getLast().kind());
        assertEquals(1, details(new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.FILTER)), 1)
                .fields().size(), "even has no argument");
    }

    @Test
    void groupsOfferTheCollectorsTheyCanUse() {
        final var function = details(new Pipeline(new Station(Operation.PERSONS), new Station(Operation.GROUPING_BY)
                .with(Parameter.FUNCTION, "city")), 1).fields().stream()
                .filter(field -> field.parameter() == Parameter.DOWNSTREAM_FUNCTION).findFirst().orElseThrow();

        assertEquals(List.of("hasPets", "personName", "personAge", "city", "personPets", "identity", "pets", "twice"),
                function.options().stream().map(StationDetails.Option::value).toList());
        assertEquals(List.of("filtering", "mapping", "flatMapping"), function.options().stream()
                .map(StationDetails.Option::label).filter(label -> label.contains(": "))
                .map(label -> label.substring(0, label.indexOf(':'))).distinct().toList());
    }

    @Test
    void anIntStreamSortsOnlyInOneDirection() {
        final var details = details(new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.MAP_TO_INT),
                new Station(Operation.SORTED)), 2);

        assertEquals("IntStream → IntStream", details.types());
        assertTrue(details.fields().stream().allMatch(field -> field.options().size() == 1));
    }

    @Test
    void tellsWhereCharacteristicsAreLost() {
        final var pipeline = new Pipeline(new Station(Operation.RANGE), new Station(Operation.FILTER),
                new Station(Operation.MAP), new Station(Operation.DISTINCT), new Station(Operation.TO_LIST));

        final var details = details(pipeline, 3);

        assertEquals(Optional.of(Set.of(Characteristic.ORDERED, Characteristic.DISTINCT)), details.characteristics());
        assertEquals(Messages.format("characteristic.lost", "SIZED", "filter") + "\n"
                + Messages.format("characteristic.lost", "SORTED", "map"), details.lost());
        assertEquals("Stream<Integer> → Stream<Integer>", details.types());
        assertEquals(Optional.empty(), details(pipeline, 4).characteristics());
        assertEquals("Stream<Integer> → List<Integer>", details(pipeline, 4).types());
    }

    @Test
    void marksTheWrongField() {
        final var details = details(new Pipeline(new Station(Operation.NUMBERS),
                new Station(Operation.LIMIT).with(Parameter.COUNT, "x")), 1);

        assertTrue(details.problem().isPresent());
        assertTrue(details.fields().getFirst().wrong());
        assertEquals("Stream<Integer> → ?", details.types());
    }

    private static StationDetails details(final Pipeline pipeline, final int index) {
        return StationDetails.of(pipeline, Analysis.of(pipeline), index);
    }
}
