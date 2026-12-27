package name.ulbricht.streams.library;

import java.io.IOException;
import java.io.UncheckedIOException;

import name.ulbricht.streams.io.FormatException;
import name.ulbricht.streams.io.PipelineReader;
import name.ulbricht.streams.model.Pipeline;

/// The pipelines that come with the application, in the order the menu shows them. Each one is a resource
/// `examples/<id>.streams`.
public enum Example {

    /// Filters, changes and sorts numbers.
    FIRST_STEPS("firstSteps", Topic.BASICS),

    /// Takes a few elements from a source that never ends.
    ENDLESS_SOURCE("endlessSource", Topic.BASICS),

    /// Stops as soon as the result is known.
    SHORT_CIRCUIT("shortCircuit", Topic.BASICS),

    /// Removes duplicates and sorts by a key.
    DISTINCT_AND_SORTED("distinctAndSorted", Topic.BASICS),

    /// Calculates the mean age of the adults.
    AVERAGE_AGE("averageAge", Topic.BASICS),

    /// Appends a stream to another one.
    CONCAT("concat", Topic.JOINING_AND_SPLITTING),

    /// Goes from persons to their pets.
    PETS("pets", Topic.JOINING_AND_SPLITTING),

    /// Makes several numbers out of one.
    MAP_MULTI("mapMulti", Topic.JOINING_AND_SPLITTING),

    /// Groups persons by their city.
    GROUPING("grouping", Topic.COLLECTORS),

    /// Separates adults from children.
    PARTITIONING("partitioning", Topic.COLLECTORS),

    /// Leaves out numbers only within their groups.
    EMPTY_GROUP("emptyGroup", Topic.COLLECTORS),

    /// Collects the pets of the persons of each city.
    PETS_BY_CITY("petsByCity", Topic.COLLECTORS),

    /// Calculates two results at once.
    TEEING("teeing", Topic.COLLECTORS),

    /// Fails because a key appears twice.
    DUPLICATE_KEY("duplicateKey", Topic.COLLECTORS),

    /// Adds up groups of numbers.
    WINDOWS("windows", Topic.GATHERERS),

    /// Adds up neighboring numbers.
    SLIDING_WINDOWS("slidingWindows", Topic.GATHERERS),

    /// Shows each subtotal up to a limit.
    RUNNING_TOTAL("runningTotal", Topic.GATHERERS),

    /// Changes several elements at the same time.
    CONCURRENT("concurrent", Topic.GATHERERS),

    /// Counts the words of a text by their length.
    WORD_LENGTHS("wordLengths", Topic.FILES),

    /// Shows the bytes of a file as hexadecimal numbers.
    HEX_DUMP("hexDump", Topic.FILES),

    /// Adds up numbers in several threads.
    PARALLEL_SUM("parallelSum", Topic.PARALLEL),

    /// Prints elements in the order in which the threads get to them.
    PARALLEL_ORDER("parallelOrder", Topic.PARALLEL);

    /// What an example is about.
    public enum Topic {

        /// The way elements take through a pipeline.
        BASICS,

        /// Several streams that become one, and elements that become several.
        JOINING_AND_SPLITTING,

        /// Collectors.
        COLLECTORS,

        /// Gatherers.
        GATHERERS,

        /// Files as sources.
        FILES,

        /// Parallel streams.
        PARALLEL
    }

    private final String id;
    private final Topic topic;

    Example(final String id, final Topic topic) {
        this.id = id;
        this.topic = topic;
    }

    /// Returns the name of the resource and of the key of the title.
    ///
    /// @return the id
    public String id() {
        return this.id;
    }

    /// Returns what the example is about.
    ///
    /// @return the topic
    public Topic topic() {
        return this.topic;
    }

    /// Reads the pipeline.
    ///
    /// @return the pipeline
    public Pipeline load() {
        try (var input = Example.class.getResourceAsStream("/name/ulbricht/streams/examples/" + this.id
                + ".streams")) {
            return PipelineReader.read(input);
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        } catch (final FormatException e) {
            throw new IllegalStateException("Broken example " + this.id, e);
        }
    }
}
