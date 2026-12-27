package name.ulbricht.streams.diagram;

import java.util.Optional;
import java.util.OptionalInt;

import name.ulbricht.streams.model.Analysis;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.run.Recording;
import name.ulbricht.streams.run.Snapshot;
import name.ulbricht.streams.run.Track;

/// Calculates the pictures of a pipeline. The stations keep their places during all steps, because the space for
/// everything that ever appears is reserved from the beginning.
public final class DiagramLayout {

    private final TextMeasure measure;
    private final Optional<Recording> recording;
    private final ChainLayout chain;
    private final Optional<ParallelLayout> parallel;

    /// Prepares the pictures of a pipeline.
    ///
    /// @param pipeline  the pipeline
    /// @param analysis  what is known about it
    /// @param recording its run, or empty if it cannot run
    /// @param measure   measures the texts
    public DiagramLayout(final Pipeline pipeline, final Analysis analysis, final Optional<Recording> recording,
            final TextMeasure measure) {
        this.measure = measure;
        this.recording = recording;
        this.chain = new ChainLayout(pipeline, analysis, recording, new Canvas(measure));
        this.parallel = recording.filter(run -> pipeline.parallel())
                .map(run -> new ParallelLayout(run, new Canvas(measure)));
    }

    /// Calculates a picture without a tracked element.
    ///
    /// @param step     the number of steps that have been done
    /// @param selected the index of the selected station
    /// @return the picture
    public Diagram at(final int step, final OptionalInt selected) {
        return at(step, selected, Optional.empty());
    }

    /// Calculates a picture.
    ///
    /// @param step     the number of steps that have been done
    /// @param selected the index of the selected station; if something can be shown about what happens in it, it is
    /// @param track    the way of the tracked element, if there is one
    /// @return the picture
    public Diagram at(final int step, final OptionalInt selected, final Optional<Track> track) {
        final var canvas = new Canvas(this.measure, track);
        final var snapshot = this.recording.map(run -> Snapshot.of(run, step));
        this.chain.draw(canvas, step, snapshot, selected);
        if (this.recording.isPresent()) {
            if (this.parallel.isPresent()) {
                this.parallel.get().draw(canvas, step, this.chain.bottom());
            } else {
                DetailsLayout.stationFor(this.recording.get().pipeline(), selected)
                        .ifPresent(station -> new DetailsLayout(this.recording.get(), station, canvas)
                                .draw(step, snapshot.orElseThrow(), this.chain.centerOf(station), this.chain.bottom()));
            }
        }
        return canvas.toDiagram();
    }
}
