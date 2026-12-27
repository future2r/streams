package name.ulbricht.streams.view;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.css.PseudoClass;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Shape;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

import name.ulbricht.streams.diagram.Box;
import name.ulbricht.streams.diagram.Diagram;
import name.ulbricht.streams.diagram.DiagramLayout;
import name.ulbricht.streams.diagram.Item;
import name.ulbricht.streams.diagram.TextStyle;

/// Draws the picture of the pipeline. The mouse selects and moves stations and tracks elements, and the wheel
/// with the control key zooms.
public final class DiagramView extends ScrollPane {

    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass WRONG = PseudoClass.getPseudoClass("wrong");
    private static final PseudoClass TRACKED = PseudoClass.getPseudoClass("tracked");
    private static final PseudoClass UNRELATED = PseudoClass.getPseudoClass("unrelated");
    private static final PseudoClass GONE = PseudoClass.getPseudoClass("gone");
    private static final PseudoClass MUTED = PseudoClass.getPseudoClass("muted");

    /// How far an arrowhead reaches back.
    private static final double ARROW_LENGTH = 9;

    /// The part of the time of a step in which an element moves.
    private static final double MOVING_PART = 0.6;
    private static final double MAX_MOVING_MILLIS = 700;

    /// A station that the user is moving.
    ///
    /// @param station the station
    /// @param node    what shows it
    /// @param start   where the mouse was pressed, in the coordinates of the picture
    private record Drag(Item.Station station, Node node, Point2D start) {
    }

    private final Map<TextStyle, Font> fonts = new EnumMap<>(TextStyle.class);
    private final Text measuringText = new Text();
    private final Pane picture = new Pane();
    private MainViewModel viewModel;
    private DiagramLayout layout;
    private Diagram diagram;
    private Optional<ParallelTransition> movement = Optional.empty();
    private int shownStep;
    private Optional<Drag> drag = Optional.empty();
    private Optional<Node> mark = Optional.empty();

    /// Creates an empty view.
    public DiagramView() {
        getStyleClass().add("diagram-view");
        final var size = Font.getDefault().getSize();
        this.fonts.put(TextStyle.CODE_TITLE, Font.font(Fonts.CODE_FAMILY, FontWeight.BOLD, size * 1.15));
        this.fonts.put(TextStyle.CODE, Font.font(Fonts.CODE_FAMILY, size));
        this.fonts.put(TextStyle.BODY, Font.font(size));
        this.fonts.put(TextStyle.STRONG, Font.font(null, FontWeight.BOLD, size));
        this.fonts.put(TextStyle.SMALL, Font.font(size * 0.95));
        this.picture.getStyleClass().add("diagram");
        final var background = new StackPane(new Group(this.picture));
        background.getStyleClass().add("diagram-background");
        background.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            // moving the picture with the mouse is no click
            if (event.getButton() == MouseButton.PRIMARY && event.isStillSincePress()) {
                this.viewModel.clearSelection();
            }
        });
        setContent(background);
        setFitToWidth(true);
        setFitToHeight(true);
        setPannable(true);
        addEventFilter(ScrollEvent.SCROLL, this::handleScroll);
    }

    /// Shows the pipeline of a view model from now on.
    ///
    /// @param newViewModel the view model
    void bind(final MainViewModel newViewModel) {
        this.viewModel = newViewModel;
        final var scale = new Scale();
        scale.xProperty().bind(newViewModel.zoomProperty());
        scale.yProperty().bind(newViewModel.zoomProperty());
        this.picture.getTransforms().add(scale);
        newViewModel.runProperty().subscribe(run -> {
            this.layout = new DiagramLayout(run.pipeline(), run.analysis(), run.recording(), this::width);
            show();
            adaptZoom();
        });
        viewportBoundsProperty().subscribe(this::adaptZoom);
        newViewModel.stepProperty().subscribe(this::show);
        newViewModel.selectedProperty().subscribe(this::show);
        newViewModel.trackProperty().subscribe(this::show);
    }

    /// Chooses the scale so that the whole picture is visible, but does not enlarge it.
    void fit() {
        this.viewModel.zoomTo(Math.min(1, fittingScale()));
    }

    private void adaptZoom() {
        // before the first layout, there is no size to adapt to
        if (getViewportBounds().getWidth() > 0) {
            this.viewModel.adaptZoom(fittingScale());
        }
    }

    private double fittingScale() {
        final var visible = getViewportBounds();
        return Math.min(visible.getWidth() / this.diagram.width(), visible.getHeight() / this.diagram.height());
    }

    /// Draws the picture once more, in its own size and without marking the selected station.
    ///
    /// @return the picture, for a file
    Picture createPicture() {
        final var copy = new Pane();
        copy.getChildren().setAll(this.diagram.items().stream().map(DiagramView::withoutSelection).map(this::draw)
                .toList());
        final var background = new StackPane(copy);
        background.getStyleClass().add("diagram-background");
        final var scene = new Scene(background, Math.ceil(this.diagram.width()), Math.ceil(this.diagram.height()));
        scene.getStylesheets().setAll(getScene().getStylesheets());
        scene.getPreferences().setColorScheme(getScene().getPreferences().getColorScheme());
        background.applyCss();
        background.layout();
        return new ScenePicture(scene);
    }

    private static Item withoutSelection(final Item item) {
        return !(item instanceof final Item.Station station) ? item : new Item.Station(station.box(), station.index(),
                station.title(), station.subtitle(), station.fullText(), station.group(), station.movable(),
                station.current(), false, station.wrong());
    }

    /// Returns what is shown.
    Diagram getDiagram() {
        return this.diagram;
    }

    private double width(final String text, final TextStyle style) {
        this.measuringText.setFont(this.fonts.get(style));
        this.measuringText.setText(text);
        return this.measuringText.getLayoutBounds().getWidth();
    }

    private void handleScroll(final ScrollEvent event) {
        if (event.isShortcutDown()) {
            if (event.getDeltaY() > 0) {
                this.viewModel.zoomIn();
            } else if (event.getDeltaY() < 0) {
                this.viewModel.zoomOut();
            }
            event.consume();
        }
    }

    private void show() {
        this.movement.ifPresent(ParallelTransition::stop);
        // the nodes of a station being moved are replaced
        this.drag = Optional.empty();
        this.mark = Optional.empty();
        final var step = this.viewModel.stepProperty().get();
        final var selected = this.viewModel.selectedProperty().get();
        this.diagram = this.layout.at(step, selected == MainViewModel.NONE ? OptionalInt.empty()
                : OptionalInt.of(selected), this.viewModel.trackProperty().get());
        this.picture.getChildren().setAll(this.diagram.items().stream().map(this::draw).toList());
        this.picture.setMinSize(this.diagram.width(), this.diagram.height());
        this.picture.setPrefSize(this.diagram.width(), this.diagram.height());
        this.picture.setMaxSize(this.diagram.width(), this.diagram.height());
        this.movement = step == this.shownStep + 1 ? Optional.of(move()) : Optional.empty();
        this.shownStep = step;
        reveal();
    }

    /// Moves the elements of the step to their places.
    private ParallelTransition move() {
        final var millis = Math.min(this.viewModel.speedProperty().get().millis() * MOVING_PART, MAX_MOVING_MILLIS);
        final var transition = new ParallelTransition();
        final var items = this.diagram.items();
        for (var i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof final Item.Element element && element.start().isPresent()) {
                final var single = new TranslateTransition(Duration.millis(millis),
                        this.picture.getChildren().get(i));
                single.setFromX(element.start().get().x() - element.box().x());
                single.setFromY(element.start().get().y() - element.box().y());
                single.setToX(0);
                single.setToY(0);
                transition.getChildren().add(single);
            }
        }
        transition.play();
        return transition;
    }

    /// Scrolls so that the station of the current step is visible.
    private void reveal() {
        this.diagram.items().stream().filter(item -> item instanceof final Item.Station station && station.current())
                .findFirst().ifPresent(item -> {
                    layout();
                    final var bounds = getContent().sceneToLocal(this.picture.localToScene(boundsOf(item.box())));
                    final var visible = getViewportBounds();
                    final var hidden = getContent().getLayoutBounds().getWidth() - visible.getWidth();
                    if (hidden > 0 && (bounds.getMinX() < -visible.getMinX()
                            || bounds.getMaxX() > -visible.getMinX() + visible.getWidth())) {
                        setHvalue(Math.clamp((bounds.getCenterX() - visible.getWidth() / 2) / hidden, 0, 1));
                    }
                });
    }

    private static Bounds boundsOf(final Box box) {
        return new BoundingBox(box.x(), box.y(), box.width(), box.height());
    }

    private Node draw(final Item item) {
        return switch (item) {
            case final Item.Station station -> drawStation(station);
            case final Item.Element element -> drawElement(element);
            case final Item.Caption caption -> drawCaption(caption);
            case final Item.Panel panel -> drawPanel(panel);
            case final Item.Connection connection -> drawConnection(connection);
        };
    }

    private Node drawStation(final Item.Station station) {
        final var title = new Label(station.title());
        title.setFont(this.fonts.get(TextStyle.CODE_TITLE));
        final var subtitle = new Label(station.subtitle());
        subtitle.setFont(this.fonts.get(TextStyle.BODY));
        final var box = new VBox(title, subtitle);
        box.getStyleClass().addAll("station", station.group().name().toLowerCase(Locale.ROOT));
        box.pseudoClassStateChanged(CURRENT, station.current());
        box.pseudoClassStateChanged(SELECTED, station.selected());
        box.pseudoClassStateChanged(WRONG, station.wrong());
        if (!station.subtitle().equals(station.fullText())) {
            Tooltip.install(box, tooltip(station.fullText()));
        }
        box.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.isStillSincePress()) {
                this.viewModel.selectedProperty().set(station.index());
                event.consume();
            }
        });
        if (station.movable()) {
            makeMovable(box, station);
        }
        return place(box, station.box());
    }

    private void makeMovable(final Node node, final Item.Station station) {
        node.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                this.drag = Optional.of(new Drag(station, node, positionOf(event)));
            }
        });
        node.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            if (event.isPrimaryButtonDown()) {
                this.drag.filter(_ -> !event.isStillSincePress()).ifPresent(dragged -> drag(dragged, event));
                // otherwise, the whole picture would move
                event.consume();
            }
        });
        node.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && !event.isStillSincePress()) {
                this.drag.ifPresent(dragged -> drop(dragged, event));
            }
        });
    }

    private Point2D positionOf(final MouseEvent event) {
        return this.picture.sceneToLocal(event.getSceneX(), event.getSceneY());
    }

    private void drag(final Drag dragged, final MouseEvent event) {
        this.viewModel.pause();
        final var distance = positionOf(event).subtract(dragged.start());
        final var box = dragged.station().box();
        dragged.node().setViewOrder(-1);
        // outside, it would make the picture larger and move it
        dragged.node().setTranslateX(Math.clamp(distance.getX(), -box.x(), this.diagram.width() - box.right()));
        dragged.node().setTranslateY(Math.clamp(distance.getY(), -box.y(), this.diagram.height() - box.bottom()));
        final var index = dragged.station().index();
        this.mark.ifPresent(this.picture.getChildren()::remove);
        this.mark = this.diagram.markOf(index, targetOf(dragged, event)).map(DiagramView::drawConnection);
        this.mark.ifPresent(node -> {
            node.getStyleClass().add("drop-mark");
            this.picture.getChildren().add(node);
        });
    }

    private void drop(final Drag dragged, final MouseEvent event) {
        final var target = targetOf(dragged, event);
        // back to its place; if it moves, a new picture follows
        show();
        this.viewModel.moveStation(dragged.station().index(), target);
    }

    private int targetOf(final Drag dragged, final MouseEvent event) {
        return this.diagram.targetOf(dragged.station().index(), dragged.station().box().centerX()
                + positionOf(event).getX() - dragged.start().getX());
    }

    private Node drawElement(final Item.Element element) {
        final var label = new Label(element.text());
        label.setFont(this.fonts.get(TextStyle.STRONG));
        label.getStyleClass().addAll("element",
                element.hue().isPresent() ? "hue-" + element.hue().getAsInt() : "hue-none");
        label.pseudoClassStateChanged(CURRENT, element.current());
        label.pseudoClassStateChanged(TRACKED, element.tracking() == Item.Element.Tracking.RELATED);
        label.pseudoClassStateChanged(UNRELATED, element.tracking() == Item.Element.Tracking.UNRELATED);
        element.id().ifPresent(id -> {
            label.getStyleClass().add("trackable");
            label.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.isStillSincePress()) {
                    this.viewModel.track(id);
                    event.consume();
                }
            });
        });
        label.pseudoClassStateChanged(GONE, element.look() == Item.Element.Look.GONE);
        if (!element.text().equals(element.fullText())) {
            label.setTooltip(tooltip(element.fullText()));
        }
        return place(label, element.box());
    }

    private Node drawCaption(final Item.Caption caption) {
        final var label = new Label(caption.text());
        label.setFont(this.fonts.get(caption.style()));
        label.getStyleClass().addAll("caption",
                caption.alignment() == Item.Caption.Alignment.CENTER ? "centered" : "left");
        label.pseudoClassStateChanged(MUTED, caption.muted());
        label.setMouseTransparent(true);
        return place(label, caption.box());
    }

    private static Node drawPanel(final Item.Panel panel) {
        final var region = new Region();
        region.getStyleClass().addAll("panel", panel.kind().name().toLowerCase(Locale.ROOT));
        panel.hue().ifPresent(hue -> region.getStyleClass().add("lane-" + hue));
        return place(region, panel.box());
    }

    private static Node drawConnection(final Item.Connection connection) {
        final var end = connection.toX() - (connection.arrow() ? ARROW_LENGTH - 1 : 0);
        final Shape line;
        if (connection.curved()) {
            final var middle = (connection.fromX() + end) / 2;
            line = new CubicCurve(connection.fromX(), connection.fromY(), middle, connection.fromY(), middle,
                    connection.toY(), end, connection.toY());
        } else {
            line = new Line(connection.fromX(), connection.fromY(), end, connection.toY());
        }
        line.getStyleClass().add("connection");
        final var group = new Group(line);
        if (connection.arrow()) {
            final var head = new Polygon(connection.toX() - ARROW_LENGTH, connection.toY() - ARROW_LENGTH / 2,
                    connection.toX(), connection.toY(), connection.toX() - ARROW_LENGTH,
                    connection.toY() + ARROW_LENGTH / 2);
            head.getStyleClass().add("arrow");
            group.getChildren().add(head);
        }
        group.getStyleClass().add("line");
        group.pseudoClassStateChanged(TRACKED, connection.tracked());
        group.setMouseTransparent(true);
        return group;
    }

    private static Tooltip tooltip(final String text) {
        final var tooltip = new Tooltip(text);
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(500);
        return tooltip;
    }

    private static Node place(final Region region, final Box box) {
        region.setMinSize(box.width(), box.height());
        region.setPrefSize(box.width(), box.height());
        region.setMaxSize(box.width(), box.height());
        region.relocate(box.x(), box.y());
        return region;
    }
}
