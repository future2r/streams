package name.ulbricht.streams.view;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import javafx.application.Platform;
import javafx.scene.image.WritableImage;

/// Runs tests on the JavaFX thread. JavaFX uses its headless platform (`test.jvm.options` in the POM), so the
/// tests need no display and open no window.
final class Fx {

    private static final CompletableFuture<Void> STARTED = new CompletableFuture<>();

    static {
        Platform.setImplicitExit(false);
        Platform.startup(() -> STARTED.complete(null));
    }

    private Fx() {
    }

    /// Runs an action on the JavaFX thread and waits for its result.
    static <T> T call(final Callable<T> action) throws Exception {
        STARTED.get(30, TimeUnit.SECONDS);
        final var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                result.complete(action.call());
            } catch (final Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(60, TimeUnit.SECONDS);
    }

    /// Runs an action on the JavaFX thread and waits until it is done.
    static void run(final Runnable action) throws Exception {
        call(() -> {
            action.run();
            return null;
        });
    }

    /// Writes an image as a PNG file.
    static void write(final WritableImage image, final Path file) throws Exception {
        final var width = (int) image.getWidth();
        final var height = (int) image.getHeight();
        final var copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (var y = 0; y < height; y++) {
            for (var x = 0; x < width; x++) {
                copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        final var target = file.toAbsolutePath();
        Files.createDirectories(target.getParent());
        ImageIO.write(copy, "png", target.toFile());
    }
}
