package name.ulbricht.streams.view;

import java.util.Optional;
import java.util.Properties;

import name.ulbricht.streams.Messages;

/// What the About dialog shows about the application and the system it runs on.
///
/// @param version         the localized version of the application, such as "Version 1.0.0"
/// @param java            the version of the Java runtime
/// @param javaFx          the version of the JavaFX runtime
/// @param operatingSystem the name, version and architecture of the operating system
record AboutInfo(String version, String java, String javaFx, String operatingSystem) {

    /// Describes the running application: the version of its module and the properties of the system.
    ///
    /// @return the information
    static AboutInfo ofRuntime() {
        final var descriptor = AboutInfo.class.getModule().getDescriptor();
        // on the class path, the module has no descriptor and the application no version
        final var version = descriptor == null ? Optional.<String>empty() : descriptor.rawVersion();
        return of(version, Runtime.version().toString(), System.getProperties());
    }

    /// Describes an application from its version and the properties of a system.
    ///
    /// @param rawVersion the version of the module, empty if it has none
    /// @param java       the version of the Java runtime
    /// @param system     the system properties, with `javafx.runtime.version`, `os.name`, `os.version` and `os.arch`
    /// @return the information
    static AboutInfo of(final Optional<String> rawVersion, final String java, final Properties system) {
        final var version = rawVersion.filter(raw -> !raw.isBlank())
                .map(raw -> Messages.format("about.version", raw))
                .orElseGet(() -> Messages.format("about.developmentVersion"));
        final var unknown = Messages.format("about.unknown");
        final var javaFx = system.getProperty("javafx.runtime.version", unknown);
        final var name = system.getProperty("os.name", unknown) + " " + system.getProperty("os.version", "");
        final var operatingSystem = name.strip() + " (" + system.getProperty("os.arch", unknown) + ")";
        return new AboutInfo(version, java, javaFx, operatingSystem);
    }
}
