package net.coreprotect.utility;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/** Resolves bundled, server-side vanilla item names for supported locales. */
final class ServerItemNameResolver {

    private static final String ZH_CN_RESOURCE = "/lang/item_names_zh_cn.properties";
    private static final String EN_US_RESOURCE = "/lang/item_names_en_us.properties";
    private static final Map<String, String> ZH_CN_NAMES = loadNames(ZH_CN_RESOURCE);
    private static final Map<String, String> EN_US_NAMES = loadNames(EN_US_RESOURCE);

    private ServerItemNameResolver() {
        throw new IllegalStateException("Utility class");
    }

    static String resolve(String language, String translationKey) {
        if (translationKey == null || translationKey.isEmpty()) {
            return null;
        }
        if (isSimplifiedChinese(language)) {
            return ZH_CN_NAMES.get(translationKey);
        }
        if (isEnglish(language)) {
            return EN_US_NAMES.get(translationKey);
        }
        return null;
    }

    private static boolean isSimplifiedChinese(String language) {
        if (language == null) {
            return false;
        }
        String normalized = language.replace('_', '-').toLowerCase(Locale.ROOT);
        return normalized.equals("zh-cn") || normalized.equals("zh-hans");
    }

    private static boolean isEnglish(String language) {
        if (language == null) {
            return false;
        }
        String normalized = language.replace('_', '-').toLowerCase(Locale.ROOT);
        return normalized.equals("en") || normalized.equals("en-us");
    }

    private static Map<String, String> loadNames(String resource) {
        Properties properties = new Properties();
        try (InputStream stream = ServerItemNameResolver.class.getResourceAsStream(resource)) {
            if (stream == null) {
                return Collections.emptyMap();
            }
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        catch (IOException exception) {
            return Collections.emptyMap();
        }

        Map<String, String> names = new HashMap<>();
        for (String key : properties.stringPropertyNames()) {
            names.put(key, properties.getProperty(key));
        }
        return Collections.unmodifiableMap(names);
    }
}
