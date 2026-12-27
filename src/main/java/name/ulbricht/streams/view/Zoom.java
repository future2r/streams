package name.ulbricht.streams.view;

import javafx.beans.property.SimpleDoubleProperty;

/// The scale of the picture, which stays between its limits. It follows the space there is until the user chooses one.
final class Zoom extends SimpleDoubleProperty {

    private static final double MIN = 0.4;
    private static final double MAX = 2.5;
    private static final double FACTOR = 1.15;

    /// The smallest scale that is chosen without the user, so that the texts stay readable.
    private static final double MIN_ADAPTED = 0.7;

    private boolean adapting;

    Zoom() {
        super(1);
    }

    @Override
    public void set(final double newValue) {
        super.set(Math.clamp(newValue, MIN, MAX));
    }

    /// Follows the space there is again.
    void startAdapting() {
        this.adapting = true;
    }

    /// Follows the space there is, if the user has not chosen a scale.
    ///
    /// @param scale the scale at which the whole picture is visible
    void adapt(final double scale) {
        if (this.adapting) {
            set(Math.clamp(scale, MIN_ADAPTED, 1));
        }
    }

    /// Takes the scale that the user has chosen.
    void choose(final double scale) {
        this.adapting = false;
        set(scale);
    }

    void enlarge() {
        choose(get() * FACTOR);
    }

    void reduce() {
        choose(get() / FACTOR);
    }
}
