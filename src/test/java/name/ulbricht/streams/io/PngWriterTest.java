package name.ulbricht.streams.io;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PngWriterTest {

    @Test
    void otherProgramsReadTheSamePixels() throws IOException {
        final var pixels = new int[] {0xFF000000, 0xFFFFFFFF, 0xFF123456, 0xFF80FF01, 0xFF00007F, 0xFFFE0000};
        final var output = new ByteArrayOutputStream();

        PngWriter.write(3, pixels, output);

        final var image = ImageIO.read(new ByteArrayInputStream(output.toByteArray()));
        assertEquals(3, image.getWidth());
        assertEquals(2, image.getHeight());
        assertArrayEquals(pixels, image.getRGB(0, 0, 3, 2, null, 0, 3));
    }
}
