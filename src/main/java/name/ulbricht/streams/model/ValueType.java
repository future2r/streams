package name.ulbricht.streams.model;

import java.util.Optional;

/// The type of the elements between two stations.
///
/// @param kind    the kind of value
/// @param element the type of the elements of a list, empty for all other kinds
public record ValueType(Kind kind, Optional<ValueType> element) {

    /// The kinds of values.
    public enum Kind {

        /// An `int`, the element of an `IntStream`.
        INT("int"),

        /// An `Integer`.
        INTEGER("Integer"),

        /// A `String`.
        STRING("String"),

        /// A [Person] of the sample data.
        PERSON("Person"),

        /// A [Pet] of the sample data.
        PET("Pet"),

        /// A `List` of another type.
        LIST("List");

        private final String javaName;

        Kind(final String javaName) {
            this.javaName = javaName;
        }
    }

    /// The type `int`.
    public static final ValueType INT = new ValueType(Kind.INT, Optional.empty());

    /// The type `Integer`.
    public static final ValueType INTEGER = new ValueType(Kind.INTEGER, Optional.empty());

    /// The type `String`.
    public static final ValueType STRING = new ValueType(Kind.STRING, Optional.empty());

    /// The type [Person].
    public static final ValueType PERSON = new ValueType(Kind.PERSON, Optional.empty());

    /// The type [Pet].
    public static final ValueType PET = new ValueType(Kind.PET, Optional.empty());

    /// Returns the type of a list.
    ///
    /// @param element the type of its elements
    /// @return the type
    public static ValueType listOf(final ValueType element) {
        return new ValueType(Kind.LIST, Optional.of(element));
    }

    /// Returns the type of the objects that hold such values.
    ///
    /// @return `Integer` for `int`, otherwise the type itself
    public ValueType boxed() {
        return this.kind == Kind.INT ? INTEGER : this;
    }

    /// Tells whether the values have a natural order.
    ///
    /// @return `true` for numbers and strings
    public boolean isComparable() {
        return this.kind == Kind.INTEGER || this.kind == Kind.STRING;
    }

    /// Returns the type of a stream of such elements as it is written in Java.
    ///
    /// @return the name, such as `Stream<Integer>` or `IntStream`
    public String streamName() {
        return this.kind == Kind.INT ? "IntStream" : "Stream<" + javaName() + ">";
    }

    /// Returns the type as it is written in Java.
    ///
    /// @return the name, such as `List<Integer>`
    public String javaName() {
        return this.element.map(type -> this.kind.javaName + "<" + type.javaName() + ">").orElse(this.kind.javaName);
    }
}
