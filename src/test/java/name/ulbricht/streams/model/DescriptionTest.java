package name.ulbricht.streams.model;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DescriptionTest {

    @Test
    void theLanguageOfTheUserIsPreferred() {
        final var description = new Description(Map.of("en", "Hello", "de-AT", "Servus", "", "?"));
        assertEquals("Servus", description.text(Locale.GERMANY));
        assertEquals("Hello", description.text(Locale.UK));
        assertEquals("?", description.text(Locale.FRENCH));
        assertEquals("?", description.text(Locale.ROOT));
    }

    @Test
    void anotherLanguageIsBetterThanNothing() {
        final var texts = new LinkedHashMap<String, String>();
        texts.put("it", "Ciao");
        texts.put("es", "Hola");
        assertEquals("Ciao", new Description(texts).text(Locale.FRENCH));
        texts.put("en", "Hello");
        assertEquals("Hello", new Description(texts).text(Locale.FRENCH));
    }

    @Test
    void anEmptyTextIsNoDescription() {
        assertEquals(Description.NONE, Description.of(""));
        assertEquals("", Description.NONE.text(Locale.ENGLISH));
        assertEquals("Hi", Description.of("Hi").text(Locale.GERMAN));
    }
}
