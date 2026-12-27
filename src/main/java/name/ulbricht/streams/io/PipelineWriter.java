package name.ulbricht.streams.io;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import name.ulbricht.streams.model.Description;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;

/// Writes a pipeline as XML in UTF-8.
public final class PipelineWriter {

    private static final String NEW_LINE = "\n";
    private static final String INDENT = "    ";

    private PipelineWriter() {
    }

    /// Writes a pipeline.
    ///
    /// @param pipeline the pipeline
    /// @param output   the stream to write to; it is flushed but not closed
    /// @throws IOException if the stream cannot be written, or a value has a character that XML cannot contain
    public static void write(final Pipeline pipeline, final OutputStream output) throws IOException {
        final var writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
        try {
            final var xml = XMLOutputFactory.newFactory().createXMLStreamWriter(writer);
            write(pipeline, xml);
            xml.flush();
            writer.flush();
        } catch (final XMLStreamException e) {
            throw e.getCause() instanceof final IOException io ? io : new IOException(e);
        }
    }

    private static void write(final Pipeline pipeline, final XMLStreamWriter xml) throws XMLStreamException {
        xml.writeStartDocument("UTF-8", "1.0");
        xml.writeCharacters(NEW_LINE);
        xml.writeStartElement(PipelineFormat.ROOT);
        xml.writeAttribute(PipelineFormat.VERSION_ATTRIBUTE, String.valueOf(PipelineFormat.VERSION));
        xml.writeAttribute(PipelineFormat.PARALLEL, String.valueOf(pipeline.parallel()));
        for (final var description : pipeline.description().texts().entrySet()) {
            xml.writeCharacters(NEW_LINE + INDENT);
            xml.writeStartElement(PipelineFormat.DESCRIPTION);
            if (!description.getKey().equals(Description.ANY_LANGUAGE)) {
                xml.writeAttribute(XMLConstants.XML_NS_PREFIX, XMLConstants.XML_NS_URI, PipelineFormat.LANGUAGE,
                        description.getKey());
            }
            xml.writeCharacters(checked(description.getValue()));
            xml.writeEndElement();
        }
        for (final var station : pipeline.stations()) {
            write(station, xml);
        }
        xml.writeCharacters(NEW_LINE);
        xml.writeEndElement();
        xml.writeCharacters(NEW_LINE);
        xml.writeEndDocument();
    }

    private static void write(final Station station, final XMLStreamWriter xml) throws XMLStreamException {
        xml.writeCharacters(NEW_LINE + INDENT);
        xml.writeStartElement(PipelineFormat.STATION);
        xml.writeAttribute(PipelineFormat.OPERATION, station.operation().id());
        for (final var parameter : station.parameters().entrySet()) {
            xml.writeCharacters(NEW_LINE + INDENT + INDENT);
            xml.writeStartElement(PipelineFormat.PARAMETER);
            xml.writeAttribute(PipelineFormat.NAME, parameter.getKey().id());
            xml.writeCharacters(checked(parameter.getValue()));
            xml.writeEndElement();
        }
        xml.writeCharacters(NEW_LINE + INDENT);
        xml.writeEndElement();
    }

    /// Refuses a text that would make the file unreadable.
    private static String checked(final String text) throws XMLStreamException {
        final var wrong = text.codePoints().filter(character -> !isAllowed(character)).findFirst();
        if (wrong.isPresent()) {
            throw new XMLStreamException(String.format("U+%04X", wrong.getAsInt()));
        }
        return text;
    }

    /// Tells whether a character can be written and read again. A carriage return would become a line feed.
    private static boolean isAllowed(final int character) {
        return character == '\n' || character == '\t' || character >= ' ' && character < Character.MIN_SURROGATE
                || character > Character.MAX_SURROGATE && character != 0xFFFE && character != 0xFFFF;
    }
}
