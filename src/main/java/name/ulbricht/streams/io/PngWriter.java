package name.ulbricht.streams.io;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/// Writes an opaque picture in the PNG format, with 8 bits for each color.
public final class PngWriter {

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int BITS = 8;
    private static final int RGB = 2;

    private PngWriter() {
    }

    /// Writes a picture.
    ///
    /// @param width  the number of columns
    /// @param pixels the colors as `0xAARRGGBB`, row by row; their opacity is ignored
    /// @param output the stream to write to; it is not closed
    /// @throws IOException if the stream cannot be written
    public static void write(final int width, final int[] pixels, final OutputStream output) throws IOException {
        final var data = new DataOutputStream(output);
        data.write(SIGNATURE);

        final var header = new ByteArrayOutputStream();
        final var fields = new DataOutputStream(header);
        fields.writeInt(width);
        fields.writeInt(pixels.length / width);
        // the last three: the only compression and filter methods, and not interlaced
        fields.write(new byte[] {BITS, RGB, 0, 0, 0});
        writeChunk(data, "IHDR", header.toByteArray());

        writeChunk(data, "IDAT", compress(width, pixels));
        writeChunk(data, "IEND", new byte[0]);
        data.flush();
    }

    private static byte[] compress(final int width, final int[] pixels) throws IOException {
        final var compressed = new ByteArrayOutputStream();
        try (var deflater = new DeflaterOutputStream(compressed)) {
            // each row starts with the number of its filter: 0 for none
            final var row = new byte[1 + 3 * width];
            for (var start = 0; start < pixels.length; start += width) {
                for (var x = 0; x < width; x++) {
                    final var pixel = pixels[start + x];
                    row[1 + 3 * x] = (byte) (pixel >> 16);
                    row[2 + 3 * x] = (byte) (pixel >> 8);
                    row[3 + 3 * x] = (byte) pixel;
                }
                deflater.write(row);
            }
        }
        return compressed.toByteArray();
    }

    private static void writeChunk(final DataOutputStream data, final String type, final byte[] content)
            throws IOException {
        final var name = type.getBytes(StandardCharsets.US_ASCII);
        final var checksum = new CRC32();
        checksum.update(name);
        checksum.update(content);
        data.writeInt(content.length);
        data.write(name);
        data.write(content);
        data.writeInt((int) checksum.getValue());
    }
}
