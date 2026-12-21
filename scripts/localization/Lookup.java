import static dev.tarkan.titlemanager.bukkit.extensions.LocalizedStringFactoryExtensionsKt.toComponent;
import static dev.tarkan.titlemanager.bukkit.localization.ActionbarBroadcastCommandMessages.description;
import static dev.tarkan.titlemanager.bukkit.localization.ActionbarBroadcastCommandMessages.sent;

import java.util.Locale;

public class Lookup {
    private static volatile Object result;
    private static final Locale[] LOCALES = {
        Locale.forLanguageTag("da-DK"), Locale.CANADA_FRENCH
    };

    private static long measure(int iterations, boolean render) {
        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            Locale locale = LOCALES[i % LOCALES.length];
            result = render ? toComponent(sent, "Hej", locale) : description.toString(locale);
        }
        return System.nanoTime() - start;
    }

    public static void main(String[] args) {
        long first = measure(1, false);
        if (!"Udsender en actionbar titel til serveren.".equals(result)) {
            throw new AssertionError(result);
        }
        measure(100_000, false);
        long lookup = measure(1_000_000, false);
        if (!"Broadcasts an actionbar title to the server.".equals(result)) {
            throw new AssertionError(result);
        }
        measure(20_000, true);
        long render = measure(100_000, true);
        System.out.println(first + " " + lookup / 1e6 + " " + render / 1e5);
    }
}
