package name.ulbricht.streams.view;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.diagram.TrackTexts;
import name.ulbricht.streams.model.Characteristic;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.run.Track;

/// Shows the selected station and lets the user change its parameters; without one, it shows the
/// description of the pipeline, which can be changed too. Above that is the way of the tracked element. The fields are
/// made for the station; everything else is in the FXML file.
public final class PropertiesPane extends VBox {

    private static final PseudoClass WRONG = PseudoClass.getPseudoClass("wrong");
    private static final PseudoClass LOST = PseudoClass.getPseudoClass("lost");

    @FXML
    private VBox trackBox;
    @FXML
    private Label trackTitleLabel;
    @FXML
    private VBox trackLinesBox;
    @FXML
    private VBox hintBox;
    @FXML
    private TextArea descriptionArea;
    @FXML
    private VBox contentBox;
    @FXML
    private Label titleLabel;
    @FXML
    private Label groupLabel;
    @FXML
    private VBox fieldsBox;
    @FXML
    private Label problemLabel;
    @FXML
    private Label explanationLabel;
    @FXML
    private VBox characteristicsBox;
    @FXML
    private FlowPane characteristicsPane;
    @FXML
    private Label lostLabel;
    @FXML
    private Label typesLabel;
    @FXML
    private Button backButton;
    @FXML
    private Button forwardButton;

    private MainViewModel viewModel;
    private List<Editor> editors = List.of();

    /// Whether a change comes from the view model and not from the user.
    private boolean updating;

    /// Creates the pane.
    public PropertiesPane() {
        Fxml.loadInto(this);
        this.titleLabel.setFont(Fonts.code());
        this.typesLabel.setFont(Fonts.code());
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
    }

    /// Shows the selected station of a view model from now on.
    ///
    /// @param newViewModel the view model
    void bind(final MainViewModel newViewModel) {
        this.viewModel = newViewModel;
        this.backButton.disableProperty().bind(newViewModel.movableBackProperty().not());
        this.forwardButton.disableProperty().bind(newViewModel.movableForwardProperty().not());
        newViewModel.descriptionProperty().subscribe(this::showDescription);
        this.descriptionArea.textProperty().subscribe((_, text) -> {
            if (!this.updating) {
                newViewModel.setDescription(text);
            }
        });
        newViewModel.detailsProperty().subscribe(this::show);
        newViewModel.trackProperty().subscribe(this::showTrack);
    }

    private void showDescription(final String description) {
        if (!this.descriptionArea.getText().equals(description)) {
            this.updating = true;
            try {
                this.descriptionArea.setText(description);
                // while the user is typing, the next character belongs behind the text
                if (this.descriptionArea.isFocused()) {
                    this.descriptionArea.end();
                }
            } finally {
                this.updating = false;
            }
        }
    }

    private void showTrack(final Optional<Track> track) {
        this.trackBox.setVisible(track.isPresent());
        this.trackTitleLabel.setText(track.map(TrackTexts::title).orElse(""));
        this.trackLinesBox.getChildren().setAll(track.map(way ->
                TrackTexts.lines(this.viewModel.getPipeline(), way)).orElse(List.of()).stream().map(line -> {
                    final var label = new Label(line);
                    label.setWrapText(true);
                    return label;
                }).toList());
    }

    @FXML
    private void handleMoveBack() {
        this.viewModel.moveSelected(-1);
    }

    @FXML
    private void handleMoveForward() {
        this.viewModel.moveSelected(1);
    }

    @FXML
    private void handleRemove() {
        this.viewModel.removeSelected();
    }

    /// Undoes in a text field what the application has recorded, not only what was typed there.
    private void handleKey(final KeyEvent event) {
        if (!event.isShortcutDown() || event.isAltDown()) {
            return;
        }
        if (event.getCode() == KeyCode.Y || event.getCode() == KeyCode.Z && event.isShiftDown()) {
            this.viewModel.redo();
            event.consume();
        } else if (event.getCode() == KeyCode.Z) {
            this.viewModel.undo();
            event.consume();
        }
    }

    private void show(final Optional<StationDetails> shown) {
        this.hintBox.setVisible(shown.isEmpty());
        this.contentBox.setVisible(shown.isPresent());
        if (shown.isEmpty()) {
            this.editors = List.of();
            this.fieldsBox.getChildren().clear();
            return;
        }
        final var details = shown.get();
        this.titleLabel.setText(details.operation().javaName());
        this.groupLabel.setText(Messages.format("group." + details.operation().group().name()));
        this.explanationLabel.setText(Messages.format("explanation." + details.operation().id()));
        this.problemLabel.setText(details.problem().orElse(""));
        this.problemLabel.setVisible(details.problem().isPresent());
        this.typesLabel.setText(details.types());
        this.characteristicsBox.setVisible(details.characteristics().isPresent());
        details.characteristics().ifPresent(present -> this.characteristicsPane.getChildren().setAll(
                List.of(Characteristic.values()).stream().map(characteristic ->
                        chip(characteristic, present.contains(characteristic))).toList()));
        this.lostLabel.setText(details.lost());
        this.lostLabel.setVisible(!details.lost().isEmpty());
        this.updating = true;
        try {
            showFields(details.fields());
        } finally {
            this.updating = false;
        }
    }

    private static Node chip(final Characteristic characteristic, final boolean present) {
        final var chip = new Label(characteristic.name());
        chip.getStyleClass().add("chip");
        chip.pseudoClassStateChanged(LOST, !present);
        chip.setTooltip(new Tooltip(Messages.format("characteristic." + characteristic.name())));
        return chip;
    }

    /// Keeps the editors that are still needed, because the user may be typing in one of them.
    private void showFields(final List<StationDetails.Field> fields) {
        final var needed = new ArrayList<Editor>();
        for (final var field : fields) {
            final var editor = this.editors.stream().filter(candidate -> candidate.isFor(field)).findFirst()
                    .orElseGet(() -> new Editor(field.parameter(), field.kind()));
            editor.show(field);
            needed.add(editor);
        }
        if (!needed.equals(this.editors)) {
            final var focused = this.editors.stream().filter(editor -> editor.control.isFocused()).findFirst();
            this.editors = List.copyOf(needed);
            this.fieldsBox.getChildren().setAll(needed.stream().map(editor -> editor.box).toList());
            focused.filter(needed::contains).ifPresent(editor -> editor.control.requestFocus());
        }
    }

    private void change(final Parameter parameter, final String value) {
        if (!this.updating) {
            this.viewModel.setParameter(parameter, value);
        }
    }

    /// The label and the control of a parameter.
    private final class Editor {

        private final Parameter parameter;
        private final StationDetails.Field.Kind kind;
        private final Label label = new Label();
        private final Control control;
        private final VBox box;

        Editor(final Parameter parameter, final StationDetails.Field.Kind kind) {
            this.parameter = parameter;
            this.kind = kind;
            this.control = switch (kind) {
                case TEXT -> textField();
                case CHOICE -> comboBox();
                case FILE -> fileField();
            };
            this.control.setId(parameter.name().toLowerCase(Locale.ROOT));
            this.control.setMaxWidth(Double.MAX_VALUE);
            this.label.setLabelFor(this.control);
            this.label.setWrapText(true);
            this.box = new VBox(this.label, this.control);
            this.box.getStyleClass().add("field");
            if (kind == StationDetails.Field.Kind.FILE) {
                this.box.getChildren().add(fileButtons());
            }
        }

        boolean isFor(final StationDetails.Field field) {
            return this.parameter == field.parameter() && this.kind == field.kind();
        }

        @SuppressWarnings("unchecked")
        void show(final StationDetails.Field field) {
            this.label.setText(field.label());
            this.control.pseudoClassStateChanged(WRONG, field.wrong());
            if (this.control instanceof final TextField text) {
                showText(text, field);
            } else {
                showChoice((ComboBox<StationDetails.Option>) this.control, field);
            }
        }

        private static void showText(final TextField text, final StationDetails.Field field) {
            final var isSampleFile = field.kind() == StationDetails.Field.Kind.FILE && field.value().isEmpty();
            final var value = isSampleFile ? Messages.format("station.sampleFile") : field.value();
            if (!text.getText().equals(value)) {
                text.setText(value);
                text.end();
            }
        }

        private static void showChoice(final ComboBox<StationDetails.Option> choice,
                final StationDetails.Field field) {
            if (!choice.getItems().equals(field.options())) {
                choice.getItems().setAll(field.options());
            }
            choice.setValue(field.options().stream().filter(option -> option.value().equals(field.value()))
                    .findFirst().orElse(null));
        }

        private TextField textField() {
            final var field = new TextField();
            field.textProperty().subscribe((_, text) -> change(this.parameter, text));
            return field;
        }

        private ComboBox<StationDetails.Option> comboBox() {
            final var choice = new ComboBox<StationDetails.Option>();
            choice.setConverter(new StringConverter<>() {

                @Override
                public String toString(final StationDetails.Option option) {
                    return option == null ? "" : option.label();
                }

                @Override
                public StationDetails.Option fromString(final String text) {
                    throw new UnsupportedOperationException("The box is not editable");
                }
            });
            choice.valueProperty().subscribe((_, option) -> {
                if (option != null) {
                    change(this.parameter, option.value());
                }
            });
            return choice;
        }

        private TextField fileField() {
            final var field = new TextField();
            field.setEditable(false);
            return field;
        }

        private HBox fileButtons() {
            final var choose = new Button(Messages.format("properties.file.choose"));
            choose.setOnAction(_ -> PropertiesPane.this.viewModel.chooseSourceFile());
            final var sample = new Button(Messages.format("properties.file.sample"));
            sample.setOnAction(_ -> change(this.parameter, ""));
            final var buttons = new HBox(choose, sample);
            buttons.getStyleClass().add("field-buttons");
            return buttons;
        }
    }
}
