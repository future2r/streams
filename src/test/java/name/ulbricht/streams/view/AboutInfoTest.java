package name.ulbricht.streams.view;

import java.util.Optional;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import name.ulbricht.streams.Messages;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AboutInfoTest {

    @Test
    void showsTheVersionOfTheModuleAndTheSystem() {
        final var system = new Properties();
        system.setProperty("javafx.runtime.version", "27.0.1");
        system.setProperty("os.name", "Windows 11");
        system.setProperty("os.version", "10.0");
        system.setProperty("os.arch", "amd64");

        final var about = AboutInfo.of(Optional.of("1.2.3"), "27+36", system);

        assertEquals(Messages.format("about.version", "1.2.3"), about.version());
        assertEquals("27+36", about.java());
        assertEquals("27.0.1", about.javaFx());
        assertEquals("Windows 11 10.0 (amd64)", about.operatingSystem());
    }

    @Test
    void withoutVersionItIsADevelopmentVersion() {
        final var unknown = Messages.format("about.unknown");

        final var about = AboutInfo.of(Optional.of(" "), "27", new Properties());

        assertEquals(Messages.format("about.developmentVersion"), about.version());
        assertEquals(AboutInfo.of(Optional.empty(), "27", new Properties()), about);
        assertEquals(unknown, about.javaFx());
        assertEquals(unknown + " (" + unknown + ")", about.operatingSystem());
    }

    @Test
    void runtimeValuesComeFromTheRunningSystem() {
        final var about = AboutInfo.ofRuntime();

        assertEquals(Runtime.version().toString(), about.java());
        assertEquals(System.getProperty("os.arch"), about.operatingSystem().replaceAll(".*\\((.*)\\)$", "$1"));
    }
}
