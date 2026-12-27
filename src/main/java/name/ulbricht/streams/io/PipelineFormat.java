package name.ulbricht.streams.io;

/// The names of the XML format.
final class PipelineFormat {

    /// The version this application writes, and the newest it can read.
    static final int VERSION = 1;

    static final String ROOT = "streams";
    static final String VERSION_ATTRIBUTE = "version";
    static final String PARALLEL = "parallel";
    static final String DESCRIPTION = "description";
    static final String LANGUAGE = "lang";
    static final String STATION = "station";
    static final String OPERATION = "operation";
    static final String PARAMETER = "parameter";
    static final String NAME = "name";

    private PipelineFormat() {
    }
}
