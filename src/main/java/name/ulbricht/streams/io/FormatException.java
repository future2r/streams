package name.ulbricht.streams.io;

import java.io.Serial;
import java.util.List;

/// A file is no pipeline that this version can read. The view shows the localized text of the [Problem] with its
/// arguments.
public final class FormatException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /// What is wrong with the file.
    public enum Problem {

        /// The file is not well-formed XML; argument: the detail of the XML parser.
        NOT_XML,

        /// The root element is another one.
        NOT_A_PIPELINE,

        /// The file was written by a newer version; argument: its format version.
        NEWER_VERSION,

        /// An element is not part of the format; argument: its name.
        UNKNOWN_ELEMENT,

        /// A required attribute is missing; arguments: the element and the attribute.
        MISSING_ATTRIBUTE,

        /// The version is not a number; argument: its value.
        INVALID_VERSION,

        /// There is no such operation; argument: its id.
        UNKNOWN_OPERATION,

        /// The operation has no such parameter; arguments: the operation and the parameter.
        UNKNOWN_PARAMETER,

        /// A source is not at the beginning or a terminal operation not at the end; argument: the operation.
        WRONG_PLACE,

        /// There are too many stations; argument: the number that is allowed.
        TOO_MANY_STATIONS
    }

    /// What is wrong.
    private final Problem problem;

    /// The values for the placeholders of the text.
    private final transient List<String> arguments;

    /// The line of the problem, or 0 if unknown.
    private final int line;

    /// Creates the exception.
    ///
    /// @param problem   what is wrong
    /// @param line      the line in the file, or 0 if unknown
    /// @param arguments the values for the placeholders of the text
    public FormatException(final Problem problem, final int line, final String... arguments) {
        super(problem + " in line " + line + ": " + String.join(", ", arguments));
        this.problem = problem;
        this.line = line;
        this.arguments = List.of(arguments);
    }

    /// Returns what is wrong.
    ///
    /// @return the problem
    public Problem problem() {
        return this.problem;
    }

    /// Returns the values for the placeholders of the text.
    ///
    /// @return the arguments
    public List<String> arguments() {
        return this.arguments;
    }

    /// Returns the line of the problem.
    ///
    /// @return the line, from 1, or 0 if unknown
    public int line() {
        return this.line;
    }
}
