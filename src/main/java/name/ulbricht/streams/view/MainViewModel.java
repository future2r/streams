package name.ulbricht.streams.view;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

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
import name.ulbricht.streams.edit.Editor;
import name.ulbricht.streams.edit.History;
import name.ulbricht.streams.library.Example;
import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Description;
import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Values;
import name.ulbricht.streams.run.Recorder;
import name.ulbricht.streams.run.Recording;
import name.ulbricht.streams.run.Snapshot;
import name.ulbricht.streams.run.Track;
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

    /// The smallest scale that is chosen without the user, so that the texts stay readable.
    private static final double MIN_ADAPTED_ZOOM = 0.7;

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

    /// Whether the scale follows the space there is. It does until the user chooses one.
    private boolean zoomAdapting;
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
    private final ReadOnlyObjectWrapper<Optional<Track>> track =
            new ReadOnlyObjectWrapper<>(this, "track", Optional.empty());
    private final ReadOnlyBooleanWrapper playing = new ReadOnlyBooleanWrapper(this, "playing");
    private final ReadOnlyIntegerWrapper currentStation = new ReadOnlyIntegerWrapper(this, "currentStation", NONE);
    private final ReadOnlyObjectWrapper<List<String>> code = new ReadOnlyObjectWrapper<>(this, "code", List.of());
    private final ReadOnlyStringWrapper description = new ReadOnlyStringWrapper(this, "description", "");
    private final ReadOnlyStringWrapper narration = new ReadOnlyStringWrapper(this, "narration", "");
    private final ReadOnlyStringWrapper result = new ReadOnlyStringWrapper(this, "result", "");
    private final ReadOnlyStringWrapper resultType = new ReadOnlyStringWrapper(this, "resultType", "");
    private final ReadOnlyStringWrapper status = new ReadOnlyStringWrapper(this, "status", "");

    private final ReadOnlyIntegerWrapper currentLine = new ReadOnlyIntegerWrapper(this, "currentLine", NONE);
    private final ReadOnlyObjectWrapper<Optional<StationDetails>> details =
            new ReadOnlyObjectWrapper<>(this, "details", Optional.empty());
    private final ReadOnlyObjectWrapper<Set<Operation>> addable =
            new ReadOnlyObjectWrapper<>(this, "addable", Set.of());
    private final ReadOnlyBooleanWrapper movableBack = new ReadOnlyBooleanWrapper(this, "movableBack");
    private final ReadOnlyBooleanWrapper movableForward = new ReadOnlyBooleanWrapper(this, "movableForward");
    private final ReadOnlyBooleanWrapper undoable = new ReadOnlyBooleanWrapper(this, "undoable");
    private final ReadOnlyBooleanWrapper redoable = new ReadOnlyBooleanWrapper(this, "redoable");
    private final History history = new History();
    private final Dialogs dialogs;
    private final FileViewModel files;

    /// Creates the state of a new window.
    ///
    /// @param dialogs asks the user
    public MainViewModel(final Dialogs dialogs) {
        this.dialogs = dialogs;
        this.parallel.subscribe(value -> {
            if (value != getPipeline().parallel()) {
                change(getPipeline().withParallel(value), Optional.empty(), this.selected.get());
            }
        });
        this.step.subscribe(this::updateStep);
        this.selected.subscribe(this::updateSelection);
        this.selected.subscribe(this.history::endTopic);
        setPipeline(Example.FIRST_STEPS.load());
        this.files = new FileViewModel(this, dialogs);
    }

    /// Returns the file of the pipeline and its commands.
    ///
    /// @return the view model of the file
    public FileViewModel files() {
        return this.files;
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

    /// The description of the pipeline in the language of the user.
    ///
    /// @return the property, empty if there is none
    public ReadOnlyStringProperty descriptionProperty() {
        return this.description.getReadOnlyProperty();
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

    /// The way of the tracked element.
    ///
    /// @return the property, holding nothing if none is tracked
    public ReadOnlyObjectProperty<Optional<Track>> trackProperty() {
        return this.track.getReadOnlyProperty();
    }

    /// Whether the steps follow each other by themselves.
    ///
    /// @return the property
    public ReadOnlyBooleanProperty playingProperty() {
        return this.playing.getReadOnlyProperty();
    }

    /// The index of the station where the current step happens.
    ///
    /// @return the property, [#NONE] before the first step
    public ReadOnlyIntegerProperty currentStationProperty() {
        return this.currentStation.getReadOnlyProperty();
    }

    /// The index of the line of code that is running.
    ///
    /// @return the property, [#NONE] before the first step
    public ReadOnlyIntegerProperty currentLineProperty() {
        return this.currentLine.getReadOnlyProperty();
    }

    /// The Java code in lines.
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

    /// The result of the steps so far, or what they have printed.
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

    /// The properties of the selected station.
    ///
    /// @return the property, holding nothing if none is selected
    public ReadOnlyObjectProperty<Optional<StationDetails>> detailsProperty() {
        return this.details.getReadOnlyProperty();
    }

    /// The operations that can be added after the selected station.
    ///
    /// @return the property, never `null`
    public ReadOnlyObjectProperty<Set<Operation>> addableProperty() {
        return this.addable.getReadOnlyProperty();
    }

    /// Whether the selected station can move towards the beginning.
    ///
    /// @return the property
    public ReadOnlyBooleanProperty movableBackProperty() {
        return this.movableBack.getReadOnlyProperty();
    }

    /// Whether the selected station can move towards the end.
    ///
    /// @return the property
    public ReadOnlyBooleanProperty movableForwardProperty() {
        return this.movableForward.getReadOnlyProperty();
    }

    /// Whether there is a change to undo.
    ///
    /// @return the property
    public ReadOnlyBooleanProperty undoableProperty() {
        return this.undoable.getReadOnlyProperty();
    }

    /// Whether there is an undone change to do again.
    ///
    /// @return the property
    public ReadOnlyBooleanProperty redoableProperty() {
        return this.redoable.getReadOnlyProperty();
    }

    /// Returns the pipeline.
    ///
    /// @return the pipeline
    public Pipeline getPipeline() {
        return this.run.get().pipeline();
    }

    /// Shows another pipeline from its beginning. This cannot be undone.
    ///
    /// @param pipeline the pipeline
    public void setPipeline(final Pipeline pipeline) {
        this.selected.set(NONE);
        this.step.set(0);
        this.history.clear();
        this.zoomAdapting = true;
        show(pipeline);
    }

    /// Adds an operation after the selected station, or at the end, and selects it. A source or a terminal operation
    /// takes the place of the one there is.
    ///
    /// @param operation the operation; without effect if it does not fit
    public void add(final Operation operation) {
        Editor.add(getPipeline(), selection(), operation).ifPresent(this::change);
    }

    /// Removes the selected station and selects the one that takes its place.
    public void removeSelected() {
        selection().ifPresent(index -> {
            final var pipeline = Editor.remove(getPipeline(), index);
            change(pipeline, Optional.empty(), Math.min(index, pipeline.stations().size() - 1));
        });
    }

    /// Moves the selected station, if possible.
    ///
    /// @param distance 1 to move it towards the end, -1 towards the beginning
    public void moveSelected(final int distance) {
        selection().flatMap(index -> Editor.move(getPipeline(), index, distance)).ifPresent(this::change);
    }

    /// Moves a station and selects it.
    ///
    /// @param index  the index of the station
    /// @param target its new index; without effect if it cannot be there
    public void moveStation(final int index, final int target) {
        if (index != target) {
            Editor.move(getPipeline(), index, target - index).ifPresent(this::change);
        }
    }

    /// Tracks an element, or stops that if it already is the tracked one.
    ///
    /// @param id the id of its token
    public void track(final int id) {
        this.track.set(this.track.get().filter(way -> way.token().id() == id).isPresent() ? Optional.empty()
                : this.run.get().recording().flatMap(recording -> Track.of(recording, id)));
    }

    /// Selects no station and tracks no element any more.
    public void clearSelection() {
        this.selected.set(NONE);
        this.track.set(Optional.empty());
    }

    /// Changes a parameter of the selected station. Another function starts with its own default argument.
    ///
    /// @param parameter the parameter
    /// @param value     the new value
    public void setParameter(final Parameter parameter, final String value) {
        selection().ifPresent(index -> {
            final var old = getPipeline().stations().get(index);
            if (old.get(parameter).equals(value)) {
                return;
            }
            final var changed = old.with(parameter, value);
            final var station = parameter != Parameter.FUNCTION ? changed : changed.function()
                    .map(block -> changed.with(Parameter.ARGUMENT, block.defaultArgument())).orElse(changed);
            change(Editor.replace(getPipeline(), index, station), Optional.of(parameter), index);
        });
    }

    /// Changes the description. The new text replaces those in all languages, because they would no longer say
    /// the same.
    ///
    /// @param text the text
    public void setDescription(final String text) {
        if (!text.equals(this.description.get())) {
            change(getPipeline().withDescription(Description.of(text)), Optional.of(Description.class),
                    this.selected.get());
        }
    }

    /// Lets the user choose the file of the selected source.
    public void chooseSourceFile() {
        this.dialogs.chooseSourceFile().ifPresent(path -> setParameter(Parameter.PATH, path.toString()));
    }

    /// Undoes the last change.
    public void undo() {
        this.history.undo(getPipeline()).ifPresent(this::showChanged);
    }

    /// Does the last undone change again.
    public void redo() {
        this.history.redo(getPipeline()).ifPresent(this::showChanged);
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

    /// Pauses the playback.
    public void pause() {
        this.playing.set(false);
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
        this.zoomAdapting = false;
        this.zoom.set(this.zoom.get() * ZOOM_FACTOR);
    }

    /// Reduces the picture.
    public void zoomOut() {
        this.zoomAdapting = false;
        this.zoom.set(this.zoom.get() / ZOOM_FACTOR);
    }

    /// Shows the picture in its original size.
    public void resetZoom() {
        this.zoomAdapting = false;
        this.zoom.set(1);
    }

    /// Shows the picture in a certain size.
    ///
    /// @param scale the scale; a limit replaces a value beyond it
    public void zoomTo(final double scale) {
        this.zoomAdapting = false;
        this.zoom.set(scale);
    }

    /// Adapts the size of the picture to the space there is, unless the user has chosen a size since the pipeline was
    /// opened. The picture is not enlarged and not made unreadable.
    ///
    /// @param scale the scale at which the whole picture is visible
    public void adaptZoom(final double scale) {
        if (this.zoomAdapting) {
            this.zoom.set(Math.clamp(scale, MIN_ADAPTED_ZOOM, 1));
        }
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
        this.files.setRecentFiles(settings.recent());
    }

    /// Returns the settings to store.
    ///
    /// @param window position and size of the main window
    /// @return the settings
    public Settings getSettings(final WindowState window) {
        return new Settings(Optional.of(window), this.appearance.get(), this.speed.get(),
                this.files.getRecentFiles());
    }

    private Optional<Integer> selection() {
        return this.selected.get() == NONE ? Optional.empty() : Optional.of(this.selected.get());
    }

    private void change(final Editor.Change change) {
        change(change.pipeline(), Optional.empty(), change.index());
    }

    private void change(final Pipeline pipeline, final Optional<Object> topic, final int newSelection) {
        this.history.record(getPipeline(), topic);
        showChanged(pipeline);
        this.selected.set(newSelection);
    }

    /// Runs a changed pipeline, but only if more than its description is different: otherwise the current run stays.
    private void showChanged(final Pipeline pipeline) {
        if (pipeline.withDescription(getPipeline().description()).equals(getPipeline())) {
            this.run.set(new Run(pipeline, this.run.get().analysis(), this.run.get().recording()));
            this.description.set(pipeline.description().text(Locale.getDefault()));
            updateHistory();
        } else {
            show(pipeline);
        }
    }

    private void updateHistory() {
        this.undoable.set(this.history.canUndo());
        this.redoable.set(this.history.canRedo());
    }

    /// Runs a pipeline. If the last run was at its end, the new one is too, so that the effect of a change is visible
    /// at once.
    private void show(final Pipeline pipeline) {
        this.playing.set(false);
        final var atEnd = this.step.get() > 0 && this.step.get() == this.stepCount.get();
        final var newRun = Run.of(pipeline);
        this.track.set(Optional.empty());
        if (this.selected.get() >= pipeline.stations().size()) {
            this.selected.set(NONE);
        }
        final var steps = newRun.recording().map(recording -> recording.steps().size()).orElse(0);
        // whoever sees the new run must not see a step that it does not have
        this.step.set(0);
        this.stepCount.set(steps);
        this.run.set(newRun);
        this.parallel.set(pipeline.parallel());
        this.description.set(pipeline.description().text(Locale.getDefault()));
        this.code.set(newRun.analysis().isRunnable() ? JavaCode.of(pipeline).allLines() : List.of());
        this.resultType.set(newRun.analysis().resultType(pipeline).orElse(""));
        this.status.set(newRun.recording().map(recording -> Messages.format(
                recording.truncated() ? "status.truncated" : "status.run",
                String.valueOf(pipeline.stations().size()), String.valueOf(recording.source().size()),
                String.valueOf(steps), String.valueOf(Values.MAX_COUNT))).orElse(""));
        this.step.set(atEnd ? steps : 0);
        updateStep();
        updateSelection();
        updateHistory();
    }

    private void updateSelection() {
        final var pipeline = getPipeline();
        this.details.set(selection().map(index -> StationDetails.of(pipeline, this.run.get().analysis(), index)));
        this.addable.set(Arrays.stream(Operation.values())
                .filter(operation -> Editor.add(pipeline, selection(), operation).isPresent())
                .collect(Collectors.toUnmodifiableSet()));
        this.movableBack.set(selection().flatMap(index -> Editor.move(pipeline, index, -1)).isPresent());
        this.movableForward.set(selection().flatMap(index -> Editor.move(pipeline, index, 1)).isPresent());
    }

    private void updateStep() {
        final var count = this.step.get();
        final var recording = this.run.get().recording();
        this.currentStation.set(count == 0 ? NONE : recording.orElseThrow().steps().get(count - 1).station());
        this.currentLine.set(count == 0 ? NONE
                : this.currentStation.get() + JavaCode.of(getPipeline()).before().size());
        this.narration.set(recording.map(value -> Narration.of(value, count)).orElseGet(this::problemText));
        this.result.set(recording.map(value -> resultText(value, count)).orElse(""));
    }

    /// Returns the result so far. While threads have partial results that are not combined yet, these are shown, each
    /// in a line of its own, in the order of the elements.
    private static String resultText(final Recording recording, final int count) {
        final var snapshot = Snapshot.of(recording, count);
        if (!snapshot.partialResults().isEmpty() && (count < recording.steps().size()
                || recording.ending() != Recording.Ending.COMPLETED)) {
            return snapshot.partialResults().values().stream()
                    .sorted(Comparator.comparingInt(MainViewModel::firstOrigin))
                    .flatMap(partial -> partial.result().stream())
                    .map(value -> ValueTexts.text(value, MAX_RESULT_LENGTH)).collect(Collectors.joining("\n"));
        }
        if (recording.pipeline().terminal().filter(station -> station.operation() == Operation.FOR_EACH).isPresent()) {
            // it has no result, but a line for every element it prints
            return snapshot.collected().stream().map(token -> ValueTexts.shortText(token.value()))
                    .collect(Collectors.joining("\n"));
        }
        return snapshot.result().map(value -> ValueTexts.text(value, MAX_RESULT_LENGTH)).orElse("");
    }

    private static int firstOrigin(final Snapshot.PartialResult partial) {
        return partial.tokens().stream().flatMap(token -> token.origins().stream()).findFirst()
                .orElse(Integer.MAX_VALUE);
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
