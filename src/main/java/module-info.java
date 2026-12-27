/// Streams: shows how Java streams work, step by step.
///
/// The only runtime dependency besides the JDK is JavaFX.
module name.ulbricht.streams {
    requires java.prefs;
    requires java.xml;

    requires javafx.controls;
    requires javafx.fxml;

    // Only the JavaFX launcher needs access, to create the application class
    exports name.ulbricht.streams to javafx.graphics;

    opens name.ulbricht.streams.view to javafx.fxml;
}
