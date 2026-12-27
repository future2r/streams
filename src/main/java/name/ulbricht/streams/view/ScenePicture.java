package name.ulbricht.streams.view;

import java.io.IOException;
import java.io.OutputStream;

import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelFormat;
import javafx.scene.transform.Transform;

import name.ulbricht.streams.io.PngWriter;

/// The content of a scene that is not shown in a window.
///
/// @param scene the scene, with its layout done
record ScenePicture(Scene scene) implements Picture {

    /// How much larger the pixel graphic is, so that it stays sharp in print.
    private static final double SCALE = 2;

    /// The number of pixels a very long pipeline may take: they all have to fit into the memory.
    private static final double MAX_PIXELS = 30_000_000;

    @Override
    public void write(final Format format, final OutputStream output) throws IOException {
        if (format == Format.SVG) {
            SvgWriter.write(this.scene, output);
        } else {
            writePng(output);
        }
    }

    private void writePng(final OutputStream output) throws IOException {
        final var scale = Math.min(SCALE, Math.sqrt(MAX_PIXELS / (this.scene.getWidth() * this.scene.getHeight())));
        final var parameters = new SnapshotParameters();
        parameters.setTransform(Transform.scale(scale, scale));
        final var image = this.scene.getRoot().snapshot(parameters, null);
        final var width = (int) image.getWidth();
        final var height = (int) image.getHeight();
        final var pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
        PngWriter.write(width, pixels, output);
    }
}
