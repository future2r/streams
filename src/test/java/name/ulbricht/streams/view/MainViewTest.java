package name.ulbricht.streams.view;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javafx.application.ColorScheme;
import javafx.css.PseudoClass;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import name.ulbricht.streams.model.Operation;
import name.ulbricht.streams.model.Parameter;
import name.ulbricht.streams.model.Pipeline;
import name.ulbricht.streams.model.Station;
import name.ulbricht.streams.settings.Appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Operates the content of the main window.
class MainViewTest {

    private static final int WIDTH = 1440;
    private static final int HEIGHT = 860;

    private static Locale defaultLocale;

    @BeforeAll
    static void useEnglish() {
        defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
    }

    @AfterAll
    static void restoreLocale() {
        Locale.setDefault(defaultLocale);
    }

    @Test
    void theAppearanceAppliesToTheScene() throws Exception {
        final var window = Window.open();
        assertTrue(window.<RadioMenuItem>control("systemMenuItem").isSelected());

        Fx.run(() -> window.<RadioMenuItem>control("darkMenuItem").fire());
        assertEquals(Appearance.DARK, window.viewModel().appearanceProperty().get());
        assertEquals(ColorScheme.DARK, Fx.call(() -> window.scene().getPreferences().getColorScheme()));

        Fx.run(() -> window.viewModel().appearanceProperty().set(Appearance.LIGHT));
        assertTrue(window.<RadioMenuItem>control("lightMenuItem").isSelected());
        assertEquals(ColorScheme.LIGHT, Fx.call(() -> window.scene().getPreferences().getColorScheme()));
    }

    @Test
    void theToolBarControlsThePlayback() throws Exception {
        final var window = Window.open();
        final var viewModel = window.viewModel();

        Fx.run(() -> window.<Slider>control("stepSlider").setValue(3.4));
        assertEquals(3, viewModel.stepProperty().get());
        assertEquals("Step 3 of " + viewModel.stepCountProperty().get(), window.<Label>control("stepLabel").getText());

        Fx.run(() -> window.<ToggleButton>control("playButton").fire());
        assertTrue(viewModel.playingProperty().get());
        Fx.run(() -> window.<ToggleButton>control("playButton").fire());
        assertFalse(viewModel.playingProperty().get());

        Fx.run(() -> window.<ToggleButton>control("parallelButton").fire());
        assertTrue(viewModel.getPipeline().parallel());
        Fx.run(() -> window.<ToggleButton>control("parallelButton").fire());
        assertTrue(viewModel.getPipeline().parallel());
        assertTrue(window.<ToggleButton>control("parallelButton").isSelected());
        assertFalse(window.<ToggleButton>control("sequentialButton").isSelected());
    }

    @Test
    void theCurrentLineIsMarked() throws Exception {
        final var window = Window.open();
        final var lines = window.<VBox>control("codeBox").getChildren();
        assertEquals(6, lines.size());

        Fx.run(window.viewModel()::stepForward);

        assertEquals(List.of(true, false, false, false, false, false), lines.stream().map(line ->
                line.getPseudoClassStates().contains(PseudoClass.getPseudoClass("current"))).toList());
    }

    @Test
    void thePropertiesChangeTheStation() throws Exception {
        final var window = Window.open();
        final var viewModel = window.viewModel();
        Fx.run(() -> viewModel.selectedProperty().set(1));
        final var root = window.<PropertiesPane>control("propertiesPane");
        assertNull(root.lookup("#argument"));

        Fx.run(() -> {
            @SuppressWarnings("unchecked")
            final var functions = (ComboBox<StationDetails.Option>) root.lookup("#function");
            functions.setValue(functions.getItems().stream().filter(option -> option.value().equals("greaterThan"))
                    .findFirst().orElseThrow());
        });
        final var argument = (TextField) root.lookup("#argument");
        assertEquals("5", argument.getText());

        Fx.run(() -> argument.setText("x"));
        assertTrue(argument.getPseudoClassStates().contains(PseudoClass.getPseudoClass("wrong")));
        Fx.run(() -> argument.setText("7"));
        assertSame(argument, root.lookup("#argument"));
        assertEquals("7", viewModel.getPipeline().stations().get(1).argument());

        Fx.run(viewModel::undo);
        assertEquals("5", argument.getText());
        Fx.run(viewModel::undo);
        assertEquals("even", viewModel.getPipeline().stations().get(1).get(Parameter.FUNCTION));
        assertFalse(viewModel.undoableProperty().get());
    }

    /// A text field cannot show a line break, but it must not take it away.
    @Test
    void showingAStationDoesNotChangeIt() throws Exception {
        final var window = Window.open();
        final var viewModel = window.viewModel();
        for (final var operation : Operation.values()) {
            final var stations = new ArrayList<Station>();
            if (!operation.isSource()) {
                stations.add(new Station(Operation.WORDS));
            }
            final var station = new Station(operation);
            stations.add(operation == Operation.JOINING ? station.with(Parameter.SEPARATOR, "\n") : station);
            final var pipeline = new Pipeline(stations, false);
            Fx.run(() -> {
                viewModel.setPipeline(pipeline);
                viewModel.selectedProperty().set(stations.size() - 1);
            });
            assertEquals(pipeline, viewModel.getPipeline());
        }
    }

    @Test
    void thePaletteAddsStations() throws Exception {
        final var window = Window.open();
        final var entries = window.<PalettePane>control("palettePane").lookupAll(".palette-entry").stream()
                .map(Button.class::cast).toList();
        assertEquals(Operation.values().length, entries.size());

        Fx.run(() -> entries.stream().filter(entry -> entry.getText().equals("distinct")).findFirst().orElseThrow()
                .fire());

        final var viewModel = window.viewModel();
        assertEquals(Operation.DISTINCT, viewModel.getPipeline().stations().get(viewModel.selectedProperty().get())
                .operation());
    }

    @Test
    void everyTextFitsWithTheRealFonts() throws Exception {
        final var window = Window.open();
        final var view = window.<DiagramView>control("diagramView");
        Fx.run(() -> {
            window.scene().getRoot().applyCss();
            window.scene().getRoot().layout();
            for (var step = 0; step <= window.viewModel().stepCountProperty().get(); step++) {
                window.viewModel().stepProperty().set(step);
                window.scene().getRoot().applyCss();
                window.scene().getRoot().layout();
                view.lookupAll(".text").forEach(text ->
                        assertFalse(((Text) text).getText().endsWith("..."), ((Text) text).getText()));
            }
        });
    }

    @Test
    void theCurrentStationIsAlwaysVisible() throws Exception {
        final var window = Window.open();
        final var view = window.<DiagramView>control("diagramView");
        final var stations = new ArrayList<Station>();
        stations.add(new Station(Operation.NUMBERS));
        stations.addAll(Collections.nCopies(13, new Station(Operation.MAP)
                .with(Parameter.FUNCTION, "plus").with(Parameter.ARGUMENT, "1")));
        stations.add(new Station(Operation.TO_LIST));

        Fx.run(() -> {
            window.scene().getRoot().applyCss();
            window.scene().getRoot().layout();
            window.viewModel().setPipeline(new Pipeline(stations, false));
            for (var step = 0; step < 40; step++) {
                window.viewModel().stepForward();
                window.scene().getRoot().applyCss();
                window.scene().getRoot().layout();
                final var current = view.lookupAll(".station").stream().filter(station ->
                        station.getPseudoClassStates().contains(PseudoClass.getPseudoClass("current"))).findFirst()
                        .orElseThrow();
                final var place = current.localToScene(current.getLayoutBounds());
                final var visible = view.localToScene(view.getLayoutBounds());
                assertTrue(visible.getMinX() <= place.getMinX() && place.getMaxX() <= visible.getMaxX(),
                        place + " is not in " + visible);
            }
        });
    }

    @Test
    void theAboutDialogBringsItsStylesheet() throws Exception {
        assertEquals(List.of(MainView.getStylesheet()),
                Fx.call(() -> List.copyOf(new AboutPane(AboutInfo.ofRuntime()).getStylesheets())));
    }

    /// Renders a pipeline at a step: `mvnw test -Dtest=MainViewTest -Dscreenshots=target/screenshots`.
    @Test
    @EnabledIfSystemProperty(named = "screenshots", matches = ".+")
    void renderPipelines() throws Exception {
        final var pipelines = Map.of(
                "simple", new MainViewModel(new TestDialogs()).getPipeline(),
                "flat", new Pipeline(new Station(Operation.PERSONS), new Station(Operation.FLAT_MAP)
                        .with(Parameter.FUNCTION, "pets"), new Station(Operation.FILTER)
                        .with(Parameter.FUNCTION, "isSpecies").with(Parameter.ARGUMENT, "CAT"),
                        new Station(Operation.TO_LIST)),
                "groups", new Pipeline(new Station(Operation.CONCAT_WORDS),
                        new Station(Operation.MAP).with(Parameter.FUNCTION, "upperCase"),
                        new Station(Operation.GROUPING_BY).with(Parameter.FUNCTION, "length")),
                "parallel", new Pipeline(List.of(new Station(Operation.RANGE).with(Parameter.TO, "17"),
                        new Station(Operation.FILTER), new Station(Operation.MAP), new Station(Operation.REDUCE)),
                        true));
        for (final var entry : pipelines.entrySet()) {
            for (final var dark : List.of(false, true)) {
                Locale.setDefault(dark ? Locale.GERMANY : Locale.US);
                final var window = Window.open();
                final var image = Fx.call(() -> {
                    window.viewModel().appearanceProperty().set(dark ? Appearance.DARK : Appearance.LIGHT);
                    window.viewModel().setPipeline(entry.getValue());
                    window.viewModel().selectedProperty().set(1);
                    window.viewModel().stepProperty().set(window.viewModel().stepCountProperty().get() * 3 / 5);
                    return window.scene().snapshot(null);
                });
                Fx.write(image, Path.of(System.getProperty("screenshots"),
                        entry.getKey() + (dark ? "-dark.png" : ".png")));
            }
        }
        Locale.setDefault(Locale.US);
    }

    /// The content of a main window.
    private record Window(FXMLLoader loader, Scene scene) {

        static Window open() throws Exception {
            return Fx.call(() -> {
                final var loader = MainView.load();
                return new Window(loader, new Scene(loader.<Parent>getRoot(), WIDTH, HEIGHT));
            });
        }

        MainViewModel viewModel() {
            return this.loader.<MainViewController>getController().getViewModel();
        }

        @SuppressWarnings("unchecked")
        <T> T control(final String id) {
            return (T) this.loader.getNamespace().get(id);
        }
    }
}
