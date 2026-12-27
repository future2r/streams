package name.ulbricht.streams.view;

import java.util.Arrays;
import java.util.Locale;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.model.Operation;

/// The operations to choose from, in their groups. A click adds one to the pipeline.
public final class PalettePane extends VBox {

    /// Creates an empty palette.
    public PalettePane() {
        getStyleClass().add("palette");
    }

    /// Fills the palette.
    ///
    /// @param viewModel gets the chosen operations
    void bind(final MainViewModel viewModel) {
        for (final var group : Operation.Group.values()) {
            final var heading = new Label(Messages.format("palette." + group.name()));
            heading.getStyleClass().add("heading");
            final var entries = new VBox(heading);
            entries.getStyleClass().add("palette-group");
            Arrays.stream(Operation.values()).filter(operation -> operation.group() == group)
                    .map(operation -> entry(operation, viewModel)).forEach(entries.getChildren()::add);
            getChildren().add(entries);
        }
    }

    private static Button entry(final Operation operation, final MainViewModel viewModel) {
        final var button = new Button(operation.isSource() ? Messages.format("source." + operation.id())
                : operation.javaName());
        button.setMnemonicParsing(false);
        if (!operation.isSource()) {
            button.setFont(Fonts.code());
        }
        button.getStyleClass().addAll("palette-entry", operation.group().name().toLowerCase(Locale.ROOT));
        button.setMaxWidth(Double.MAX_VALUE);
        final var tooltip = new Tooltip(operation.javaName() + "\n" + Messages.format("explanation." + operation.id()));
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(400);
        button.setTooltip(tooltip);
        button.setOnAction(_ -> viewModel.add(operation));
        viewModel.addableProperty().subscribe(addable -> button.setDisable(!addable.contains(operation)));
        return button;
    }
}
