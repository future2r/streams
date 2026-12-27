import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

/// Generates the application icon of Streams: colored elements that flow through a pipe on a blue rounded square.
///
/// Run it from the project root with `java tools/IconGenerator.java`. It overwrites the window icons
/// `app-<size>.png` in the resources and the icons jpackage uses for Windows (ICO), Linux (PNG) and
/// macOS (ICNS). Every size is drawn on its own with Java2D, so small sizes can be simplified.
public final class IconGenerator {

    /// The directory of the window icons, loaded by the application at runtime.
    private static final Path WINDOW_ICON_DIRECTORY = Path.of("src/main/resources/name/ulbricht/streams/icons");

    /// The Windows icon for jpackage.
    private static final Path ICO_FILE = Path.of("src/packaging/windows/streams.ico");

    /// The Linux icon for jpackage.
    private static final Path LINUX_PNG_FILE = Path.of("src/packaging/linux/streams.png");

    /// The macOS icon for jpackage.
    private static final Path ICNS_FILE = Path.of("src/packaging/macos/streams.icns");

    /// The sizes of the window icons.
    private static final int[] WINDOW_ICON_SIZES = {16, 20, 24, 32, 40, 48, 64, 128, 256};

    /// The sizes in the Windows icon.
    private static final int[] ICO_SIZES = {16, 20, 24, 32, 40, 48, 64, 256};

    /// The size of the Linux icon.
    private static final int LINUX_PNG_SIZE = 256;

    /// The sizes in the macOS icon, each with the type of its entry in `ICNS_TYPES`.
    private static final int[] ICNS_SIZES = {16, 32, 64, 128, 256, 512, 1024};

    /// The entry types of the macOS icon, all of them holding PNG data.
    private static final String[] ICNS_TYPES = {"icp4", "icp5", "icp6", "ic07", "ic08", "ic09", "ic10"};

    private IconGenerator() {
    }

    /// Writes all icon files.
    ///
    /// @param args not used
    /// @throws IOException if a file cannot be written
    public static void main(final String[] args) throws IOException {
        for (final var size : WINDOW_ICON_SIZES) {
            writePng(WINDOW_ICON_DIRECTORY.resolve("app-" + size + ".png"), size);
        }
        writeIco(ICO_FILE, ICO_SIZES);
        writePng(LINUX_PNG_FILE, LINUX_PNG_SIZE);
        writeIcns(ICNS_FILE, ICNS_SIZES, ICNS_TYPES);
    }

    /// Draws the motif: a pipe from left to right that ends in an arrow, with colored elements on it. Up to 24 pixels
    /// there are two elements, above that three.
    ///
    /// @param g the graphics to draw on, with antialiasing on and a transparent background
    /// @param size the width and height of the icon in pixels
    private static void draw(final Graphics2D g, final int size) {
        // Background: a rounded square with a vertical gradient
        final var inset = size * 0.03;
        final var extent = size - 2 * inset;
        g.setPaint(new GradientPaint(0, (float) inset, new Color(0x0E7FB4), 0, (float) (size - inset),
                new Color(0x07425F)));
        g.fill(new RoundRectangle2D.Double(inset, inset, extent, extent, size * 0.44, size * 0.44));

        final var center = size / 2.0;
        final var head = size * 0.13;
        g.setColor(new Color(0xDCEDF6));
        g.setStroke(new BasicStroke((float) Math.max(1.5, size * 0.06), BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(size * 0.1, center, size * 0.82, center));
        final var arrow = new Path2D.Double();
        arrow.moveTo(size * 0.78, center - head);
        arrow.lineTo(size * 0.93, center);
        arrow.lineTo(size * 0.78, center + head);
        arrow.closePath();
        g.fill(arrow);

        final var colors = new Color[] {new Color(0xFFB870), new Color(0x8FDCB0), new Color(0xF7A6C4)};
        final var count = size > 24 ? 3 : 2;
        final var diameter = size * (count == 3 ? 0.2 : 0.27);
        final var step = size * (count == 3 ? 0.225 : 0.32);
        for (var index = 0; index < count; index++) {
            g.setColor(colors[index]);
            g.fill(new Ellipse2D.Double(size * 0.1 + index * step, center - diameter / 2, diameter, diameter));
        }
    }

    /// Draws the icon in one size.
    ///
    /// @param size the width and height in pixels
    /// @return the icon with a transparent background
    private static BufferedImage render(final int size) {
        final var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        final var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            draw(g, size);
        } finally {
            g.dispose();
        }
        return image;
    }

    /// Draws the icon in one size and encodes it as PNG.
    ///
    /// @param size the width and height in pixels
    /// @return the PNG data
    /// @throws IOException if the image cannot be encoded
    private static byte[] encodePng(final int size) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        ImageIO.write(render(size), "png", bytes);
        return bytes.toByteArray();
    }

    /// Writes the icon in one size as a PNG file.
    ///
    /// @param file the file to write
    /// @param size the width and height in pixels
    /// @throws IOException if the file cannot be written
    private static void writePng(final Path file, final int size) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, encodePng(size));
    }

    /// Writes a Windows icon whose entries are PNG images.
    ///
    /// @param file the file to write
    /// @param sizes the sizes of the entries in pixels, at most 256
    /// @throws IOException if the file cannot be written
    private static void writeIco(final Path file, final int[] sizes) throws IOException {
        final var pngs = new byte[sizes.length][];
        var length = 6 + 16 * sizes.length;
        for (var index = 0; index < sizes.length; index++) {
            pngs[index] = encodePng(sizes[index]);
            length += pngs[index].length;
        }
        final var buffer = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);
        var offset = 6 + 16 * sizes.length;
        for (var index = 0; index < sizes.length; index++) {
            // A width or height of 256 is stored as 0
            final var dimension = (byte) (sizes[index] & 0xFF);
            buffer.put(dimension).put(dimension).put((byte) 0).put((byte) 0);
            buffer.putShort((short) 1).putShort((short) 32);
            buffer.putInt(pngs[index].length).putInt(offset);
            offset += pngs[index].length;
        }
        for (final var png : pngs) {
            buffer.put(png);
        }
        Files.createDirectories(file.getParent());
        Files.write(file, buffer.array());
    }

    /// Writes a macOS icon whose entries are PNG images.
    ///
    /// @param file the file to write
    /// @param sizes the sizes of the entries in pixels
    /// @param types the four-character type of each entry
    /// @throws IOException if the file cannot be written
    private static void writeIcns(final Path file, final int[] sizes, final String[] types) throws IOException {
        final var entries = new ByteArrayOutputStream();
        for (var index = 0; index < sizes.length; index++) {
            final var png = encodePng(sizes[index]);
            entries.write(types[index].getBytes(StandardCharsets.US_ASCII));
            entries.write(ByteBuffer.allocate(4).putInt(8 + png.length).array());
            entries.write(png);
        }
        final var icns = new ByteArrayOutputStream();
        icns.write("icns".getBytes(StandardCharsets.US_ASCII));
        icns.write(ByteBuffer.allocate(4).putInt(8 + entries.size()).array());
        entries.writeTo(icns);
        Files.createDirectories(file.getParent());
        Files.write(file, icns.toByteArray());
    }
}
