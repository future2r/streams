package name.ulbricht.streams;

import java.text.MessageFormat;
import java.util.ResourceBundle;

/// Gives access to the localized texts of the application in the default locale.
public final class Messages {

    private static final String BUNDLE_NAME = "name.ulbricht.streams.i18n.messages";

    private Messages() {
    }

    /// Returns all texts; FXML files use them through the `%key` syntax.
    ///
    /// @return the resource bundle for the default locale
    public static ResourceBundle getBundle() {
        return ResourceBundle.getBundle(BUNDLE_NAME);
    }

    /// Returns a text and fills in its arguments.
    ///
    /// @param key       the key of the text
    /// @param arguments the values for the placeholders of the text
    /// @return the localized text
    public static String format(final String key, final Object... arguments) {
        return new MessageFormat(getBundle().getString(key)).format(arguments);
    }
}
