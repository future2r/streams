package name.ulbricht.streams.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/// Explains a pipeline, possibly in several languages.
///
/// @param texts the texts by their language tags; the tag [#ANY_LANGUAGE] stands for a text without a language
public record Description(Map<String, String> texts) {

    /// The tag of a text whose language is not known.
    public static final String ANY_LANGUAGE = "";

    /// No description.
    public static final Description NONE = new Description(Map.of());

    /// Copies the texts and keeps their order.
    public Description {
        texts = Collections.unmodifiableMap(new LinkedHashMap<>(texts));
    }

    /// Creates a description without a language.
    ///
    /// @param text the text; an empty one is no description
    /// @return the description
    public static Description of(final String text) {
        return text.isEmpty() ? NONE : new Description(Map.of(ANY_LANGUAGE, text));
    }

    /// Returns the text that suits a user best: in the same language, without a language, in English, or the first.
    ///
    /// @param locale the locale of the user
    /// @return the text, empty if there is none
    public String text(final Locale locale) {
        return find(tag -> isIn(tag, locale)).or(() -> find(ANY_LANGUAGE::equals))
                .or(() -> find(tag -> isIn(tag, Locale.ENGLISH))).or(() -> find(_ -> true)).orElse("");
    }

    private Optional<String> find(final Predicate<String> condition) {
        return this.texts.entrySet().stream().filter(text -> condition.test(text.getKey())).map(Map.Entry::getValue)
                .findFirst();
    }

    private static boolean isIn(final String tag, final Locale locale) {
        return !tag.equals(ANY_LANGUAGE) && Locale.forLanguageTag(tag).getLanguage().equals(locale.getLanguage());
    }
}
