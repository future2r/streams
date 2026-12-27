package name.ulbricht.streams.settings;

/// How fast the steps follow each other.
public enum Speed {

    /// Slow enough to read every explanation.
    SLOW(2000),

    /// A little more than a second per step.
    NORMAL(1100),

    /// Several steps per second.
    FAST(350),

    /// Shows only the course.
    VERY_FAST(80);

    private final int millis;

    Speed(final int millis) {
        this.millis = millis;
    }

    /// Returns the time between two steps.
    ///
    /// @return the milliseconds
    public int millis() {
        return this.millis;
    }
}
