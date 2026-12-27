package name.ulbricht.streams.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationTest {

    @Test
    void everyOperationHasItsOwnId() {
        final var ids = new HashSet<String>();
        for (final var operation : Operation.values()) {
            assertTrue(ids.add(operation.id()), operation.id());
            assertEquals(operation, Operation.find(operation.id()).orElseThrow());
        }
        assertTrue(Operation.find("unknown").isEmpty());
    }

    @Test
    void parametersAreCompletedAndLimitedToTheOperation() {
        final var station = new Station(Operation.LIMIT, Map.of(Parameter.SEED, "1"));

        assertEquals(Map.of(Parameter.COUNT, "3"), station.parameters());
        assertEquals("5", station.with(Parameter.COUNT, "5").get(Parameter.COUNT));
        assertThrows(IllegalArgumentException.class, () -> station.get(Parameter.SEED));
    }

    @Test
    void aFittingStationAcceptsItsElements() {
        assertEquals("even", Station.fitting(Operation.FILTER, ValueType.INTEGER).get(Parameter.FUNCTION));

        final var persons = Station.fitting(Operation.FILTER, ValueType.PERSON);
        assertEquals("ageAtLeast", persons.get(Parameter.FUNCTION));
        assertEquals("18", persons.get(Parameter.ARGUMENT));

        // persons have no natural order: the key must be one of their properties
        assertEquals("personName", Station.fitting(Operation.SORTED, ValueType.PERSON).get(Parameter.FUNCTION));
        assertEquals("toList", Station.fitting(Operation.TEEING, ValueType.STRING).get(Parameter.DOWNSTREAM));
        assertEquals("elements", Station.fitting(Operation.FLAT_MAP, ValueType.listOf(ValueType.PET))
                .get(Parameter.FUNCTION));
    }

    @Test
    void aStationIsAdaptedToAnIntStream() {
        final var sorted = new Station(Operation.SORTED).with(Parameter.FUNCTION, "length")
                .with(Parameter.DESCENDING, "true");
        assertTrue(sorted.adaptedTo(ValueType.INT).isNaturalOrder());
        assertEquals("square", new Station(Operation.MAP).with(Parameter.FUNCTION, "toHex").adaptedTo(ValueType.INT)
                .get(Parameter.FUNCTION));
        assertEquals("identity", new Station(Operation.GROUPING_BY).with(Parameter.DOWNSTREAM_FUNCTION, "pets")
                .adaptedTo(ValueType.STRING).get(Parameter.DOWNSTREAM_FUNCTION));
    }

    @Test
    void everyOperationHasAStationThatFitsWhatItAccepts() {
        final var types = Map.of(ValueType.INTEGER, List.of(new Station(Operation.NUMBERS)),
                ValueType.STRING, List.of(new Station(Operation.WORDS)),
                ValueType.PERSON, List.of(new Station(Operation.PERSONS)),
                ValueType.INT, List.of(new Station(Operation.NUMBERS), new Station(Operation.MAP_TO_INT)));
        types.forEach((type, source) -> {
            for (final var operation : Operation.values()) {
                if (!operation.isSource()) {
                    final var stations = new ArrayList<>(source);
                    stations.add(Station.fitting(operation, type));
                    assertEquals(Analysis.accepts(operation, type), Analysis.of(new Pipeline(stations, false))
                            .isRunnable(), operation + " " + type.javaName());
                }
            }
        });
    }

    @Test
    void sourceAndTerminalOperationHaveTheirPlace() {
        final var source = new Station(Operation.NUMBERS);
        final var filter = new Station(Operation.FILTER);
        final var terminal = new Station(Operation.TO_LIST);

        final var pipeline = new Pipeline(source, filter, terminal);
        assertEquals(source, pipeline.source().orElseThrow());
        assertEquals(terminal, pipeline.terminal().orElseThrow());
        assertTrue(new Pipeline(filter).source().isEmpty());
        assertTrue(new Pipeline().terminal().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new Pipeline(filter, source));
        assertThrows(IllegalArgumentException.class, () -> new Pipeline(source, terminal, filter));
    }
}
