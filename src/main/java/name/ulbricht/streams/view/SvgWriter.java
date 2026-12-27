package name.ulbricht.streams.view;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Shape;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

/// Writes the content of a scene as SVG. It knows what the picture of a pipeline consists of: regions with one color
/// and the same border on all sides, texts of one line, lines, curves and polygons. Taken from the scene, they have the
/// colors of the style sheet.
final class SvgWriter {

    private static final String NAMESPACE = "http://www.w3.org/2000/svg";
    private static final String NEW_LINE = "\n";

    private final XMLStreamWriter xml;

    private SvgWriter(final XMLStreamWriter xml) {
        this.xml = xml;
    }

    /// Writes a scene.
    ///
    /// @param scene  the scene, with its layout done
    /// @param output the stream to write to; it is flushed but not closed
    /// @throws IOException if the stream cannot be written
    static void write(final Scene scene, final OutputStream output) throws IOException {
        final var writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
        try {
            final var xml = XMLOutputFactory.newFactory().createXMLStreamWriter(writer);
            new SvgWriter(xml).write(scene);
            xml.flush();
            writer.flush();
        } catch (final XMLStreamException e) {
            throw e.getCause() instanceof final IOException io ? io : new IOException(e);
        }
    }

    private void write(final Scene scene) throws XMLStreamException {
        this.xml.writeStartDocument("UTF-8", "1.0");
        this.xml.writeCharacters(NEW_LINE);
        this.xml.writeStartElement("svg");
        this.xml.writeDefaultNamespace(NAMESPACE);
        attribute("width", scene.getWidth());
        attribute("height", scene.getHeight());
        this.xml.writeAttribute("viewBox", "0 0 " + number(scene.getWidth()) + " " + number(scene.getHeight()));
        this.xml.writeCharacters(NEW_LINE);
        writeNode(scene.getRoot());
        this.xml.writeEndElement();
        this.xml.writeEndDocument();
    }

    private void writeNode(final Node node) throws XMLStreamException {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof final Region region) {
            writeRegion(region);
        } else if (node instanceof final Text text) {
            writeText(text);
        } else if (node instanceof final Shape shape) {
            writeShape(shape);
        }
        if (node instanceof final Parent parent) {
            for (final var child : parent.getChildrenUnmodifiable()) {
                writeNode(child);
            }
        }
    }

    private void writeRegion(final Region region) throws XMLStreamException {
        if (region.getBackground() != null) {
            for (final var fill : region.getBackground().getFills()) {
                writeFill(region, fill);
            }
        }
        if (region.getBorder() != null) {
            for (final var stroke : region.getBorder().getStrokes()) {
                writeBorder(region, stroke);
            }
        }
    }

    private void writeFill(final Region region, final BackgroundFill fill) throws XMLStreamException {
        if (isVisible(fill.getFill())) {
            startRectangle(region, fill.getInsets(), 0, fill.getRadii());
            color("fill", fill.getFill());
            end();
        }
    }

    private void writeBorder(final Region region, final BorderStroke stroke) throws XMLStreamException {
        final var style = stroke.getTopStyle();
        if (style == BorderStrokeStyle.NONE || !isVisible(stroke.getTopStroke())) {
            return;
        }
        final var width = stroke.getWidths().getTop();
        // SVG draws the stroke on the edge of the rectangle
        final var inset = switch (style.getType()) {
            case INSIDE -> width / 2;
            case OUTSIDE -> -width / 2;
            case CENTERED -> 0;
        };
        startRectangle(region, stroke.getInsets(), inset, stroke.getRadii());
        this.xml.writeAttribute("fill", "none");
        stroke(stroke.getTopStroke(), width, style.getDashArray());
        end();
    }

    private void startRectangle(final Region region, final Insets insets, final double inset, final CornerRadii radii)
            throws XMLStreamException {
        final var place = region.localToScene(insets.getLeft() + inset, insets.getTop() + inset);
        final var width = region.getWidth() - insets.getLeft() - insets.getRight() - 2 * inset;
        final var height = region.getHeight() - insets.getTop() - insets.getBottom() - 2 * inset;
        this.xml.writeStartElement("rect");
        attribute("x", place.getX());
        attribute("y", place.getY());
        attribute("width", width);
        attribute("height", height);
        final var radius = Math.min(radii.getTopLeftHorizontalRadius() - inset, Math.min(width, height) / 2);
        if (radius > 0) {
            attribute("rx", radius);
        }
    }

    private void writeText(final Text text) throws XMLStreamException {
        if (text.getText().isEmpty()) {
            return;
        }
        final var bounds = text.getLayoutBounds();
        final var start = text.localToScene(bounds.getMinX(), bounds.getMinY() + text.getBaselineOffset());
        this.xml.writeStartElement("text");
        attribute("x", start.getX());
        attribute("y", start.getY());
        this.xml.writeAttribute("font-family", family(text.getFont()));
        attribute("font-size", text.getFont().getSize());
        if (text.getFont().getStyle().contains("Bold")) {
            this.xml.writeAttribute("font-weight", "bold");
        }
        // with another font, the text still fits into its place
        attribute("textLength", bounds.getWidth());
        this.xml.writeAttribute("lengthAdjust", "spacingAndGlyphs");
        this.xml.writeAttribute("xml:space", "preserve");
        color("fill", text.getFill());
        this.xml.writeCharacters(valid(text.getText()));
        end();
    }

    private void writeShape(final Shape shape) throws XMLStreamException {
        switch (shape) {
            case final Line line -> {
                this.xml.writeStartElement("path");
                this.xml.writeAttribute("d", "M" + point(line, line.getStartX(), line.getStartY())
                        + " L" + point(line, line.getEndX(), line.getEndY()));
            }
            case final CubicCurve curve -> {
                this.xml.writeStartElement("path");
                this.xml.writeAttribute("d", "M" + point(curve, curve.getStartX(), curve.getStartY())
                        + " C" + point(curve, curve.getControlX1(), curve.getControlY1())
                        + " " + point(curve, curve.getControlX2(), curve.getControlY2())
                        + " " + point(curve, curve.getEndX(), curve.getEndY()));
            }
            case final Polygon polygon -> {
                this.xml.writeStartElement("polygon");
                final var points = new StringBuilder();
                for (var i = 0; i < polygon.getPoints().size(); i += 2) {
                    points.append(i == 0 ? "" : " ")
                            .append(point(polygon, polygon.getPoints().get(i), polygon.getPoints().get(i + 1)));
                }
                this.xml.writeAttribute("points", points.toString());
            }
            default -> throw new IllegalArgumentException("Unknown shape " + shape);
        }
        if (isVisible(shape.getFill())) {
            color("fill", shape.getFill());
        } else {
            this.xml.writeAttribute("fill", "none");
        }
        if (isVisible(shape.getStroke())) {
            stroke(shape.getStroke(), shape.getStrokeWidth(), shape.getStrokeDashArray());
        }
        end();
    }

    private void end() throws XMLStreamException {
        this.xml.writeEndElement();
        this.xml.writeCharacters(NEW_LINE);
    }

    private void stroke(final Paint paint, final double width, final List<Double> dashes) throws XMLStreamException {
        color("stroke", paint);
        attribute("stroke-width", width);
        if (!dashes.isEmpty()) {
            this.xml.writeAttribute("stroke-dasharray",
                    dashes.stream().map(SvgWriter::number).collect(Collectors.joining(" ")));
        }
    }

    private void color(final String name, final Paint paint) throws XMLStreamException {
        if (!(paint instanceof final Color color)) {
            throw new IllegalArgumentException("Not a single color: " + paint);
        }
        this.xml.writeAttribute(name, "#%02x%02x%02x".formatted(Math.round(color.getRed() * 255),
                Math.round(color.getGreen() * 255), Math.round(color.getBlue() * 255)));
        if (!color.isOpaque()) {
            attribute(name + "-opacity", color.getOpacity());
        }
    }

    private void attribute(final String name, final double value) throws XMLStreamException {
        this.xml.writeAttribute(name, number(value));
    }

    private static boolean isVisible(final Paint paint) {
        return paint != null && !(paint instanceof final Color color && color.getOpacity() == 0);
    }

    private static String point(final Shape shape, final double x, final double y) {
        final Point2D place = shape.localToScene(x, y);
        return number(place.getX()) + "," + number(place.getY());
    }

    /// Writes a number with at most two decimal places.
    private static String number(final double value) {
        final var rounded = Math.round(value * 100) / 100.0;
        return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
    }

    private static String family(final Font font) {
        // JavaFX hides the name of the default font
        return font.getFamily().equals(Font.getDefault().getFamily()) ? "'Segoe UI', system-ui, sans-serif"
                : "'" + font.getFamily() + "', monospace";
    }

    /// Replaces the characters that XML cannot contain; the lines of any file can have them.
    private static String valid(final String text) {
        return text.codePoints().map(character -> isAllowed(character) ? character : 0xFFFD)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
    }

    private static boolean isAllowed(final int character) {
        if (Character.isSupplementaryCodePoint(character)) {
            return true;
        }
        return character >= ' ' && !Character.isSurrogate((char) character) && character != 0xFFFE
                && character != 0xFFFF;
    }
}
