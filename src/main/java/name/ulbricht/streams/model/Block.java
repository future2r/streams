package name.ulbricht.streams.model;

import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/// A ready-made function that a station applies to its elements, such as "even" for `filter`. Many blocks take an
/// argument, such as the limit of "greater than". The catalog is [Blocks].
public final class Block {

    /// What a block is used for.
    public enum Kind {

        /// A condition.
        PREDICATE,

        /// Turns one value into another; also the key to sort or group by.
        MAPPER,

        /// Turns one value into any number of values.
        FLATTENER,

        /// Combines two values of a type into one, starting from an identity.
        OPERATOR
    }

    private final String id;
    private final Kind kind;
    private final Predicate<ValueType> input;
    private final Function<ValueType, ValueType> output;
    private final Argument argument;
    private final String defaultArgument;
    private final Function<String, ?> factory;
    private final String code;
    private final String secondCode;

    Block(final String id, final Kind kind, final Predicate<ValueType> input,
            final Function<ValueType, ValueType> output, final Argument argument, final String defaultArgument,
            final Function<String, ?> factory, final String code, final String secondCode) {
        this.id = id;
        this.kind = kind;
        this.input = input;
        this.output = output;
        this.argument = argument;
        this.defaultArgument = defaultArgument;
        this.factory = factory;
        this.code = code;
        this.secondCode = secondCode;
    }

    /// Returns the name in files and in the keys of the texts.
    ///
    /// @return the id, unique in [Blocks]
    public String id() {
        return this.id;
    }

    /// Returns what the block is used for.
    ///
    /// @return the kind
    public Kind kind() {
        return this.kind;
    }

    /// Returns the argument the block takes.
    ///
    /// @return the kind of argument, [Argument#NONE] if there is none
    public Argument argument() {
        return this.argument;
    }

    /// Returns the argument a new station starts with.
    ///
    /// @return the text, empty if the block takes none
    public String defaultArgument() {
        return this.defaultArgument;
    }

    /// Tells whether the block can be applied to the elements of a group, before they are collected.
    ///
    /// @return `true` for a mapper, a predicate and a flattener without an argument
    public boolean isDownstreamFunction() {
        return this.kind != Kind.OPERATOR && this.argument == Argument.NONE;
    }

    /// Tells whether the block can be applied to values of a type.
    ///
    /// @param type the type of the values
    /// @return `true` if it can
    public boolean accepts(final ValueType type) {
        return this.input.test(type.boxed());
    }

    /// Returns the type of the values the block makes. It works with objects, so this is never `int`.
    ///
    /// @param type the type of the values it gets, which it has to accept
    /// @return the type; for a predicate, that of the values it gets
    public ValueType outputType(final ValueType type) {
        return this.output.apply(type.boxed());
    }

    /// Returns the function of a [Kind#PREDICATE].
    ///
    /// @param text a valid argument
    /// @return the condition
    public Predicate<Object> predicate(final String text) {
        return create(Kind.PREDICATE, text);
    }

    /// Returns the function of a [Kind#MAPPER].
    ///
    /// @param text a valid argument
    /// @return the function
    public Function<Object, Object> mapper(final String text) {
        return create(Kind.MAPPER, text);
    }

    /// Returns the function of a [Kind#FLATTENER].
    ///
    /// @param text a valid argument
    /// @return the function
    public Function<Object, Stream<Object>> flattener(final String text) {
        return create(Kind.FLATTENER, text);
    }

    /// Returns the function of a [Kind#OPERATOR].
    ///
    /// @return the function
    public BinaryOperator<Object> operator() {
        return create(Kind.OPERATOR, "");
    }

    /// Returns the value a [Kind#OPERATOR] starts from.
    ///
    /// @return the identity of the operator
    public Object identity() {
        return Blocks.identityOf(this);
    }

    /// Returns the function as Java code.
    ///
    /// @param text a valid argument
    /// @return a lambda or a method reference
    public String code(final String text) {
        return this.code.replace("$", this.argument.code(text));
    }

    /// Returns the other form of the code: for a [Kind#FLATTENER] the lambda for `mapMulti`, for a [Kind#OPERATOR]
    /// the identity.
    ///
    /// @return the code
    public String secondCode() {
        return this.secondCode;
    }

    @Override
    public String toString() {
        return this.id;
    }

    // the catalog pairs every kind with its type of function
    @SuppressWarnings("unchecked")
    private <T> T create(final Kind expected, final String text) {
        if (this.kind != expected) {
            throw new IllegalStateException(this.id + " is no " + expected);
        }
        return (T) this.factory.apply(text);
    }
}
