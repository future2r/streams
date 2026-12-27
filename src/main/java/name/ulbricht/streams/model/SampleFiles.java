package name.ulbricht.streams.model;

import java.util.HexFormat;

/// The content of the files that stand in for a file source without a path.
public final class SampleFiles {

    /// The name of the text file.
    public static final String TEXT_NAME = "sample.txt";

    /// The name of the binary file.
    public static final String BINARY_NAME = "sample.png";

    /// The content of the text file.
    public static final String TEXT = """
            Streams are lazy.
            They only work
            when someone asks for a result.

            A stream can be used only once.
            Then it is closed,
            and you need a new one.
            """;

    /// The content of the binary file as hexadecimal digits: a picture with a single pixel.
    public static final String BINARY_DIGITS = "89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c489"
            + "0000000d49444154789c6360000002000001e221bc330000000049454e44ae426082";

    private SampleFiles() {
    }

    /// Returns the content of the binary file.
    ///
    /// @return the bytes
    public static byte[] binary() {
        return HexFormat.of().parseHex(BINARY_DIGITS);
    }
}
