package name.ulbricht.streams.view;

import java.util.List;

import javafx.scene.text.Font;

/// Chooses fonts.
final class Fonts {

    /// The first installed font for code, better readable than the default one of JavaFX.
    static final String CODE_FAMILY = List.of("Consolas", "Menlo", "DejaVu Sans Mono").stream()
            .filter(Font.getFamilies()::contains).findFirst().orElse("monospace");

    private Fonts() {
    }

    /// Returns the font for code in the normal size.
    static Font code() {
        return Font.font(CODE_FAMILY, Font.getDefault().getSize() * 1.05);
    }
}
