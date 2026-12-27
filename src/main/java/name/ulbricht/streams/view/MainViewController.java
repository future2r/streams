package name.ulbricht.streams.view;

import java.util.Map;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.settings.Appearance;
import name.ulbricht.streams.settings.Settings;
import name.ulbricht.streams.settings.Speed;
import name.ulbricht.streams.settings.WindowState;

/// Binds the main window to its [MainViewModel] and passes on what the user does.
public final class MainViewController {

    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");

    @FXML
    private MainViewModel viewModel;
    @FXML
    private BorderPane rootPane;
    @FXML
    private RadioMenuItem systemMenuItem;
    @FXML
    private RadioMenuItem lightMenuItem;
    @FXML
    private RadioMenuItem darkMenuItem;
    @FXML
    private ToggleButton playButton;
    @FXML
    private Label stepLabel;
    @FXML
    private Slider stepSlider;
    @FXML
    private ComboBox<Speed> speedBox;
    @FXML
    private ToggleButton sequentialButton;
    @FXML
    private ToggleButton parallelButton;
    @FXML
    private Button runAgainButton;
    @FXML
    private DiagramView diagramView;
    @FXML
    private Label narrationLabel;
    @FXML
    private VBox codeBox;
    @FXML
    private Label resultTypeLabel;
    @FXML
    private Label resultLabel;
    @FXML
    private Label statusLabel;

    private final TextClipboard clipboard = new FxClipboard();
    private final Timeline timer = new Timeline();

    /// Creates the controller; the FXML loader calls this.
    public MainViewController() {
        // the FXML loader sets the fields
    }

    @FXML
    private void initialize() {
        initializeAppearance();
        initializePlayback();
        initializeMode();
        initializeTexts();
        this.diagramView.bind(this.viewModel);
    }

    /// Returns the state of the window.
    ///
    /// @return the view model
    public MainViewModel getViewModel() {
        return this.viewModel;
    }

    /// Takes over the stored settings.
    ///
    /// @param settings the settings
    public void applySettings(final Settings settings) {
        this.viewModel.applySettings(settings);
    }

    /// Returns the settings to store.
    ///
    /// @param window position and size of the main window
    /// @return the settings
    public Settings getSettings(final WindowState window) {
        return this.viewModel.getSettings(window);
    }

    @FXML
    private void handleExit() {
        Platform.exit();
    }

    @FXML
    private void handleToStart() {
        this.viewModel.toStart();
    }

    @FXML
    private void handleStepBack() {
        this.viewModel.stepBack();
    }

    @FXML
    private void handlePlay() {
        this.viewModel.togglePlaying();
        // without steps, the playback does not start
        this.playButton.setSelected(this.viewModel.playingProperty().get());
    }

    @FXML
    private void handleStepForward() {
        this.viewModel.stepForward();
    }

    @FXML
    private void handleToEnd() {
        this.viewModel.toEnd();
    }

    @FXML
    private void handleRunAgain() {
        this.viewModel.runAgain();
    }

    @FXML
    private void handleZoomIn() {
        this.viewModel.zoomIn();
    }

    @FXML
    private void handleZoomOut() {
        this.viewModel.zoomOut();
    }

    @FXML
    private void handleResetZoom() {
        this.viewModel.resetZoom();
    }

    @FXML
    private void handleFit() {
        this.diagramView.fit();
    }

    @FXML
    private void handleCopyCode() {
        this.viewModel.copyCode(this.clipboard);
    }

    @FXML
    private void handleCopyProgram() {
        this.viewModel.copyProgram(this.clipboard);
    }

    @FXML
    private void handleAbout() {
        final var dialog = new Dialog<Void>();
        dialog.initOwner(this.rootPane.getScene().getWindow());
        dialog.setTitle(Messages.format("about.title"));
        dialog.setDialogPane(new AboutPane(AboutInfo.ofRuntime()));
        dialog.getDialogPane().getScene().getPreferences().setColorScheme(colorScheme());
        dialog.showAndWait();
    }

    private void initializePlayback() {
        this.timer.setCycleCount(Animation.INDEFINITE);
        this.viewModel.speedProperty().subscribe(speed -> {
            this.timer.stop();
            this.timer.getKeyFrames().setAll(new KeyFrame(Duration.millis(speed.millis()),
                    _ -> this.viewModel.advance()));
            if (this.viewModel.playingProperty().get()) {
                this.timer.play();
            }
        });
        this.viewModel.playingProperty().subscribe(playing -> {
            this.playButton.setSelected(playing);
            if (playing) {
                this.timer.playFromStart();
            } else {
                this.timer.stop();
            }
        });

        this.speedBox.getItems().setAll(Speed.values());
        this.speedBox.setConverter(new StringConverter<>() {

            @Override
            public String toString(final Speed speed) {
                return speed == null ? "" : Messages.format("speed." + speed.name());
            }

            @Override
            public Speed fromString(final String text) {
                throw new UnsupportedOperationException("The box is not editable");
            }
        });
        this.speedBox.valueProperty().bindBidirectional(this.viewModel.speedProperty());

        this.stepSlider.maxProperty().bind(this.viewModel.stepCountProperty());
        this.viewModel.stepProperty().subscribe(step -> this.stepSlider.setValue(step.intValue()));
        this.stepSlider.valueProperty().subscribe(value ->
                this.viewModel.stepProperty().set((int) Math.round(value.doubleValue())));
        this.viewModel.stepProperty().subscribe(this::showStep);
        this.viewModel.stepCountProperty().subscribe(this::showStep);
    }

    private void showStep() {
        this.stepLabel.setText(Messages.format("playback.step", String.valueOf(this.viewModel.stepProperty().get()),
                String.valueOf(this.viewModel.stepCountProperty().get())));
    }

    private void initializeMode() {
        this.viewModel.parallelProperty().subscribe(parallel -> {
            this.parallelButton.setSelected(parallel);
            this.sequentialButton.setSelected(!parallel);
        });
        // a click on the selected button must not switch it off
        this.parallelButton.setOnAction(_ -> selectMode(true));
        this.sequentialButton.setOnAction(_ -> selectMode(false));
        this.runAgainButton.visibleProperty().bind(this.viewModel.parallelProperty());
    }

    private void selectMode(final boolean parallel) {
        this.viewModel.parallelProperty().set(parallel);
        this.parallelButton.setSelected(parallel);
        this.sequentialButton.setSelected(!parallel);
    }

    private void initializeTexts() {
        this.resultLabel.setFont(Fonts.code());
        this.resultTypeLabel.setFont(Fonts.code());
        this.narrationLabel.textProperty().bind(this.viewModel.narrationProperty());
        this.resultLabel.textProperty().bind(this.viewModel.resultProperty());
        this.resultTypeLabel.textProperty().bind(this.viewModel.resultTypeProperty());
        this.statusLabel.textProperty().bind(this.viewModel.statusProperty());
        this.viewModel.codeProperty().subscribe(lines -> {
            this.codeBox.getChildren().setAll(lines.stream().map(line -> {
                final var label = new Label(line);
                label.setFont(Fonts.code());
                label.getStyleClass().add("code-line");
                label.setMaxWidth(Double.MAX_VALUE);
                return label;
            }).toList());
            showCurrentLine();
        });
        this.viewModel.currentStationProperty().subscribe(this::showCurrentLine);
    }

    private void showCurrentLine() {
        final var lines = this.codeBox.getChildren();
        for (var i = 0; i < lines.size(); i++) {
            lines.get(i).pseudoClassStateChanged(CURRENT, i == this.viewModel.currentStationProperty().get());
        }
    }

    private void initializeAppearance() {
        final var items = Map.of(Appearance.SYSTEM, this.systemMenuItem, Appearance.LIGHT, this.lightMenuItem,
                Appearance.DARK, this.darkMenuItem);
        items.forEach((appearance, item) ->
                item.setOnAction(_ -> this.viewModel.appearanceProperty().set(appearance)));
        this.viewModel.appearanceProperty().subscribe(appearance -> {
            items.get(appearance).setSelected(true);
            showAppearance();
        });
        this.rootPane.sceneProperty().subscribe(scene -> {
            if (scene != null) {
                // the style sheet belongs to the scene, so that the dialogs take it over
                scene.getStylesheets().add(MainView.getStylesheet());
                showAppearance();
            }
        });
    }

    private void showAppearance() {
        final var scene = this.rootPane.getScene();
        if (scene != null) {
            scene.getPreferences().setColorScheme(colorScheme());
        }
    }

    /// Returns the color scheme to use, or `null` for that of the operating system.
    private ColorScheme colorScheme() {
        return switch (this.viewModel.appearanceProperty().get()) {
            case SYSTEM -> null;
            case LIGHT -> ColorScheme.LIGHT;
            case DARK -> ColorScheme.DARK;
        };
    }
}
