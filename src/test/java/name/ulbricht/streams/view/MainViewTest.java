package name.ulbricht.streams.view;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;

import javafx.application.ColorScheme;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import org.w3c.dom.Element;

import name.ulbricht.streams.diagram.Diagram;
import name.ulbricht.streams.diagram.Item;
import name.ulbricht.streams.library.Example;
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
        assertEquals("Step 0 of " + viewModel.stepCountProperty().get(), window.<Label>control("stepLabel").getText());
        assertTrue(window.<Menu>control("recentMenu").isDisable());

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
            window.layout();
            for (var step = 0; step <= window.viewModel().stepCountProperty().get(); step++) {
                window.viewModel().stepProperty().set(step);
                window.layout();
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
            window.layout();
            window.viewModel().setPipeline(new Pipeline(stations, false));
            for (var step = 0; step < 40; step++) {
                window.viewModel().stepForward();
                window.layout();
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

    @Test
    void theExamplesFitIntoTheWindow() throws Exception {
        final var window = Window.open();
        final var view = window.<DiagramView>control("diagramView");
        final var items = window.<Menu>control("examplesMenu").getItems().stream()
                .flatMap(topic -> ((Menu) topic).getItems().stream()).toList();
        assertEquals(Example.values().length, items.size());
        for (final var item : items) {
            Fx.run(() -> {
                item.fire();
                window.layout();
            });
            final var zoom = window.viewModel().zoomProperty().get();
            final var space = view.getViewportBounds();
            assertTrue(view.getDiagram().width() * zoom <= space.getWidth() + 1
                    && view.getDiagram().height() * zoom <= space.getHeight() + 1, item.getText());
        }
    }

    @Test
    void theDescriptionCanBeChangedWhileNoStationIsSelected() throws Exception {
        final var window = Window.open();
        final var viewModel = window.viewModel();
        final var area = (TextArea) window.<PropertiesPane>control("propertiesPane").lookup("#descriptionArea");
        assertEquals(Example.FIRST_STEPS.load().description().text(Locale.getDefault()), area.getText());
        assertFalse(viewModel.files().dirtyProperty().get());

        Fx.run(() -> area.appendText("!"));
        assertTrue(viewModel.getPipeline().description().text(Locale.getDefault()).endsWith("!"));
        Fx.run(viewModel::undo);
        assertFalse(area.getText().endsWith("!"));

        Fx.run(() -> viewModel.selectedProperty().set(1));
        assertFalse(area.getParent().getParent().isVisible());
    }

    @Test
    void theMouseMovesAStation() throws Exception {
        final var window = Window.open();
        final var viewModel = window.viewModel();
        final var view = window.<DiagramView>control("diagramView");
        Fx.run(() -> {
            window.layout();
            final var stations = view.lookupAll(".station").stream().toList();
            final var from = centerOf(stations.get(1));
            final var to = centerOf(stations.get(2)).add(10, 5);
            press(stations.get(1), from);
            drag(stations.get(1), to);
            assertEquals(1, view.lookupAll(".drop-mark").size());
            drop(stations.get(1), to);
        });

        assertEquals(Operation.MAP, viewModel.getPipeline().stations().get(1).operation());
        assertEquals(Operation.FILTER, viewModel.getPipeline().stations().get(2).operation());
        assertEquals(2, viewModel.selectedProperty().get());
        assertTrue(view.lookupAll(".drop-mark").isEmpty());
    }

    @Test
    void thePictureStaysInItsPlaceWhileAStationMoves() throws Exception {
        final var window = Window.open();
        final var view = window.<DiagramView>control("diagramView");
        Fx.run(() -> {
            window.layout();
            final var stations = view.lookupAll(".station").stream().toList();
            final var place = centerOf(stations.getFirst());
            final var from = centerOf(stations.get(1));
            press(stations.get(1), from);
            for (final var distance : List.of(new Point2D(-900, -300), new Point2D(1500, 900))) {
                drag(stations.get(1), from.add(distance));
                window.layout();
                assertEquals(place, centerOf(stations.getFirst()));
            }
        });
    }

    @Test
    void aClickTracksAnElement() throws Exception {
        final var window = Window.open();
        final var view = window.<DiagramView>control("diagramView");
        final var pane = window.<PropertiesPane>control("propertiesPane");
        Fx.run(() -> {
            window.layout();
            click(view.lookupAll(".element").iterator().next());
        });
        assertTrue(window.viewModel().trackProperty().get().isPresent());
        assertEquals(1, view.lookupAll(".element").stream().filter(element ->
                element.getPseudoClassStates().contains(PseudoClass.getPseudoClass("tracked"))).count());
        assertTrue(pane.lookup(".element-track").isVisible());

        Fx.run(window.viewModel()::clearSelection);
        assertFalse(pane.lookup(".element-track").isVisible());
    }

    @Test
    void thePictureCanBeExported() throws Exception {
        final var window = Window.open();
        final var view = window.<DiagramView>control("diagramView");
        for (final var example : Example.values()) {
            for (final var appearance : List.of(Appearance.LIGHT, Appearance.DARK)) {
                Fx.run(() -> {
                    final var viewModel = window.viewModel();
                    viewModel.appearanceProperty().set(appearance);
                    viewModel.files().openExample(example);
                    viewModel.selectedProperty().set(1);
                    viewModel.stepProperty().set(viewModel.stepCountProperty().get() * 3 / 5);
                    window.layout();
                });
                final var name = example.id() + (appearance == Appearance.DARK ? "-dark" : "");
                final var svg = export(view, Picture.Format.SVG, name);
                final var root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                        .parse(new ByteArrayInputStream(svg)).getDocumentElement();
                checkSvg(root, view.getDiagram());

                final var image = ImageIO.read(new ByteArrayInputStream(export(view, Picture.Format.PNG, name)));
                assertEquals(2 * Math.ceil(view.getDiagram().width()), image.getWidth());
                final var background = ((Element) root.getElementsByTagName("rect").item(0)).getAttribute("fill");
                assertEquals(background, "#%06x".formatted(image.getRGB(0, 0) & 0xFFFFFF));
            }
        }
    }

    /// Checks the size of the picture and that it names every station.
    private static void checkSvg(final Element root, final Diagram diagram) {
        assertEquals(Math.ceil(diagram.width()), Double.parseDouble(root.getAttribute("width")));
        final var texts = root.getElementsByTagName("text");
        final var written = IntStream.range(0, texts.getLength()).mapToObj(i -> texts.item(i).getTextContent())
                .toList();
        final var stations = diagram.items().stream().filter(Item.Station.class::isInstance)
                .map(item -> ((Item.Station) item).title()).toList();
        assertTrue(written.containsAll(stations), written.toString());
    }

    /// Exports the picture; with `-Dscreenshots=…`, it also becomes a file there.
    private static byte[] export(final DiagramView view, final Picture.Format format, final String name)
            throws Exception {
        final var content = Fx.call(() -> {
            final var output = new ByteArrayOutputStream();
            view.createPicture().write(format, output);
            return output.toByteArray();
        });
        final var folder = System.getProperty("screenshots");
        if (folder != null) {
            Files.createDirectories(Path.of(folder));
            Files.write(Path.of(folder, "picture-" + name + format.extension()), content);
        }
        return content;
    }

    @Test
    void anEmptyPipelineAndStrangeCharactersCanBeExported() throws Exception {
        final var window = Window.open();
        final var view = window.<DiagramView>control("diagramView");
        for (final var pipeline : List.of(new Pipeline(), new Pipeline(new Station(Operation.WORDS)
                .with(Parameter.VALUES, "a\u0000b, \uD800, 😀, <&>")))) {
            Fx.run(() -> {
                window.viewModel().setPipeline(pipeline);
                window.layout();
            });
            for (final var format : Picture.Format.values()) {
                final var content = export(view, format, "strange");
                if (format == Picture.Format.SVG) {
                    DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new ByteArrayInputStream(content));
                }
            }
        }
    }

    private static Point2D centerOf(final Node node) {
        final var bounds = node.localToScene(node.getLayoutBounds());
        return new Point2D(bounds.getCenterX(), bounds.getCenterY());
    }

    private static void press(final Node node, final Point2D place) {
        send(node, MouseEvent.MOUSE_PRESSED, place, true);
    }

    private static void drag(final Node node, final Point2D place) {
        send(node, MouseEvent.MOUSE_DRAGGED, place, false);
    }

    private static void drop(final Node node, final Point2D place) {
        send(node, MouseEvent.MOUSE_RELEASED, place, false);
    }

    private static void click(final Node node) {
        send(node, MouseEvent.MOUSE_CLICKED, centerOf(node), true);
    }

    /// Sends an event of the primary button.
    ///
    /// @param still whether the mouse has not moved since the button was pressed
    private static void send(final Node node, final EventType<MouseEvent> type, final Point2D place,
            final boolean still) {
        Event.fireEvent(node, new MouseEvent(type, place.getX(), place.getY(), place.getX(), place.getY(),
                MouseButton.PRIMARY, 1, false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false,
                true, false, still, null));
    }

    /// Renders the examples: `mvnw test -Dtest=MainViewTest -Dscreenshots=target/screenshots`.
    @Test
    @EnabledIfSystemProperty(named = "screenshots", matches = ".+")
    void renderExamples() throws Exception {
        for (final var example : Example.values()) {
            for (final var dark : List.of(false, true)) {
                Locale.setDefault(dark ? Locale.GERMANY : Locale.US);
                Fx.write(render(example, dark), Path.of(System.getProperty("screenshots"),
                        example.id() + (dark ? "-dark.png" : ".png")));
            }
        }
        Locale.setDefault(Locale.US);
    }

    /// Renders the picture of the README: `mvnw test -Dtest=MainViewTest -Dscreenshot=docs/screenshot.png`.
    @Test
    @EnabledIfSystemProperty(named = "screenshot", matches = ".+")
    void renderReadmePicture() throws Exception {
        Fx.write(render(Example.PETS, false), Path.of(System.getProperty("screenshot")));
    }

    private static WritableImage render(final Example example, final boolean dark) throws Exception {
        final var window = Window.open();
        return Fx.call(() -> {
            final var viewModel = window.viewModel();
            viewModel.appearanceProperty().set(dark ? Appearance.DARK : Appearance.LIGHT);
            viewModel.files().openExample(example);
            viewModel.selectedProperty().set(dark ? MainViewModel.NONE : 1);
            viewModel.stepProperty().set(viewModel.stepCountProperty().get() * 3 / 5);
            if (dark) {
                viewModel.runProperty().get().recording().orElseThrow().source().stream().findFirst()
                        .ifPresent(token -> viewModel.track(token.id()));
            }
            window.layout();
            return window.scene().snapshot(null);
        });
    }

    /// The content of a main window.
    private record Window(FXMLLoader loader, Scene scene) {

        static Window open() throws Exception {
            return Fx.call(() -> {
                final var loader = MainView.load();
                return new Window(loader, new Scene(loader.<Parent>getRoot(), WIDTH, HEIGHT));
            });
        }

        void layout() {
            // the second pass adapts the picture to the size it got in the first one
            for (var pass = 0; pass < 2; pass++) {
                this.scene.getRoot().applyCss();
                this.scene.getRoot().layout();
            }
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
