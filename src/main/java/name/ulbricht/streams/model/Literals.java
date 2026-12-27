package name.ulbricht.streams.model;

/// Writes values as Java literals.
public final class Literals {

    private Literals() {
    }

    /// Returns a string literal.
    ///
    /// @param text the value
    /// @return the text in quotes, with everything escaped that needs it
    public static String quote(final String text) {
        final var literal = new StringBuilder("\"");
        for (final var c : text.toCharArray()) {
            switch (c) {
                case '"' -> literal.append("\\\"");
                case '\\' -> literal.append("\\\\");
                case '\n' -> literal.append("\\n");
                case '\r' -> literal.append("\\r");
                case '\t' -> literal.append("\\t");
                default -> literal.append(c < ' ' ? String.format("\\u%04x", (int) c) : String.valueOf(c));
            }
        }
        return literal.append('"').toString();
    }
}
