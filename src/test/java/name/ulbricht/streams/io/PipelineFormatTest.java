package name.ulbricht.streams.io;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.streams.io.FormatException.Problem;
import name.ulbricht.streams.model.Description;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PipelineFormatTest {

    @Test
    void writesReadableXml() throws Exception {
        final var pipeline = new Pipeline(List.of(new Station(Operation.NUMBERS).with(Parameter.VALUES, "1, 2"),
                new Station(Operation.COUNT)), true);

        assertEquals("""
                <?xml version="1.0" encoding="UTF-8"?>
                <streams version="1" parallel="true">
                    <station operation="numbers">
                        <parameter name="values">1, 2</parameter>
                    </station>
                    <station operation="count">
                    </station>
                </streams>
                """, write(pipeline));
    }

    @Test
    void readsWhatWasWritten() throws Exception {
        for (final var operation : Operation.values()) {
            final var pipeline = new Pipeline(List.of(new Station(operation)), operation.isTerminal());
            assertEquals(pipeline, read(write(pipeline)));
        }
        final var odd = new Pipeline(new Station(Operation.WORDS).with(Parameter.VALUES, " <Äpfel> & \"Ö\" 😀, "),
                new Station(Operation.LIMIT).with(Parameter.COUNT, "not a number"));
        assertEquals(odd, read(write(odd)));
        assertEquals(new Pipeline(), read(write(new Pipeline())));
    }

    @Test
    void keepsTheDescription() throws Exception {
        final var pipeline = new Pipeline(new Station(Operation.COUNT));
        final var texts = new LinkedHashMap<String, String>();
        texts.put("en", "a < b & c");
        texts.put("de", "Zeile 1\n\n  Zeile 3");
        texts.put(Description.ANY_LANGUAGE, "?");
        final var described = pipeline.withDescription(new Description(texts));

        assertEquals("""
                <?xml version="1.0" encoding="UTF-8"?>
                <streams version="1" parallel="false">
                    <description xml:lang="en">a &lt; b &amp; c</description>
                    <description xml:lang="de">Zeile 1

                  Zeile 3</description>
                    <description>?</description>
                    <station operation="count">
                    </station>
                </streams>
                """, write(described));
        assertEquals(described, read(write(described)));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 0x1F, '\r', 0xD800, 0xFFFF})
    void whatCannotBeReadAgainIsNotWritten(final int character) {
        final var pipeline = new Pipeline(new Station(Operation.WORDS)
                .with(Parameter.VALUES, "a" + (char) character));

        assertThrows(IOException.class, () -> write(pipeline));
    }

    @Test
    void missingParametersGetTheirDefaults() throws Exception {
        assertEquals(new Pipeline(new Station(Operation.NUMBERS)),
                read("<streams version='1'><station operation='numbers'/></streams>"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            NOT_XML | nothing
            NOT_XML | <streams version='1'>
            NOT_XML | <!DOCTYPE x [<!ENTITY e SYSTEM 'file:///c:/x'>]><streams version='1'>&e;</streams>
            NOT_A_PIPELINE | <other/>
            MISSING_ATTRIBUTE | <streams/>
            INVALID_VERSION | <streams version='x'/>
            NEWER_VERSION | <streams version='2'/>
            UNKNOWN_ELEMENT | <streams version='1'><x/></streams>
            MISSING_ATTRIBUTE | <streams version='1'><station/></streams>
            UNKNOWN_OPERATION | <streams version='1'><station operation='x'/></streams>
            UNKNOWN_ELEMENT | <streams version='1'><station operation='count'><x/></station></streams>
            UNKNOWN_PARAMETER|<streams version='1'><station operation='map'><parameter name='x'/></station></streams>
            UNKNOWN_PARAMETER|<streams version='1'><station operation='map'><parameter name='to'/></station></streams>
            WRONG_PLACE | <streams version='1'><station operation='map'/><station operation='words'/></streams>
            WRONG_PLACE | <streams version='1'><station operation='count'/><station operation='map'/></streams>
            """)
    void tellsWhatIsWrong(final Problem problem, final String xml) {
        assertEquals(problem, assertThrows(FormatException.class, () -> read(xml)).problem());
    }

    @Test
    void tooManyStationsAreRefused() {
        final var station = "<station operation='peek'/>";
        assertEquals(Problem.TOO_MANY_STATIONS, assertThrows(FormatException.class, () -> read(
                "<streams version='1'>" + station.repeat(Pipeline.MAX_STATIONS + 1) + "</streams>")).problem());
    }

    private static String write(final Pipeline pipeline) throws IOException {
        final var output = new ByteArrayOutputStream();
        PipelineWriter.write(pipeline, output);
        return output.toString(StandardCharsets.UTF_8);
    }

    private static Pipeline read(final String xml) throws FormatException, IOException {
        return PipelineReader.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }
}
