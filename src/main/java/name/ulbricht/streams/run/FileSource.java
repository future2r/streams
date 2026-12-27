package name.ulbricht.streams.run;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import name.ulbricht.streams.model.SampleFiles;

/// Reads the beginning of a file as the elements of a source. Files of any size are possible, because nothing is read
/// that is not shown.
final class FileSource {

    private FileSource() {
    }

    /// Reads the lines of a UTF-8 file.
    ///
    /// @param path      the file, empty for the sample file
    /// @param maxLines  the number of lines after which reading ends
    /// @param maxLength the length of a line after which reading ends
    static List<String> lines(final String path, final int maxLines, final int maxLength) throws IOException {
        try (var reader = path.isEmpty() ? new BufferedReader(new StringReader(SampleFiles.TEXT))
                : Files.newBufferedReader(Path.of(path))) {
            return lines(reader, maxLines, maxLength);
        }
    }

    private static List<String> lines(final Reader reader, final int maxLines, final int maxLength)
            throws IOException {
        final var lines = new ArrayList<String>();
        final var line = new StringBuilder();
        var afterCarriageReturn = false;
        while (lines.size() < maxLines) {
            final var character = reader.read();
            if (character == '\n' && afterCarriageReturn) {
                afterCarriageReturn = false;
                continue;
            }
            afterCarriageReturn = character == '\r';
            if (character == '\n' || character == '\r') {
                lines.add(line.toString());
                line.setLength(0);
                continue;
            }
            if (character >= 0) {
                line.append((char) character);
            }
            if (character < 0 || line.length() == maxLength) {
                if (!line.isEmpty()) {
                    lines.add(line.toString());
                }
                break;
            }
        }
        return lines;
    }

    /// Reads bytes as numbers from 0 to 255.
    ///
    /// @param path     the file, empty for the sample file
    /// @param maxBytes the number of bytes after which reading ends
    static List<Integer> bytes(final String path, final int maxBytes) throws IOException {
        final byte[] bytes;
        if (path.isEmpty()) {
            bytes = SampleFiles.binary();
        } else {
            try (var input = Files.newInputStream(Path.of(path))) {
                bytes = input.readNBytes(maxBytes);
            }
        }
        return IntStream.range(0, bytes.length).mapToObj(i -> bytes[i] & 0xFF).toList();
    }

    /// Returns a message that tells what is wrong: those of the exceptions are often only a path or a number.
    static String messageOf(final IOException exception) {
        return switch (exception) {
            case final NoSuchFileException e -> "NoSuchFileException: " + e.getMessage();
            case CharacterCodingException _ -> "MalformedInputException: not UTF-8";
            default -> exception.getClass().getSimpleName() + ": " + exception.getMessage();
        };
    }
}
