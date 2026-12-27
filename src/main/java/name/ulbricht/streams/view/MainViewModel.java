package name.ulbricht.streams.view;

import java.util.List;
import java.util.Optional;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;

import name.ulbricht.streams.Messages;
import name.ulbricht.streams.code.JavaCode;
import name.ulbricht.streams.diagram.Narration;
import name.ulbricht.streams.diagram.ValueTexts;
import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.model.Values;
import name.ulbricht.streams.run.Recorder;
import name.ulbricht.streams.run.Recording;
import name.ulbricht.streams.run.Snapshot;
import name.ulbricht.streams.settings.Appearance;
import name.ulbricht.streams.settings.Settings;
import name.ulbricht.streams.settings.Speed;
import name.ulbricht.streams.settings.WindowState;

/// The state of the main window and its commands. It needs no running JavaFX.
public final class MainViewModel {

    /// Stands for no selected station.
    public static final int NONE = -1;

    private static final double MIN_ZOOM = 0.4;
    private static final double MAX_ZOOM = 2.5;
    private static final double ZOOM_FACTOR = 1.15;

    /// The length of the shown result; the rest is cut off.
    private static final int MAX_RESULT_LENGTH = 3000;

    /// A pipeline with its run.
    ///
    /// @param pipeline  the pipeline
    /// @param analysis  what is known about it
    /// @param recording its run, or empty if it cannot run
    public record Run(Pipeline pipeline, Analysis analysis, Optional<Recording> recording) {

        static Run of(final Pipeline pipeline) {
            final var analysis = Analysis.of(pipeline);
            return new Run(pipeline, analysis,
                    analysis.isRunnable() ? Optional.of(Recorder.record(pipeline)) : Optional.empty());
        }
    }

    private final ObjectProperty<Appearance> appearance =
            new SimpleObjectProperty<>(this, "appearance", Settings.DEFAULTS.appearance());
    private final ObjectProperty<Speed> speed = new SimpleObjectProperty<>(this, "speed", Settings.DEFAULTS.speed());
    private final Zoom zoom = new Zoom();
    private final ReadOnlyObjectWrapper<Run> run =
            new ReadOnlyObjectWrapper<>(this, "run", Run.of(new Pipeline(List.of(), false)));
    private final BooleanProperty parallel = new SimpleBooleanProperty(this, "parallel");
    private final ReadOnlyIntegerWrapper stepCount = new ReadOnlyIntegerWrapper(this, "stepCount");
    private final IntegerProperty step = new SimpleIntegerProperty(this, "step") {

        @Override
        public void set(final int newValue) {
            super.set(Math.clamp(newValue, 0, MainViewModel.this.stepCount.get()));
        }
    };
    private final IntegerProperty selected = new SimpleIntegerProperty(this, "selected", NONE);
    private final ReadOnlyBooleanWrapper playing = new ReadOnlyBooleanWrapper(this, "playing");
    private final ReadOnlyIntegerWrapper currentStation = new ReadOnlyIntegerWrapper(this, "currentStation", NONE);
    private final ReadOnlyObjectWrapper<List<String>> code = new ReadOnlyObjectWrapper<>(this, "code", List.of());
    private final ReadOnlyStringWrapper narration = new ReadOnlyStringWrapper(this, "narration", "");
    private final ReadOnlyStringWrapper result = new ReadOnlyStringWrapper(this, "result", "");
    private final ReadOnlyStringWrapper resultType = new ReadOnlyStringWrapper(this, "resultType", "");
    private final ReadOnlyStringWrapper status = new ReadOnlyStringWrapper(this, "status", "");

    /// Creates the state of a new window.
    public MainViewModel() {
        this.parallel.subscribe(value -> {
            if (value != getPipeline().parallel()) {
                show(new Pipeline(getPipeline().stations(), value));
            }
        });
        this.step.subscribe(this::updateStep);
        setPipeline(new Pipeline(new Station(Operation.NUMBERS), new Station(Operation.FILTER),
                new Station(Operation.MAP), new Station(Operation.SORTED).with(Parameter.DESCENDING, "true"),
                new Station(Operation.LIMIT).with(Parameter.COUNT, "2"), new Station(Operation.TO_LIST)));
    }

    /// The color scheme.
    ///
    /// @return the property, never `null`
    public ObjectProperty<Appearance> appearanceProperty() {
        return this.appearance;
    }

    /// The speed of the playback.
    ///
    /// @return the property, never `null`
    public ObjectProperty<Speed> speedProperty() {
        return this.speed;
    }

    /// The scale of the picture.
    ///
    /// @return the property, 1 for the original size
    public ReadOnlyDoubleProperty zoomProperty() {
        return this.zoom;
    }

    /// The pipeline with its run.
    ///
    /// @return the property, never `null`
    public ReadOnlyObjectProperty<Run> runProperty() {
        return this.run.getReadOnlyProperty();
    }

    /// Whether the stream is parallel.
    ///
    /// @return the property
    public BooleanProperty parallelProperty() {
        return this.parallel;
    }

    /// The number of steps that have been done; it stays between 0 and [#stepCountProperty()].
    ///
    /// @return the property
    public IntegerProperty stepProperty() {
        return this.step;
    }

    /// The number of steps of the run.
    ///
    /// @return the property
    public ReadOnlyIntegerProperty stepCountProperty() {
        return this.stepCount.getReadOnlyProperty();
    }

    /// The index of the selected station.
    ///
    /// @return the property, [#NONE] if none is selected
    public IntegerProperty selectedProperty() {
        return this.selected;
    }

    /// Whether the steps follow each other by themselves.
    ///
    /// @return the property
    public ReadOnlyBooleanProperty playingProperty() {
        return this.playing.getReadOnlyProperty();
    }

    /// The index of the station where the current step happens, which is also the index of its line of code.
    ///
    /// @return the property, [#NONE] before the first step
    public ReadOnlyIntegerProperty currentStationProperty() {
        return this.currentStation.getReadOnlyProperty();
    }

    /// The Java code, one line per station.
    ///
    /// @return the property, an empty list if the pipeline cannot run
    public ReadOnlyObjectProperty<List<String>> codeProperty() {
        return this.code.getReadOnlyProperty();
    }

    /// What happens in the current step, or why the pipeline cannot run.
    ///
    /// @return the property
    public ReadOnlyStringProperty narrationProperty() {
        return this.narration.getReadOnlyProperty();
    }

    /// The result of the steps so far.
    ///
    /// @return the property, empty if there is none
    public ReadOnlyStringProperty resultProperty() {
        return this.result.getReadOnlyProperty();
    }

    /// The Java type of the result.
    ///
    /// @return the property, empty if there is none
    public ReadOnlyStringProperty resultTypeProperty() {
        return this.resultType.getReadOnlyProperty();
    }

    /// The text of the status bar.
    ///
    /// @return the property
    public ReadOnlyStringProperty statusProperty() {
        return this.status.getReadOnlyProperty();
    }

    /// Returns the pipeline.
    ///
    /// @return the pipeline
    public Pipeline getPipeline() {
        return this.run.get().pipeline();
    }

    /// Shows a pipeline from its beginning.
    ///
    /// @param pipeline the pipeline
    public void setPipeline(final Pipeline pipeline) {
        this.selected.set(NONE);
        this.step.set(0);
        show(pipeline);
    }

    /// Runs the pipeline again: the order in a parallel stream is different every time.
    public void runAgain() {
        show(getPipeline());
    }

    /// Goes back to the beginning.
    public void toStart() {
        this.playing.set(false);
        this.step.set(0);
    }

    /// Goes to the end.
    public void toEnd() {
        this.playing.set(false);
        this.step.set(this.stepCount.get());
    }

    /// Goes back one step.
    public void stepBack() {
        this.playing.set(false);
        this.step.set(this.step.get() - 1);
    }

    /// Does the next step.
    public void stepForward() {
        this.playing.set(false);
        this.step.set(this.step.get() + 1);
    }

    /// Starts or pauses the playback; at the end, it starts again from the beginning.
    public void togglePlaying() {
        if (this.playing.get()) {
            this.playing.set(false);
        } else if (this.stepCount.get() > 0) {
            if (this.step.get() == this.stepCount.get()) {
                this.step.set(0);
            }
            this.playing.set(true);
        }
    }

    /// Does the next step of the playback, which ends with the last one.
    public void advance() {
        if (this.playing.get()) {
            this.step.set(this.step.get() + 1);
            this.playing.set(this.step.get() < this.stepCount.get());
        }
    }

    /// Enlarges the picture.
    public void zoomIn() {
        this.zoom.set(this.zoom.get() * ZOOM_FACTOR);
    }

    /// Reduces the picture.
    public void zoomOut() {
        this.zoom.set(this.zoom.get() / ZOOM_FACTOR);
    }

    /// Shows the picture in its original size.
    public void resetZoom() {
        this.zoom.set(1);
    }

    /// Shows the picture in a certain size.
    ///
    /// @param scale the scale; a limit replaces a value beyond it
    public void zoomTo(final double scale) {
        this.zoom.set(scale);
    }

    /// Copies the shown code.
    ///
    /// @param clipboard takes the code
    public void copyCode(final TextClipboard clipboard) {
        if (!this.code.get().isEmpty()) {
            clipboard.setText(String.join("\n", this.code.get()) + "\n");
        }
    }

    /// Copies a complete program that runs the pipeline.
    ///
    /// @param clipboard takes the code
    public void copyProgram(final TextClipboard clipboard) {
        if (!this.code.get().isEmpty()) {
            clipboard.setText(JavaCode.program(getPipeline()));
        }
    }

    /// Takes over the stored settings.
    ///
    /// @param settings the settings
    public void applySettings(final Settings settings) {
        this.appearance.set(settings.appearance());
        this.speed.set(settings.speed());
    }

    /// Returns the settings to store.
    ///
    /// @param window position and size of the main window
    /// @return the settings
    public Settings getSettings(final WindowState window) {
        return new Settings(Optional.of(window), this.appearance.get(), this.speed.get());
    }

    /// Runs a pipeline. If the last run was at its end, the new one is too, so that the effect of a change is visible
    /// at once.
    private void show(final Pipeline pipeline) {
        this.playing.set(false);
        final var atEnd = this.step.get() > 0 && this.step.get() == this.stepCount.get();
        final var newRun = Run.of(pipeline);
        final var steps = newRun.recording().map(recording -> recording.steps().size()).orElse(0);
        // whoever sees the new run must not see a step that it does not have
        this.step.set(0);
        this.stepCount.set(steps);
        this.run.set(newRun);
        this.parallel.set(pipeline.parallel());
        this.code.set(newRun.analysis().isRunnable() ? JavaCode.of(pipeline).lines() : List.of());
        this.resultType.set(newRun.analysis().resultType(pipeline).orElse(""));
        this.status.set(newRun.recording().map(recording -> Messages.format(
                recording.truncated() ? "status.truncated" : "status.run",
                String.valueOf(pipeline.stations().size()), String.valueOf(recording.source().size()),
                String.valueOf(steps), String.valueOf(Values.MAX_COUNT))).orElse(""));
        this.step.set(atEnd ? steps : 0);
        updateStep();
    }

    private void updateStep() {
        final var count = this.step.get();
        final var recording = this.run.get().recording();
        this.currentStation.set(count == 0 ? NONE : recording.orElseThrow().steps().get(count - 1).station());
        this.narration.set(recording.map(value -> Narration.of(value, count)).orElseGet(this::problemText));
        this.result.set(recording.flatMap(value -> Snapshot.of(value, count).result())
                .map(value -> ValueTexts.text(value, MAX_RESULT_LENGTH)).orElse(""));
    }

    private String problemText() {
        final var stations = this.run.get().analysis().stations();
        for (var i = 0; i < stations.size(); i++) {
            final var problem = stations.get(i).problem();
            if (problem.isPresent()) {
                return Messages.format("problem." + problem.get().kind().name(),
                        getPipeline().stations().get(i).operation().javaName());
            }
        }
        return Messages.format("problem.empty");
    }

    /// The zoom, which stays between its limits.
    private static final class Zoom extends SimpleDoubleProperty {

        Zoom() {
            super(1);
        }

        @Override
        public void set(final double newValue) {
            super.set(Math.clamp(newValue, MIN_ZOOM, MAX_ZOOM));
        }
    }
}
