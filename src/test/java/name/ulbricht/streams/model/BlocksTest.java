package name.ulbricht.streams.model;

import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlocksTest {

    @Test
    void everyBlockHasItsOwnIdAndAValidDefault() {
        final var ids = new HashSet<String>();
        for (final var block : Blocks.all()) {
            assertTrue(ids.add(block.id()), block.id());
            assertTrue(block.argument().isValid(block.defaultArgument()), block.id());
            assertEquals(block, Blocks.find(block.kind(), block.id()).orElseThrow());
        }
    }

    @Test
    void theArgumentGoesIntoFunctionAndCode() {
        final var greaterThan = Blocks.find(Block.Kind.PREDICATE, "greaterThan").orElseThrow();
        assertTrue(greaterThan.predicate(" 3 ").test(4));
        assertFalse(greaterThan.predicate("3").test(3));
        assertEquals("x -> x > 3", greaterThan.code(" 3 "));

        final var startsWith = Blocks.find(Block.Kind.PREDICATE, "startsWith").orElseThrow();
        assertEquals("s -> s.startsWith(\"a\\\"\\\\\")", startsWith.code("a\"\\"));
    }

    @Test
    void aBlockGivesOnlyItsOwnKindOfFunction() {
        final var even = Blocks.find(Block.Kind.PREDICATE, "even").orElseThrow();
        assertThrows(IllegalStateException.class, () -> even.mapper(""));
        assertTrue(Blocks.find(Block.Kind.MAPPER, "even").isEmpty());
    }

    @Test
    void argumentsAreChecked() {
        assertTrue(Argument.NUMBER.isValid("-7"));
        assertFalse(Argument.NUMBER.isValid(""));
        assertFalse(Argument.NUMBER.isValid("99999999999"));
        assertFalse(Argument.POSITIVE.isValid("0"));
        assertTrue(Argument.SPECIES.isValid("CAT"));
        assertFalse(Argument.SPECIES.isValid("cat"));
    }

    @Test
    void anIdentityDoesNotChangeTheOtherValue() {
        for (final var block : Blocks.all()) {
            if (block.kind() == Block.Kind.OPERATOR) {
                final Object value = block.accepts(ValueType.INTEGER) ? 5 : "five";
                assertEquals(value, block.operator().apply(block.identity(), value), block.id());
            }
        }
    }

    @Test
    void valuesAreReadFromText() {
        assertEquals(List.of(1, -2, 3), Values.numbers("1, -2,,3 ,").orElseThrow());
        assertEquals(List.of(), Values.numbers(" ").orElseThrow());
        assertTrue(Values.numbers("1, two").isEmpty());
        assertEquals(List.of("a b", "c"), Values.words(" a b ,, c"));
    }
}
