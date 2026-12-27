package name.ulbricht.streams.io;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import name.ulbricht.streams.io.FormatException.Problem;
import name.ulbricht.streams.model.Description;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;

/// Reads a pipeline from its XML file. Values that the user could have typed are accepted even if they are not valid.
public final class PipelineReader {

    private final XMLStreamReader xml;

    private PipelineReader(final XMLStreamReader xml) {
        this.xml = xml;
    }

    /// Reads a pipeline.
    ///
    /// @param input the content of the file; it is not closed
    /// @return the pipeline
    /// @throws FormatException if the content is no pipeline that this version can read
    /// @throws IOException     if the input cannot be read
    public static Pipeline read(final InputStream input) throws FormatException, IOException {
        final var factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        try {
            final var xml = factory.createXMLStreamReader(input);
            try {
                return new PipelineReader(xml).readPipeline();
            } finally {
                xml.close();
            }
        } catch (final XMLStreamException e) {
            if (e.getCause() instanceof final IOException io) {
                throw io;
            }
            throw new FormatException(Problem.NOT_XML, e.getLocation() == null ? 0 : e.getLocation().getLineNumber(),
                    String.valueOf(e.getMessage()));
        }
    }

    private Pipeline readPipeline() throws XMLStreamException, FormatException {
        this.xml.nextTag();
        if (!this.xml.getLocalName().equals(PipelineFormat.ROOT)) {
            throw error(Problem.NOT_A_PIPELINE);
        }
        checkVersion(attribute(PipelineFormat.VERSION_ATTRIBUTE));
        final var parallel = Boolean.parseBoolean(this.xml.getAttributeValue(null, PipelineFormat.PARALLEL));
        final var descriptions = new LinkedHashMap<String, String>();
        final var stations = new ArrayList<Station>();
        while (this.xml.nextTag() == XMLStreamConstants.START_ELEMENT) {
            if (this.xml.getLocalName().equals(PipelineFormat.DESCRIPTION)) {
                final var language = this.xml.getAttributeValue(XMLConstants.XML_NS_URI, PipelineFormat.LANGUAGE);
                descriptions.put(language == null ? Description.ANY_LANGUAGE : language, this.xml.getElementText());
            } else {
                expect(PipelineFormat.STATION);
                stations.add(readStation(readOperation(stations)));
            }
        }
        return new Pipeline(stations, parallel, new Description(descriptions));
    }

    /// Reads the operation of a station and checks whether it can follow the stations before it.
    private Operation readOperation(final List<Station> before) throws FormatException {
        if (before.size() == Pipeline.MAX_STATIONS) {
            throw error(Problem.TOO_MANY_STATIONS, String.valueOf(Pipeline.MAX_STATIONS));
        }
        final var id = attribute(PipelineFormat.OPERATION);
        final var operation = Operation.find(id).orElseThrow(() -> error(Problem.UNKNOWN_OPERATION, id));
        if (!before.isEmpty() && (operation.isSource() || before.getLast().operation().isTerminal())) {
            throw error(Problem.WRONG_PLACE, id);
        }
        return operation;
    }

    private void checkVersion(final String text) throws FormatException {
        final int version;
        try {
            version = Integer.parseInt(text.strip());
        } catch (NumberFormatException _) {
            throw error(Problem.INVALID_VERSION, text);
        }
        if (version > PipelineFormat.VERSION) {
            throw error(Problem.NEWER_VERSION, text);
        }
    }

    private Station readStation(final Operation operation) throws XMLStreamException, FormatException {
        final var parameters = new EnumMap<Parameter, String>(Parameter.class);
        while (this.xml.nextTag() == XMLStreamConstants.START_ELEMENT) {
            expect(PipelineFormat.PARAMETER);
            final var name = attribute(PipelineFormat.NAME);
            final var parameter = Parameter.find(name).filter(operation.defaults()::containsKey)
                    .orElseThrow(() -> error(Problem.UNKNOWN_PARAMETER, operation.id(), name));
            parameters.put(parameter, this.xml.getElementText());
        }
        return new Station(operation, parameters);
    }

    private void expect(final String element) throws FormatException {
        if (!this.xml.getLocalName().equals(element)) {
            throw error(Problem.UNKNOWN_ELEMENT, this.xml.getLocalName());
        }
    }

    private String attribute(final String name) throws FormatException {
        final var value = this.xml.getAttributeValue(null, name);
        if (value == null) {
            throw error(Problem.MISSING_ATTRIBUTE, this.xml.getLocalName(), name);
        }
        return value;
    }

    private FormatException error(final Problem problem, final String... arguments) {
        return new FormatException(problem, this.xml.getLocation().getLineNumber(), arguments);
    }
}
