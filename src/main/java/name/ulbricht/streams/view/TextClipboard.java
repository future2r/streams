package name.ulbricht.streams.view;

/// Takes texts to paste elsewhere. The view uses the system clipboard; tests use a field.
@FunctionalInterface
public interface TextClipboard {

    /// Puts a text on the clipboard.
    ///
    /// @param text the text
    void setText(String text);
}
