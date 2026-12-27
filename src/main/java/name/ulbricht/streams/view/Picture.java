package name.ulbricht.streams.view;

import java.io.IOException;
import java.io.OutputStream;

/// The picture of the pipeline, to be exported. The view draws it; tests use a text.
public interface Picture {

    /// The formats of the files.
    enum Format {

        /// Pixels.
        PNG(".png"),

        /// Shapes and texts, sharp at every size.
        SVG(".svg");

        private final String extension;

        Format(final String extension) {
            this.extension = extension;
        }

        /// Returns the extension of the files.
        ///
        /// @return the extension with its dot
        public String extension() {
            return this.extension;
        }
    }

    /// Writes the picture.
    ///
    /// @param format the format
    /// @param output the stream to write to; it is not closed
    /// @throws IOException if the stream cannot be written
    void write(Format format, OutputStream output) throws IOException;
}
