package name.ulbricht.streams;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

/// Checks the icons written by `tools/IconGenerator.java`: the window icons in the resources and the icons
/// for jpackage in `src/packaging`. All of them are read with `ImageIO`, so no display is needed.
class AppIconsTest {

    private static final Path PACKAGING = Path.of("src/packaging");

    @Test
    void everyWindowIconExistsAndHasItsSize() throws IOException {
        final var resources = AppIcons.resources();
        assertEquals(AppIcons.SIZES.size(), resources.size());
        for (var index = 0; index < resources.size(); index++) {
            final int size = AppIcons.SIZES.get(index);
            final var image = ImageIO.read(resources.get(index));
            assertNotNull(image, "app-" + size + ".png");
            assertEquals(size, image.getWidth(), "app-" + size + ".png");
            assertEquals(size, image.getHeight(), "app-" + size + ".png");
        }
    }

    @Test
    void windowsIconHoldsAllSizes() throws IOException {
        final var buffer = ByteBuffer.wrap(Files.readAllBytes(PACKAGING.resolve("windows/streams.ico")))
                .order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(0, buffer.getShort(0));
        assertEquals(1, buffer.getShort(2));
        final var count = buffer.getShort(4);
        final var sizes = new ArrayList<Integer>();
        for (var index = 0; index < count; index++) {
            final var entry = 6 + 16 * index;
            // A width of 256 is stored as 0
            final var width = buffer.get(entry) == 0 ? 256 : Byte.toUnsignedInt(buffer.get(entry));
            final var image = decode(buffer, buffer.getInt(entry + 12), buffer.getInt(entry + 8));
            assertEquals(width, image.getWidth());
            assertEquals(width, image.getHeight());
            sizes.add(width);
        }
        assertEquals(List.of(16, 20, 24, 32, 40, 48, 64, 256), sizes);
    }

    @Test
    void linuxIconHasItsSize() throws IOException {
        final var image = ImageIO.read(PACKAGING.resolve("linux/streams.png").toFile());
        assertNotNull(image);
        assertEquals(256, image.getWidth());
        assertEquals(256, image.getHeight());
    }

    @Test
    void macosIconHoldsAllSizes() throws IOException {
        final var buffer = ByteBuffer.wrap(Files.readAllBytes(PACKAGING.resolve("macos/streams.icns")));
        assertEquals("icns", type(buffer, 0));
        assertEquals(buffer.capacity(), buffer.getInt(4));
        final var types = new ArrayList<String>();
        final var sizes = new ArrayList<Integer>();
        var offset = 8;
        while (offset < buffer.capacity()) {
            final var length = buffer.getInt(offset + 4);
            final var image = decode(buffer, offset + 8, length - 8);
            assertEquals(image.getWidth(), image.getHeight());
            types.add(type(buffer, offset));
            sizes.add(image.getWidth());
            offset += length;
        }
        assertEquals(buffer.capacity(), offset);
        assertArrayEquals(new String[] {"icp4", "icp5", "icp6", "ic07", "ic08", "ic09", "ic10"},
                types.toArray(String[]::new));
        assertEquals(List.of(16, 32, 64, 128, 256, 512, 1024), sizes);
    }

    private static String type(final ByteBuffer buffer, final int offset) {
        final var bytes = new byte[4];
        buffer.get(offset, bytes);
        return new String(bytes, StandardCharsets.US_ASCII);
    }

    private static BufferedImage decode(final ByteBuffer buffer, final int offset, final int length)
            throws IOException {
        final var bytes = new byte[length];
        buffer.get(offset, bytes);
        final var image = ImageIO.read(new ByteArrayInputStream(bytes));
        assertNotNull(image, "embedded PNG at " + offset);
        return image;
    }
}
