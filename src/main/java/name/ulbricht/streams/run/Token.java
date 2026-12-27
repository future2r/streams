package name.ulbricht.streams.run;

import java.util.List;

/// An element on its way through a pipeline. Two tokens are equal if their values are, so that `distinct` treats them
/// like the values themselves; [#id()] tells them apart.
///
/// @param id      the number of the token, unique in a recording
/// @param value   the value
/// @param origins the positions in the source of the elements it was made from
/// @param inputs  the ids of the tokens it was made from, empty for an element of the source
public record Token(int id, Object value, List<Integer> origins, List<Integer> inputs) {

    /// Copies the lists.
    public Token {
        origins = List.copyOf(origins);
        inputs = List.copyOf(inputs);
    }

    @Override
    public boolean equals(final Object other) {
        return other instanceof final Token token && this.value.equals(token.value);
    }

    @Override
    public int hashCode() {
        return this.value.hashCode();
    }
}
