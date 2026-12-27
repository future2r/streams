package name.ulbricht.streams.diagram;

import java.util.Optional;
import java.util.OptionalInt;

import name.ulbricht.streams.model.Operation;

/// Something in the picture of a pipeline.
public sealed interface Item {

    /// A station of the pipeline.
    ///
    /// @param box      its place
    /// @param index    its index in the pipeline
    /// @param title    the name of the operation
    /// @param subtitle its parameters, shortened if they are too long
    /// @param fullText the complete parameters
    /// @param group    the group of the operation
    /// @param movable  whether it can change places with its neighbors
    /// @param current  whether the current step happens here
    /// @param selected whether it is selected
    /// @param wrong    whether it keeps the pipeline from running
    record Station(Box box, int index, String title, String subtitle, String fullText, Operation.Group group,
            boolean movable, boolean current, boolean selected, boolean wrong) implements Item {

        /// Returns the same station, but not selected.
        ///
        /// @return the other station
        public Station withoutSelection() {
            return new Station(this.box, this.index, this.title, this.subtitle, this.fullText, this.group,
                    this.movable, this.current, false, this.wrong);
        }
    }

    /// An element.
    ///
    /// @param box      its place
    /// @param id       the id of its token, or empty if it only looks like an element
    /// @param text     the value, shortened if it is too long
    /// @param fullText the complete value
    /// @param look     how it is drawn
    /// @param hue      the number of its color, or empty if it was made from several elements
    /// @param current  whether the current step is about it
    /// @param tracking what it has to do with the tracked element
    /// @param start    where it comes from in the current step, empty if it does not move
    record Element(Box box, OptionalInt id, String text, String fullText, Look look, OptionalInt hue, boolean current,
            Tracking tracking, Optional<Box> start) implements Item {

        /// Returns the same element, but moving to its place in the current step.
        ///
        /// @param from where it comes from
        /// @return the other element
        Element movingFrom(final Box from) {
            return new Element(this.box, this.id, this.text, this.fullText, this.look, this.hue, this.current,
                    this.tracking, Optional.of(from));
        }

        /// What an element has to do with the tracked one.
        public enum Tracking {

            /// No element is tracked.
            NONE,

            /// It belongs to the tracked element.
            RELATED,

            /// It has nothing to do with the tracked element.
            UNRELATED
        }

        /// The ways to draw an element.
        public enum Look {

            /// It is here.
            PRESENT,

            /// It was here.
            GONE
        }
    }

    /// A text.
    ///
    /// @param box       its place
    /// @param text      the text
    /// @param style     its font
    /// @param alignment where it is in its place
    /// @param muted     whether it stays in the background
    record Caption(Box box, String text, TextStyle style, Alignment alignment, boolean muted) implements Item {

        /// Where a text is in its place.
        public enum Alignment {

            /// At the left edge.
            LEFT,

            /// In the middle.
            CENTER
        }
    }

    /// An area with other items in it.
    ///
    /// @param box  its place
    /// @param kind what it is for
    /// @param hue  the number of the color of its thread, if it has one
    record Panel(Box box, Kind kind, OptionalInt hue) implements Item {

        /// What an area is for.
        public enum Kind {

            /// Shows what happens in a station.
            DETAILS,

            /// A group of a collector or a block of a parallel stream.
            GROUP,

            /// A group or block where something happens at the moment.
            ACTIVE,

            /// Something that has not started yet.
            OPEN,

            /// A part of the source or a result.
            RESULT
        }
    }

    /// A line on which elements move. It may touch other items.
    ///
    /// @param fromX   the start
    /// @param fromY   the start
    /// @param toX     the end
    /// @param toY     the end
    /// @param curved  whether it is a curve instead of a straight line
    /// @param arrow   whether it has an arrow at its end
    /// @param tracked whether the tracked element has moved on it
    record Connection(double fromX, double fromY, double toX, double toY, boolean curved, boolean arrow,
            boolean tracked) implements Item {

        static Connection line(final double fromX, final double fromY, final double toX, final double toY) {
            return new Connection(fromX, fromY, toX, toY, false, false, false);
        }

        static Connection arrow(final double fromX, final double fromY, final double toX, final double toY) {
            return new Connection(fromX, fromY, toX, toY, false, true, false);
        }

        static Connection curve(final double fromX, final double fromY, final double toX, final double toY) {
            return new Connection(fromX, fromY, toX, toY, true, false, false);
        }

        static Connection curvedArrow(final double fromX, final double fromY, final double toX, final double toY) {
            return new Connection(fromX, fromY, toX, toY, true, true, false);
        }

        Connection withTracked(final boolean newTracked) {
            return new Connection(this.fromX, this.fromY, this.toX, this.toY, this.curved, this.arrow, newTracked);
        }

        @Override
        public Box box() {
            return new Box(Math.min(this.fromX, this.toX), Math.min(this.fromY, this.toY),
                    Math.abs(this.toX - this.fromX), Math.abs(this.toY - this.fromY));
        }
    }

    /// Returns the place of the item.
    ///
    /// @return the rectangle around it
    Box box();
}
