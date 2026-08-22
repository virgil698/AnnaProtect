package net.coreprotect.utility;

import java.util.Locale;

/**
 * Resolves the configured plugin language while preserving an explicit
 * administrator-selected language code.
 */
public final class LanguageResolver {

    public static final String AUTOMATIC = "auto";

    private LanguageResolver() {
        throw new IllegalStateException("Utility class");
    }

    public static String resolve(String configuredLanguage, Locale serverLocale) {
        String requested = configuredLanguage == null ? "" : configuredLanguage.trim();
        if (!isAutomatic(requested)) {
            return normalize(requested);
        }

        Locale locale = serverLocale == null ? Locale.ENGLISH : serverLocale;
        String language = locale.getLanguage();
        if (language == null || language.isEmpty()) {
            return "en";
        }

        if (language.equalsIgnoreCase("zh")) {
            String country = locale.getCountry();
            String script = locale.getScript();
            if (country.equalsIgnoreCase("TW") || country.equalsIgnoreCase("HK") || country.equalsIgnoreCase("MO")
                    || script.equalsIgnoreCase("Hant")) {
                return "zh-TW";
            }
            return "zh-CN";
        }

        if (language.equalsIgnoreCase("pt") && locale.getCountry().equalsIgnoreCase("BR")) {
            return "pt-BR";
        }
        return language.toLowerCase(Locale.ROOT);
    }

    public static boolean isAutomatic(String language) {
        return language == null || language.trim().isEmpty() || language.trim().equalsIgnoreCase(AUTOMATIC);
    }

    private static String normalize(String language) {
        String tag = language.replace('_', '-');
        if (!tag.matches("(?i)[a-z]{2,3}(?:-[a-z0-9]{2,8})*")) {
            return "en";
        }
        Locale locale = Locale.forLanguageTag(tag);
        String resolved = locale.getLanguage();
        if (resolved == null || resolved.isEmpty() || resolved.equals("und")) {
            return "en";
        }
        if (resolved.equalsIgnoreCase("zh")) {
            return resolve(AUTOMATIC, locale);
        }
        if (resolved.equalsIgnoreCase("pt") && locale.getCountry().equalsIgnoreCase("BR")) {
            return "pt-BR";
        }
        return resolved.toLowerCase(Locale.ROOT);
    }
}
